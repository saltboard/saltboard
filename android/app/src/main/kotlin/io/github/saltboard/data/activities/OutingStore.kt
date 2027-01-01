// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.activities

import io.github.saltboard.core.coroutines.suspendRunCatching
import io.github.saltboard.core.time.AppClock
import io.github.saltboard.core.time.SystemAppClock
import io.github.saltboard.data.auth.AccountCodes
import io.github.saltboard.data.auth.AccountNumber
import io.github.saltboard.data.auth.OwnWork
import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.data.json.GarminJson
import io.github.saltboard.data.model.Outings
import io.github.saltboard.data.model.OutingsChange
import io.github.saltboard.data.model.OutingsNotice
import io.github.saltboard.data.repository.AccountReport
import io.github.saltboard.data.repository.KeyChangeEffect
import io.github.saltboard.data.repository.OutingRepository
import io.github.saltboard.data.repository.SetAsideSessions
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/**
 * [OutingRepository] in one small JSON [file] ([OutingFile]), read again after every change, so no
 * copy of the joins stays in memory. The file lives outside the response cache: "Clear saved data"
 * and the cache janitor delete only what Garmin can send again, and nobody can send the user's own
 * joins. "Log out" deletes it ([wipe]), and an edit still waiting for its turn then writes nothing
 * ([fence], which also runs one edit at a time); an edit that waits while saved data is cleared is
 * kept.
 *
 * A change of the key sets the joins aside ([setAside], ADR 0026): no screen gets them until an
 * activity list names the same account again ([accountReport]). Lists of another account, 30 days
 * and [removeSetAside] delete them. Everything that touches the file runs in the fence.
 */
