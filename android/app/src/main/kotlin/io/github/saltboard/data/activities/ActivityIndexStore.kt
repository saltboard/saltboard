// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.activities

import io.github.saltboard.core.time.AppClock
import io.github.saltboard.core.time.SystemAppClock
import io.github.saltboard.data.auth.LocalDataWiper
import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.data.json.GarminJson
import io.github.saltboard.data.repository.GarminRepository
import java.io.File
import java.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/**
 * The local type/year index of all activities ([ActivityIndex]), kept in [file] and refreshed incrementally through
 * [GarminRepository.activities] (so page responses go through the shared response cache, its 5-minute freshness for
 * the open-ended list, in-flight dedupe and rate-limit handling).
 *
 * One instance per process (`AppContainer.activityIndex`): the Activities tab and the filtered lists pushed from
 * Trends shares it, and syncs never run twice at once. Sign-out empties it ([wipe]); a sync that started before
 * the sign-out neither saves nor publishes its pages afterwards ([fence]).
 *
 * @param io runs the disk work; tests pass their own dispatcher so nothing runs on a real thread.
 */
class ActivityIndexStore(
    private val repository: GarminRepository,
    private val file: File,
    private val fence: SessionFence,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val clock: AppClock = SystemAppClock,
) : LocalDataWiper {
    private val mutex = Mutex()
    private val _index = MutableStateFlow<ActivityIndex?>(null)

    /** The index as last read or synced; null until [load] (or [sync]) ran, or when nothing is cached yet. */
    val index: StateFlow<ActivityIndex?> = _index.asStateFlow()

    /** Reads the cached index from disk (cheap after the first call). */
    suspend fun load() {
        mutex.withLock { loadLocked() }
    }

    /**
     * Brings the index up to date: one request when nothing new happened, more for new activities, the whole
     * history (pages of 100) the first time. [refresh] bypasses the response cache (pull-to-refresh).
     * Progress is published to [index] and saved even when a page fails; the failure is rethrown.
     */
    suspend fun sync(refresh: Boolean = false) {
        mutex.withLock {
            val session = fence.generation()
            val start = loadLocked() ?: ActivityIndex()
            var latest = start
            try {
                val synced = repository.withDataAge {
                    ActivityIndexSync.sync(
                        index = start,
                        fetch = { offset ->
                            repository.activities(offset, ActivityIndexSync.PAGE, refresh = refresh)
                        },
                        onProgress = { progress ->
                            latest = progress
                            if (fence.isCurrent(session)) _index.value = progress
                        },
                    )
                }
                // Without a connection the cache answers with a page of an earlier day.
                val answered = synced.updatedAtMillis
                    ?.let { Instant.ofEpochMilli(it).atZone(clock.zone).toLocalDate() }
                    ?: clock.today()
                latest = synced.value.copy(readOn = maxOf("$answered", start.readOn.orEmpty()))
                if (fence.isCurrent(session)) _index.value = latest
            } finally {
                // Keep the pages read so far, also when the screen was closed mid-build; never
                // after a sign-out (the next account must not find this one's index).
                if (latest != start) {
                    withContext(NonCancellable) { fence.write(session) { write(latest) } }
                }
            }
        }
    }

    private suspend fun loadLocked(): ActivityIndex? {
        val onDisk = withContext(io) { file.isFile }
        val inMemory = _index.value
        if (inMemory != null) {
            // The file is gone (sign-out, Settings → clear saved data): forget the old index too.
            if (!onDisk) _index.value = null
            return _index.value
        }
        val read = withContext(io) {
            if (!onDisk) return@withContext null
            runCatching { JSON.decodeFromString(ActivityIndex.serializer(), file.readText()) }
                .getOrNull()
                ?.takeIf { it.version == ActivityIndex.FORMAT_VERSION }
        }
        _index.value = read
        return read
    }

    private suspend fun write(index: ActivityIndex) = withContext(io) {
        runCatching {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(JSON.encodeToString(ActivityIndex.serializer(), index))
            if (!tmp.renameTo(file)) {
                file.delete()
                tmp.renameTo(file)
            }
        }
        Unit
    }

    /** Sign-out: forgets the index in memory and deletes [file]. Never takes the sync lock. */
    override suspend fun wipe() {
        _index.value = null
        withContext(io) { file.delete() }
    }

    private companion object {
        /** GarminJson, writing default values too, so [ActivityIndex.version] is always stored. */
        val JSON = Json(from = GarminJson) { encodeDefaults = true }
    }
}
