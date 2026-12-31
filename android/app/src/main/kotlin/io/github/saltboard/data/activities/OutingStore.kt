// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.activities

import io.github.saltboard.data.auth.LocalDataWiper
import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.data.json.GarminJson
import io.github.saltboard.data.model.Outings
import io.github.saltboard.data.model.OutingsChange
import io.github.saltboard.data.model.OutingsNotice
import io.github.saltboard.data.repository.OutingRepository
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
 * [OutingRepository] in one small JSON [file], read again after every change, so no copy of the
 * joins stays in memory. The file lives outside the response cache: "Clear saved data" and the
 * cache janitor delete only what Garmin can send again, and nobody can send the user's own joins.
 * Sign-out deletes it ([wipe]), and an edit still waiting for its turn then writes nothing
 * ([fence], which also runs one edit at a time); an edit that waits while saved data is cleared is
 * kept.
 */
class OutingStore(
    private val file: File,
    private val fence: SessionFence,
    /** Disk work; tests pass their own dispatcher so nothing runs on a real thread. */
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : OutingRepository,
    LocalDataWiper {
    private val temp = File(file.parentFile, file.name + ".tmp")

    /** Counts the writes and wipes; each makes the collectors of [outings] read the file again. */
    private val revision = MutableStateFlow(0)

    override val outings: Flow<Outings> =
        revision.map { read() }.distinctUntilChanged().flowOn(io)

    private val _notice = MutableStateFlow<OutingsNotice?>(null)
    override val notice: StateFlow<OutingsNotice?> = _notice.asStateFlow()

    override suspend fun edit(change: (Outings) -> Outings): OutingsChange {
        var done = OutingsChange(Outings(), Outings())
        fence.writeOwn(fence.session()) {
            withContext(io) {
                val before = read()
                val after = change(before)
                if (after != before) write(after)
                done = OutingsChange(before, after)
            }
        }
        revision.update { it + 1 }
        return done
    }

    override fun setNotice(notice: OutingsNotice?) {
        _notice.value = notice
    }

    override suspend fun wipe() {
        _notice.value = null
        withContext(io) {
            file.delete()
            temp.delete()
        }
        revision.update { it + 1 }
    }

    /** No joins without a file, or when it is damaged or of another version. */
    private fun read(): Outings = runCatching {
        JSON.decodeFromString(Outings.serializer(), file.readText())
    }.getOrNull()?.takeIf { it.version == Outings.FORMAT_VERSION } ?: Outings()

    /** Replaces the file whole, so a crash leaves the old joins or the new ones. */
    private fun write(outings: Outings) {
        temp.writeText(JSON.encodeToString(Outings.serializer(), outings))
        if (!temp.renameTo(file)) throw IOException("The joined sessions could not be stored")
    }

    private companion object {
        /** GarminJson, writing default values too, so [Outings.version] is always stored. */
        val JSON = Json(from = GarminJson) { encodeDefaults = true }
    }
}