class OutingStore(
    private val file: File,
    private val fence: SessionFence,
    private val codes: AccountCodes,
    private val clock: AppClock = SystemAppClock,
    /** Disk and Keystore work; tests pass their own dispatcher so nothing runs on a real thread. */
    private val io: CoroutineDispatcher = Dispatchers.IO,
    /**
     * Reads the saved activity lists again, which report their account ([accountReport]), until
     * what it is given says that this is enough. Never asks Garmin.
     */
    private val reread: suspend (enough: suspend () -> Boolean) -> Unit = {},
) : OutingRepository,
    SetAsideSessions,
    OwnWork {
    private val temp = File(file.parentFile, file.name + ".tmp")

    /** Counts the writes and wipes; each makes the collectors of the flows read the file again. */
    private val revision = MutableStateFlow(0)

    override val outings: Flow<Outings> =
        revision.map { read().outings }.distinctUntilChanged().flowOn(io)

    override val isSetAside: Flow<Boolean> = revision
        .map { read().aside?.isOver(clock.nowMillis()) == false }
        .distinctUntilChanged()
        .flowOn(io)

    override val onKeyChange: Flow<KeyChangeEffect> = revision
        .map {
            learnAccount()
            effectOfKeyChange()
        }
        .distinctUntilChanged()
        .flowOn(io)

    /** The account whose code the sessions in use have, so that only its first list asks for it. */
    @Volatile
    private var confirmed: AccountNumber? = null

    private val _notice = MutableStateFlow<OutingsNotice?>(null)
    override val notice: StateFlow<OutingsNotice?> = _notice.asStateFlow()

    override suspend fun edit(change: (Outings) -> Outings): OutingsChange {
        var done = OutingsChange(Outings(), Outings())
        inSession {
            val stored = read()
            val after = change(stored.outings)
            if (after != stored.outings) {
                store(OutingFile(after, stored.account, stored.aside))
            }
            done = OutingsChange(stored.outings, after)
        }
        return done
    }

    override fun setNotice(notice: OutingsNotice?) {
        _notice.value = notice
    }

    /**
     * Takes the account of a list that is asked for now. What it gets after the session has ended
     * is dropped: it belongs to the account before.
     */
    fun accountReport(): AccountReport {
        val session = fence.session()
        return { account -> inSession(session) { settle(account) } }
    }

    /**
     * The signed-in account is [account]: sessions of it that were set aside are in use again, and
     * those of another account go. Sessions in use get its code, also in place of an earlier one:
     * they were joined in this session, so that code is from a key the phone has lost.
     */
    private fun settle(account: AccountNumber) {
        if (account == confirmed) return
        val stored = withoutOver()
        if (stored.isEmpty) return
        val aside = stored.aside
        val code = codes.of(account, create = aside == null) ?: return
        val outings = if (aside?.account == code) {
            stored.outings.withOlder(aside.outings)
        } else {
            stored.outings
        }
        val settled = OutingFile(outings, code)
        if (settled != stored) store(settled)
        confirmed = account.takeUnless { settled.isEmpty }
    }

    override suspend fun prepareSetAside() = learnAccount()

    /** Joins without the code of their account get it from the saved lists. */
    private suspend fun learnAccount() {
        if (isAccountKnown()) return
        confirmed = null
        val _ = suspendRunCatching { reread(::isAccountKnown) }
    }

    /** What [setAside] would do now. */
    private suspend fun effectOfKeyChange(): KeyChangeEffect {
        val stored = withContext(io) { read() }
        return when {
            stored.isEmpty -> KeyChangeEffect.NoneJoined

            // Joins beside others that still wait have no confirmed account.
            !stored.outings.isEmpty && stored.aside != null -> KeyChangeEffect.Deleted

            isAccountKnown() -> KeyChangeEffect.Wait

            else -> KeyChangeEffect.Deleted
        }
    }

    /** Whether [setAside] has all it needs; also when there is nothing to set aside. */
    private suspend fun isAccountKnown(): Boolean = withContext(io) {
        val stored = read()
        stored.outings.isEmpty || stored.aside != null ||
            (stored.account != null && codes.hasKey())
    }

    override suspend fun setAside() {
        _notice.value = null
        confirmed = null
        withContext(io) {
            try {
                val stored = withoutOver()
                // Joins beside others that still wait have no confirmed account: those go.
                val aside = stored.aside ?: stored.account?.takeIf { codes.hasKey() }?.let {
                    SetAside(it, clock.nowMillis(), stored.joined, stored.apart)
                }
                store(OutingFile(aside = aside))
            } catch (_: IOException) {
                delete()
            }
        }
    }

    override suspend fun removeSetAside() = inSession { store(read().copy(aside = null)) }

    /** Deletes joins that were set aside more than 30 days ago; called when the app is opened. */
    suspend fun removeOver() = inSession { val _ = withoutOver() }

    override suspend fun wipe() {
        _notice.value = null
        confirmed = null
        withContext(io) { delete() }
    }

    /** Runs [block] on [io], alone, unless [session] has ended. */
    private suspend fun inSession(session: Long = fence.session(), block: () -> Unit) {
        val _ = fence.writeOwn(session) { withContext(io) { block() } }
    }

    /** What is stored, after deleting sessions set aside whose time is over. */
    private fun withoutOver(): OutingFile {
        val stored = read()
        if (stored.aside?.isOver(clock.nowMillis()) != true) return stored
        return stored.copy(aside = null).also(::store)
    }

    /** Nothing without a file, or when it is damaged or of another version. */
    private fun read(): OutingFile = runCatching {
        JSON.decodeFromString(OutingFile.serializer(), file.readText())
    }.getOrNull()?.takeIf { it.version == OutingFile.FORMAT_VERSION } ?: OutingFile()

    /**
     * Replaces the file whole, so a crash leaves the old content or the new one. Without sessions
     * there is no file, and without a code no key of the codes.
     */
    private fun store(next: OutingFile) {
        if (next.isEmpty) return delete()
        temp.writeText(JSON.encodeToString(OutingFile.serializer(), next))
        if (!temp.renameTo(file)) throw IOException("The joined sessions could not be stored")
        if (next.account == null && next.aside == null) codes.forget()
        revision.update { it + 1 }
    }

    /** Deletes the file, or at least what is in it; throws when neither works. */
    private fun delete() {
        confirmed = null
        try {
            val left = listOf(file, temp).filter { !it.delete() && it.exists() }
            left.forEach { val _ = runCatching { it.writeText("") } }
            if (left.any { it.length() > 0 }) {
                throw IOException("The joined sessions are still there")
            }
        } finally {
            codes.forget()
            revision.update { it + 1 }
        }
    }

    private companion object {
        /** GarminJson, writing default values too, so [OutingFile.version] is always stored. */
        val JSON = Json(from = GarminJson) { encodeDefaults = true }
    }
}
