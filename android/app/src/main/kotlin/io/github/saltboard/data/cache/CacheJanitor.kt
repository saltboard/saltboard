// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.cache

import io.github.saltboard.core.time.AppClock
import io.github.saltboard.core.time.SystemAppClock
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Keeps the on-device cache bounded (android/docs/architecture.md section 3, "Cache pruning"). Run
 * once per app start, in the background, a few seconds after launch:
 *
 * 1. drops the range responses the app will never ask for again ([leftoverKeys]: the per-day
 *    leftovers of the current 28-day block, see `DefaultGarminRepository.leftoverKeys`), from
 *    memory and disk;
 * 2. trims the raw responses ([responses]) and the parsed FIT extras ([fitExtrasDir]) to their size
 *    budgets and deletes abandoned temp files there ([CachePruning]);
 * 3. empties [emptyDirs] (share images: handed over once, never kept).
 *
 * Every step is best effort: a failure is ignored and never stops the next step or the app.
 */
class CacheJanitor(
    private val cache: ResponseCache,
    private val responses: DiskResponseCache,
    private val fitExtrasDir: File,
    private val leftoverKeys: () -> Collection<String>,
    private val emptyDirs: List<File> = emptyList(),
    private val clock: AppClock = SystemAppClock,
    /** File deletion; tests pass a test dispatcher. */
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    /** What one [run] deleted (for tests). */
    data class Report(
        val leftoverKeys: Int,
        val responseFiles: Int,
        val fitFiles: Int,
        val otherFiles: Int,
    )

    suspend fun run(): Report {
        val leftovers = step {
            val keys = leftoverKeys()
            cache.remove(keys)
            keys.size
        }
        val now = clock.nowMillis()
        val responseFiles = step {
            responses.trim(
                CachePruning.RESPONSES_MAX_BYTES,
                CachePruning.RESPONSES_TARGET_BYTES,
                now,
            )
        }
        val fitFiles = step {
            withContext(io) {
                CachePruning.trimDirectory(
                    fitExtrasDir,
                    CachePruning.FIT_EXTRAS_MAX_BYTES,
                    CachePruning.FIT_EXTRAS_TARGET_BYTES,
                    now,
                ) { it.endsWith(".json") }
            }
        }
        val other = step {
            withContext(io) {
                emptyDirs.sumOf { dir ->
                    dir.listFiles().orEmpty().count { it.isFile && it.delete() }
                }
            }
        }
        return Report(leftovers, responseFiles, fitFiles, other)
    }

    private suspend fun step(block: suspend () -> Int): Int = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        0
    }
}
