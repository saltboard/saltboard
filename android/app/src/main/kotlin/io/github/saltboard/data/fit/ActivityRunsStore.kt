// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.fit

import io.github.saltboard.data.auth.LocalDataWiper
import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.data.cache.replaceFile
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.ActivityRuns
import io.github.saltboard.data.model.FitFileResult
import io.github.saltboard.data.network.KeyedLocks
import io.github.saltboard.data.repository.ActivityExtrasRepository
import io.github.saltboard.data.repository.ActivityFileDownload
import io.github.saltboard.data.repository.GarminRepository
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * The app's [ActivityExtrasRepository]: the FIT extras of an activity, read from its original FIT
 * file (downloaded through [GarminRepository.downloadActivityFile]). The parsed result is cached as
 * JSON in [dir] forever (a recorded activity never changes). One instance per process
 * (`AppContainer.activityRuns`). Sign-out deletes [dir] ([wipe]); a download that started before
 * the sign-out is not cached afterwards ([fence]). The cache janitor keeps [dir] within its size
 * budget (`CachePruning.FIT_EXTRAS_MAX_BYTES`); an evicted activity is simply downloaded again when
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
) : ActivityExtrasRepository,
    LocalDataWiper {
    /** One per activity: a slow download holds up only loads of the same file. */
    private val locks = KeyedLocks()

    /** Outside the lock, so a running download never holds it: files are replaced whole. */
    override suspend fun cached(activityId: Long): ActivityRuns? = readCached(file(activityId))

    override suspend fun load(activityId: Long, refresh: Boolean): FitFileResult =
        locks.withLock("$activityId") {
            val old = if (refresh) null else readCached(file(activityId))
            when {
                old == null -> download(activityId)

                !old.isOutdated -> FitFileResult.Loaded(old)

                // The old file lacks only the pool's unit, so it stands in for a failed download.
                else -> try {
                    download(activityId) as? FitFileResult.Loaded
                } catch (_: GarminException) {
                    null
                } ?: FitFileResult.Loaded(old)
            }
        }

    private suspend fun download(activityId: Long): FitFileResult {
        val session = fence.generation()
        val cached = file(activityId)
        val download = File(dir, "$activityId.download.tmp")
        return try {
            when (repository.downloadActivityFile(activityId, download)) {
                ActivityFileDownload.Saved -> Unit
                ActivityFileDownload.NoFile -> return FitFileResult.NoFile
                ActivityFileDownload.TooLarge -> return FitFileResult.Unreadable
            }
            withContext(compute) {
                val fit = download.inputStream().use { FitRuns.fitBytes(it) }
                    ?: return@withContext FitFileResult.Unreadable
                val runs = runCatching { FitRuns.fromFit(fit) }.getOrNull()
                    ?: return@withContext FitFileResult.Unreadable
                fence.write(session) { withContext(io) { store(cached, runs) } }
                FitFileResult.Loaded(runs)
            }
        } finally {
            // Also when the load is cancelled mid-download: a cancelled coroutine cannot enter a
            // plain withContext, and the half-written file must not stay behind.
            withContext(NonCancellable + io) { download.delete() }
        }
    }

    /**
     * Keeps [runs] in [file]. They are read already, so when that fails (a full disk) they are
     * shown all the same, and the next opening downloads them again.
     */
    private fun store(file: File, runs: ActivityRuns) {
        val temp = File(dir, file.name + ".tmp")
        try {
            replaceFile(file, temp) { it.writeText(ActivityRuns.encodeCache(runs)) }
        } catch (_: IOException) {
            temp.delete()
        }
    }

    /** Sign-out: deletes every cached result and any download in progress. */
    override suspend fun wipe() {
        withContext(io) { dir.deleteRecursively() }
    }

    private fun file(activityId: Long) = File(dir, "$activityId.json")

    private suspend fun readCached(file: File): ActivityRuns? = withContext(io) {
        if (!file.isFile) return@withContext null
        runCatching { file.readText() }.getOrNull()?.let { ActivityRuns.decodeCache(it) }
    }
}
