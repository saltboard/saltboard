// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.activities

import io.github.saltboard.data.auth.LocalDataWiper
import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.data.json.GarminJson
import io.github.saltboard.data.model.Outings
import io.github.saltboard.data.repository.OutingRepository
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/**
 * [OutingRepository] in one small JSON [file], read again on every call, so nothing stays in
 * memory. The file lives outside the response cache: "Clear saved data" and the cache janitor
 * delete only what Garmin can send again, and nobody can send the user's own joins. Sign-out
 * deletes it ([wipe]), and an edit still waiting for its turn then writes nothing ([fence], which
 * also runs one edit at a time).
 */
class OutingStore(
    private val file: File,
    private val fence: SessionFence,
    /** Disk work; tests pass their own dispatcher so nothing runs on a real thread. */
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : OutingRepository,
    LocalDataWiper {
    private val temp = File(file.parentFile, file.name + ".tmp")

    override suspend fun outings(): Outings = withContext(io) { read() }

    override suspend fun edit(change: (Outings) -> Outings): Outings {
        var before = Outings()
        fence.write(fence.generation()) {
            withContext(io) {
                before = read()
                val after = change(before)
                if (after != before) write(after)
            }
        }
        return before
    }

    override suspend fun wipe() {
        withContext(io) {
            file.delete()
            temp.delete()
        }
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
