// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.cache

import io.github.saltboard.data.cache.CachePruning.FileEntry
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The bounded cache size policy: temp files, size budget, oldest first, other files untouched. */
class CachePruningTest {
    private val now = 1_000_000_000L
    private val hour = 60 * 60_000L
    private val all: (String) -> Boolean = { true }

    private fun plan(files: List<FileEntry>, max: Long = 100, target: Long = 60) =
        CachePruning.trimPlan(files, max, target, now, all)

    @Test
    fun underTheBudgetNothingIsDeleted() {
        val files = listOf(FileEntry("a.json", 50, now - 10 * hour), FileEntry("b.json", 50, now))
        assertEquals(emptyList<String>(), plan(files))
    }

    @Test
    fun overTheBudgetTheOldestGoFirstDownToTheTarget() {
        val files = listOf(
            FileEntry("new.json", 30, now),
            FileEntry("old.json", 30, now - 3 * hour),
            FileEntry("mid.json", 30, now - 2 * hour),
            FileEntry("older.json", 30, now - 4 * hour),
        )
        // 120 > 100: delete the oldest until <= 60, i.e. two files.
        assertEquals(listOf("older.json", "old.json"), plan(files))
    }

    @Test
    fun abandonedTempFilesAreDeletedButRecentOnesAreKept() {
        val files = listOf(
            FileEntry("a.json.tmp", 5, now - 2 * hour),
            FileEntry("123.download.tmp", 5, now - 5 * 60_000L),
        )
        assertEquals(listOf("a.json.tmp"), plan(files))
    }

    @Test
    fun tempFilesDoNotCountTowardsTheBudget() {
        val files = listOf(FileEntry("a.json", 90, now), FileEntry("b.json.tmp", 90, now))
        assertEquals(emptyList<String>(), plan(files))
    }

    @Test
    fun filesThatAreNotEvictableAreNeverDeleted() {
        val files = listOf(
            FileEntry("activity-index.json", 500, now - 100 * hour),
            FileEntry("a.json", 80, now - hour),
            FileEntry("b.json", 80, now),
        )
        val deleted = CachePruning.trimPlan(files, 100, 60, now) { it != "activity-index.json" }
        assertEquals(listOf("a.json", "b.json"), deleted)
    }

    @Test
    fun equalTimesAreBrokenByName() {
        val files = listOf(FileEntry("b.json", 60, now), FileEntry("a.json", 60, now))
        assertEquals(listOf("a.json"), plan(files))
    }

    @Test
    fun responseFileNamesAreRecognised() {
        val name = DiskResponseCache.fileName("steps/range/2026-11-01/2026-11-28")
        assertTrue(DiskResponseCache.isResponseFile(name))
        assertFalse(DiskResponseCache.isResponseFile("activity-index.json"))
        assertFalse(DiskResponseCache.isResponseFile("$name.tmp"))
    }

    @Test
    fun diskCacheRemovesKeysAndTrimsOnlyItsOwnFiles() = runTest {
        val dir = Files.createTempDirectory("saltboard-prune").toFile()
        try {
            val cache = DiskResponseCache(dir)
            cache.put("old", "x".repeat(600), now - 3 * hour)
            cache.put("new", "y".repeat(600), now)
            cache.put("gone", "z", now)
            val index = File(dir, "activity-index.json").apply { writeText("i".repeat(5_000)) }
            File(dir, "fit-runs").mkdirs()

            cache.remove(listOf("gone", "never-cached"))
            assertNull(cache.get("gone"))

            // 1200 bytes of responses > 1000: the older one goes, the index and the folder stay.
            assertEquals(1, cache.trim(maxBytes = 1_000, targetBytes = 800, nowMillis = now))
            assertNull(cache.get("old"))
            assertNotNull(cache.get("new"))
            assertTrue(index.exists())
            assertTrue(File(dir, "fit-runs").isDirectory)
        } finally {
            dir.deleteRecursively()
        }
    }
}
