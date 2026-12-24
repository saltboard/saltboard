// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.picture

import android.graphics.Bitmap
import io.github.saltboard.core.time.AppClock
import io.github.saltboard.core.time.SystemAppClock
import io.github.saltboard.data.auth.LocalDataWiper
import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.data.json.GarminJson
import io.github.saltboard.data.prefs.AppPreferences
import io.github.saltboard.data.repository.ProfilePicture
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

/**
 * The own Garmin profile picture on the phone (ADR 0022, android/docs/architecture.md §3 "Profile
 * picture"): loaded once from the address in Garmin's activity lists, kept in [dir], and loaded again
 * only when that address changes. While the setting is off, which is the default, it reads and asks
 * for nothing.
 *
 * What is kept is a picture of the app's own making ([PictureDecoder]), so nothing else a file from
 * the internet may hold stays on the phone, and a [PictureRecord] without the address.
 *
 * Turning the setting off, "Clear saved data" and sign-out delete both and end a running load. Its
 * result cannot come back: it is written under the same [lock], only while its own job is active, and
 * through the session [fence]. The lock is never held while the network is waited for. Sign-out also
 * turns the setting off, so the next account decides for itself.
 *
 * @param reread reads the activity lists that are saved on the phone again, never asking Garmin, so a
 *   picture appears as soon as the setting is turned on.
 */
