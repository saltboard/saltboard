// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.cache

import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.testing.FakeClock
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * One janitor run: leftovers from memory and disk, abandoned temp files, share images; the rest
 * stays.
 */
class CacheJanitorTest {
    private val now = 2_000_000_000L
    private val hour = 60 * 60_000L

    @Test
    fun runPrunesLeftoversTempFilesAndShareImages() = runTest {
        val root = Files.createTempDirectory("saltboard-janitor").toFile()
        try {
            val disk = DiskResponseCache(File(root, "garmin-cache"))
            val cache = TwoLevelResponseCache(MemoryResponseCache(), disk, SessionFence())
            cache.put("steps/range/2026-11-26/2026-11-30", "[]", now - hour)
            cache.put("steps/range/2026-11-26/2026-12-01", "[]", now)
            val fit = File(root, "garmin-cache/fit-runs").apply { mkdirs() }
            File(fit, "42.json").writeText("{}")
            val abandoned = File(fit, "43.download.tmp").apply {
                writeText("partial")
                setLastModified(now - 2 * hour)
            }
            val share = File(root, "share").apply { mkdirs() }
            File(share, "saltboard-run.png").writeText("png")

            val janitor = CacheJanitor(
                cache = cache,
                responses = disk,
                fitExtrasDir = fit,
                leftovers = {
                    listOf(CacheLeftovers(gone = listOf("steps/range/2026-11-26/2026-11-30")))
                },
                emptyDirs = listOf(share),
                clock = FakeClock(millisAt = { now }),
            )
            val report = janitor.run()

            assertNull(cache.get("steps/range/2026-11-26/2026-11-30"))
            assertNotNull(cache.get("steps/range/2026-11-26/2026-12-01"))
            assertTrue(File(fit, "42.json").exists())
            assertFalse(abandoned.exists())
            assertEquals(0, share.listFiles()!!.size)
            assertEquals(CacheJanitor.Report(1, 0, 1, 1), report)
        } finally {
            root.deleteRecursively()
        }
    }

    /** Until all of today's cut is there, the one of the day before is what a screen can show. */
    @Test
    fun anEarlierCutGoesOnlyOnceTodaysIsStored() = runTest {
        val root = Files.createTempDirectory("saltboard-janitor").toFile()
        try {
            val cache = MemoryResponseCache()
            val janitor = CacheJanitor(
                cache = cache,
                responses = DiskResponseCache(File(root, "garmin-cache")),
                fitExtrasDir = File(root, "missing"),
                leftovers = {
                    listOf(
                        CacheLeftovers(
                            gone = listOf("old"),
                            earlierCuts = listOf("settled yesterday", "live yesterday"),
                            todaysCut = listOf("settled", "live"),
                        ),
                    )
                },
                clock = FakeClock(millisAt = { now }),
            )
            for (key in listOf("old", "settled yesterday", "live yesterday", "live")) {
                cache.put(key, "[]", now)
            }
            janitor.run()
            assertNull(cache.get("old"))
            assertNotNull(cache.get("settled yesterday"))
            assertNotNull(cache.get("live yesterday"))

            // No data is an answer too.
            cache.put("settled", null, now)
            janitor.run()
            assertNull(cache.get("settled yesterday"))
            assertNull(cache.get("live yesterday"))
            assertNotNull(cache.get("live"))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun aFailingStepDoesNotStopTheOthers() = runTest {
        val root = Files.createTempDirectory("saltboard-janitor").toFile()
        try {
            val disk = DiskResponseCache(File(root, "garmin-cache"))
            val share = File(root, "share").apply { mkdirs() }
            File(share, "a.png").writeText("png")
            val janitor = CacheJanitor(
                cache = MemoryResponseCache(),
                responses = disk,
                fitExtrasDir = File(root, "missing"),
                leftovers = { error("boom") },
                emptyDirs = listOf(share),
                clock = FakeClock(millisAt = { now }),
            )
            assertEquals(CacheJanitor.Report(0, 0, 0, 1), janitor.run())
        } finally {
            root.deleteRecursively()
        }
    }
}
