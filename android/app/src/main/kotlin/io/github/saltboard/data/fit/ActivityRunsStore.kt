// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.fit

import io.github.saltboard.data.auth.LocalDataWiper
import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.data.repository.ActivityFileDownload
import io.github.saltboard.data.repository.GarminRepository
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** What reading an activity's FIT file gave ([ActivityRunsStore.load]). */
sealed interface FitFileResult {
    /** Parsed (from the cache or a fresh download). */
    data class Loaded(val runs: ActivityRuns) : FitFileResult

    /** Garmin answered without a file (204 / empty body). */
    data object NoFile : FitFileResult

    /**
     * The download is not a FIT file (or a zip without one) that the parser can read, or it is
     * larger than the limits of [FitLimits].
     */
    data object Unreadable : FitFileResult
}

/**
 * Runs and recording device of an activity, read from its original FIT file (downloaded through
 * [GarminRepository.downloadActivityFile]). The parsed result is cached as JSON in [dir] forever (a
 * recorded activity never changes). One instance per process (`AppContainer.activityRuns`). Sign-out
 * deletes [dir] ([wipe]); a download that started before the sign-out is not cached afterwards
 * ([fence]). The cache janitor keeps [dir] within its size budget
 * (`CachePruning.FIT_EXTRAS_MAX_BYTES`); an evicted activity is simply downloaded again when
 * opened.
 */
class ActivityRunsStore(
    private val repository: GarminRepository,
    private val dir: File,
    private val fence: SessionFence,
    /** Disk work; tests pass their own dispatcher so nothing runs on a real thread. */
    private val io: CoroutineDispatcher = Dispatchers.IO,
    /** Unzipping and parsing. */
    private val compute: CoroutineDispatcher = Dispatchers.Default,
) : LocalDataWiper {
    private val mutex = Mutex()

    /**
     * Like [load], with "no file" and "unreadable" both as null (the share image does not tell them
     * apart).
     */
    suspend fun runs(activityId: Long, refresh: Boolean = false): ActivityRuns? =
        (load(activityId, refresh) as? FitFileResult.Loaded)?.runs

    /**
     * The parsed FIT extras of [activityId]: from the cache unless [refresh], else downloaded and
     * parsed. Throws [io.github.saltboard.data.network.GarminException] when the download fails
     * (offline, 429, 404, ...), so the screen can say why and offer Retry.
     */
    suspend fun load(activityId: Long, refresh: Boolean = false): FitFileResult = mutex.withLock {
        val session = fence.generation()
        val cached = File(dir, "$activityId.json")
        if (!refresh) {
            readCached(cached)?.let { return@withLock FitFileResult.Loaded(it) }
        }
        val download = File(dir, "$activityId.download.tmp")
        try {
            when (repository.downloadActivityFile(activityId, download)) {
                ActivityFileDownload.Saved -> Unit
                ActivityFileDownload.NoFile -> return@withLock FitFileResult.NoFile
                ActivityFileDownload.TooLarge -> return@withLock FitFileResult.Unreadable
            }
            withContext(compute) {
                val fit = download.inputStream().use { FitRuns.fitBytes(it) }
                    ?: return@withContext FitFileResult.Unreadable
                val runs = runCatching { FitRuns.fromFit(fit) }.getOrNull()
                    ?: return@withContext FitFileResult.Unreadable
                fence.write(session) { withContext(io) { write(cached, runs) } }
                FitFileResult.Loaded(runs)
            }
        } finally {
            // Also when the load is cancelled mid-download: a cancelled coroutine cannot enter a
            // plain withContext, and the half-written file must not stay behind.
            withContext(NonCancellable + io) { download.delete() }
        }
    }

    /** Sign-out: deletes every cached result and any download in progress. */
    override suspend fun wipe() {
        withContext(io) { dir.deleteRecursively() }
    }

    private suspend fun readCached(file: File): ActivityRuns? = withContext(io) {
        if (!file.isFile) return@withContext null
        runCatching { file.readText() }.getOrNull()?.let { ActivityRuns.decodeCache(it) }
    }

    private fun write(file: File, runs: ActivityRuns) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(ActivityRuns.encodeCache(runs))
        if (!tmp.renameTo(file)) {
            file.delete()
            tmp.renameTo(file)
        }
    }
}