class ProfilePictureStore(
    private val preferences: AppPreferences,
    private val source: PictureSource,
    private val dir: File,
    private val fence: SessionFence,
    private val scope: CoroutineScope,
    /** File work, and where a load waits; tests pass their own. */
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val clock: AppClock = SystemAppClock,
    private val reread: suspend () -> Unit = {},
) : ProfilePicture,
    LocalDataWiper {
    private val file = File(dir, "picture.png")
    private val recordFile = File(dir, "record.json")

    /** Guards the files and everything below. */
    private val lock = Mutex()
    private var restored = false
    private var record: PictureRecord? = null
    private var running: Job? = null

    private val _picture = MutableStateFlow<Bitmap?>(null)
    override val picture: StateFlow<Bitmap?> = _picture.asStateFlow()

    init {
        scope.launch(io) { locked { } }
    }

    /**
     * What an activity list that Garmin sent at [fetchedAt] says about the picture: called for every
     * list the app reads, from Garmin or saved. Returns at once. [session] is the fence's generation
     * from before the list was asked for: a list of an account that has signed out since then says
     * nothing about the next one.
     */
    fun offer(own: OwnPicture, fetchedAt: Long, session: Long) {
        scope.launch(io) {
            locked { if (fence.isCurrent(session) && isOn()) consider(own, fetchedAt, session) }
        }
    }

    override suspend fun setShown(shown: Boolean) {
        withContext(NonCancellable + io) {
            locked {
                if (!shown) forget()
                preferences.setShowProfilePicture(shown)
            }
        }
        if (shown) reread()
    }

    override suspend fun clear() = withContext(NonCancellable + io) { locked { forget() } }

    override suspend fun wipe() = withContext(NonCancellable + io) {
        locked {
            forget()
            preferences.setShowProfilePicture(false)
        }
    }

    private suspend fun isOn(): Boolean = preferences.showProfilePicture.first()

    /** Runs [block] with the [lock], after what is on the phone has been read once. */
    private suspend fun locked(block: suspend () -> Unit) = lock.withLock {
        if (!restored) {
            restored = true
            restore()
        }
        block()
    }

    private suspend fun restore() {
        if (!isOn()) {
            // Left over when the app ended before a deletion did.
            dir.deleteRecursively()
            return
        }
        record = runCatching {
            GarminJson.decodeFromString(PictureRecord.serializer(), recordFile.readText())
        }.getOrNull()
        _picture.value = runCatching { file.readBytes() }.getOrNull()?.let(PictureDecoder::decode)
    }

    private fun consider(own: OwnPicture, fetchedAt: Long, session: Long) {
        val known = record ?: PictureRecord()
        val now = clock.nowMillis()
        // Saved lists of earlier days can name an earlier picture: the newest list decides.
        if (fetchedAt < known.seenAt && known.seenAt <= now) return
        val wanted = own.address?.fingerprint
        when {
            own.address == null -> removed(known, fetchedAt)

            wanted == known.kept && _picture.value != null -> {
                // A load still running is for an address that Garmin no longer names.
                running?.cancel()
                record = known.copy(seenAt = fetchedAt)
            }

            known.mayAsk(own.address, now) -> {
                // Only one load at a time, so whoever deletes the picture ends every load.
                running?.cancel()
                // Written before the request, so a start that ends in the middle counts too. Where
                // it cannot be written, asking would start again with every start of the app.
                if (write(PictureRecord(known.kept, fetchedAt, askedAt = now))) {
                    running = scope.launch(io) { load(own.address, session) }
                }
            }
        }
    }

    /** The account has no picture, or no longer one. */
    private fun removed(known: PictureRecord, fetchedAt: Long) {
        running?.cancel()
        file.delete()
        _picture.value = null
        val next = PictureRecord(kept = null, seenAt = fetchedAt, askedAt = known.askedAt)
        // The usual case of an account without a picture writes nothing.
        if (record != null && next == known.copy(seenAt = fetchedAt)) record = next else write(next)
    }

    private suspend fun load(address: PictureAddress, session: Long) {
        val answer = source.load(address)
        val loaded = (answer as? PictureAnswer.File)?.let { PictureDecoder.decode(it.bytes) }
        fence.write(session) {
            lock.withLock {
                // Whoever deletes the picture cancels this job under the lock.
                currentCoroutineContext().ensureActive()
                val known = record ?: PictureRecord()
                if (loaded != null) {
                    _picture.value = loaded
                    if (keep(loaded)) write(known.copy(kept = address.fingerprint))
                } else if (answer != PictureAnswer.Unreachable) {
                    write(known.copy(refused = address.fingerprint))
                }
            }
        }
    }

    /** Deletes the picture and everything known about it, and ends a running load. */
    private fun forget() {
        running?.cancel()
        running = null
        record = null
        _picture.value = null
        dir.deleteRecursively()
    }

    /** Saves [picture] as a new PNG file; false when the phone has no room for it. */
    private fun keep(picture: Bitmap): Boolean = replace(file) { target ->
        // A full disk is no exception here but a false, with half a file written.
        check(
            target.outputStream().use {
                picture.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, it)
            },
        )
    }

    /** Remembers [next]; false when it could not be saved. */
    private fun write(next: PictureRecord): Boolean {
        record = next
        return replace(recordFile) {
            it.writeText(GarminJson.encodeToString(PictureRecord.serializer(), next))
        }
    }

    /** Replaces [target] in one step, so a half-written file is never read. */
    private fun replace(target: File, write: (File) -> Unit): Boolean = runCatching {
        dir.mkdirs()
        val fresh = File(dir, target.name + ".tmp")
        write(fresh)
        fresh.renameTo(target)
    }.getOrDefault(false)

    private companion object {
        const val PNG_QUALITY = 100
    }
}

/**
 * What the phone remembers about the picture besides the picture itself. Addresses are held as
 * [PictureAddress.fingerprint] only. Times are epoch milliseconds.
 */
@Serializable
internal data class PictureRecord(
    /** The address of the picture that is kept. */
    val kept: String? = null,
    /** When Garmin sent the newest activity list that was looked at. */
    val seenAt: Long = 0,
    /** When a picture was asked for last. */
    val askedAt: Long? = null,
    /** The address asked for last, if the answer was no ([PictureAnswer.Refused]). */
    val refused: String? = null,
) {
    /**
     * Whether [address] may be asked for at [now]: at the earliest an hour after the last request,
     * and a week after it when the answer for this address was no. An address is only looked at when
     * the app reads activities, so nothing runs for this alone.
     */
    fun mayAsk(address: PictureAddress, now: Long): Boolean {
        val wait = if (address.fingerprint == refused) WAIT_AFTER_NO else WAIT
        // A clock that was set back must not hold a request up for longer.
        return askedAt == null || now - askedAt !in 0 until wait
    }
}

private val WAIT = TimeUnit.HOURS.toMillis(1)
private val WAIT_AFTER_NO = TimeUnit.DAYS.toMillis(7)
