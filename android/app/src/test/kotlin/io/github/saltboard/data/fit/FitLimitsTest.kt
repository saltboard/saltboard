// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.fit

import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.data.model.FitFileResult
import io.github.saltboard.data.repository.ActivityFileDownload
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.testing.FakeGarminRepository
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.nio.file.Files
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The FIT download is read within [FitLimits] (#8): a ZIP bomb, an oversized entry, an archive of
 * many entries or an entry name that leaves its folder gives no FIT bytes, and the store reports
 * [FitFileResult.Unreadable] instead of running out of memory. A large but normal file still
 * passes. All archives are built here from zeros and the synthetic fixture.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FitLimitsTest {
    private lateinit var dir: File

    @Before
    fun setUp() {
        dir = Files.createTempDirectory("saltboard-fit-limits").toFile()
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    private fun fixtureFit(): ByteArray {
        val zip = requireNotNull(
            javaClass.classLoader?.getResource("fixtures/fit_wakesurf_synthetic.zip"),
        ) { "missing fixture" }.readBytes()
        return requireNotNull(FitRuns.fitBytes(zip.inputStream()))
    }

    /** A zip of [entries] (name to content writer), deflated. */
    private fun zip(vararg entries: Pair<String, (OutputStream) -> Unit>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            for ((name, write) in entries) {
                zip.putNextEntry(ZipEntry(name))
                write(zip)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    /** Writes [content] as it is. */
    private fun bytes(content: ByteArray): (OutputStream) -> Unit = { out -> out.write(content) }

    /** Writes [count] zero bytes: compresses to almost nothing, like a ZIP bomb. */
    private fun zeros(count: Long): (OutputStream) -> Unit = { out ->
        val chunk = ByteArray(64 * 1024)
        var left = count
        while (left > 0) {
            val n = minOf(left, chunk.size.toLong()).toInt()
            out.write(chunk, 0, n)
            left -= n
        }
    }

    @Test
    fun aZipBombEntryIsRefusedAtTheCap() {
        val bomb = zip("bomb.fit" to zeros(FitLimits.MAX_FIT_BYTES + 1))
        // The archive itself is tiny; only its decompressed entry is over the cap.
        assertTrue(bomb.size < 1024 * 1024)
        assertNull(FitRuns.fitBytes(bomb.inputStream()))
    }

    @Test
    fun anEntryOfExactlyTheCapIsRead() {
        val archive = zip("activity.fit" to zeros(FitLimits.MAX_FIT_BYTES))
        val bytes = FitRuns.fitBytes(archive.inputStream())
        assertEquals(FitLimits.MAX_FIT_BYTES, bytes?.size?.toLong())
    }

    @Test
    fun aBareFitOfExactlyTheCapIsRead() {
        val header = fixtureFit().copyOfRange(0, 12)
        val fit = header + ByteArray((FitLimits.MAX_FIT_BYTES - 12).toInt())
        assertEquals(FitLimits.MAX_FIT_BYTES, FitRuns.fitBytes(fit.inputStream())?.size?.toLong())
    }

    @Test
    fun otherEntriesOfExactlyTheCapAreSkipped() {
        val fit = fixtureFit()
        val archive = zip("a.bin" to zeros(FitLimits.MAX_FIT_BYTES), "activity.fit" to bytes(fit))
        assertArrayEquals(fit, FitRuns.fitBytes(archive.inputStream()))
    }

    @Test
    fun anEntryDeclaringASizeOverTheCapIsRefused() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            // A stored entry carries its size in the local header, before any data.
            val size = FitLimits.MAX_FIT_BYTES + 1
            val checksum = CRC32()
            val chunk = ByteArray(64 * 1024)
            var left = size
            while (left > 0) {
                val n = minOf(left, chunk.size.toLong()).toInt()
                checksum.update(chunk, 0, n)
                left -= n
            }
            zip.putNextEntry(
                ZipEntry("big.fit").apply {
                    method = ZipEntry.STORED
                    this.size = size
                    compressedSize = size
                    crc = checksum.value
                },
            )
            zeros(size)(zip)
            zip.closeEntry()
        }
        assertNull(FitRuns.fitBytes(out.toByteArray().inputStream()))
    }

    @Test
    fun aBareFitOverTheCapIsRefused() {
        val header = fixtureFit().copyOfRange(0, 12)
        val big = header + ByteArray((FitLimits.MAX_FIT_BYTES - 11).toInt())
        assertNull(FitRuns.fitBytes(big.inputStream()))
    }

    @Test
    fun otherEntriesThatInflateOverTheCapAreRefused() {
        val fit = fixtureFit()
        val archive = zip(
            "a.bin" to zeros(FitLimits.MAX_FIT_BYTES / 2 + 1),
            "b.bin" to zeros(FitLimits.MAX_FIT_BYTES / 2 + 1),
            "activity.fit" to bytes(fit),
        )
        assertNull(FitRuns.fitBytes(archive.inputStream()))
    }

    @Test
    fun tooManyEntriesAreRefused() {
        val fit = fixtureFit()
        val filler = (1..FitLimits.MAX_ZIP_ENTRIES).map { "note$it.txt" to zeros(1) }
        val archive = zip(*filler.toTypedArray(), "activity.fit" to bytes(fit))
        assertNull(FitRuns.fitBytes(archive.inputStream()))

        // One entry fewer is fine.
        val fewer = zip(*filler.drop(1).toTypedArray(), "activity.fit" to bytes(fit))
        assertArrayEquals(fit, FitRuns.fitBytes(fewer.inputStream()))
    }

    @Test
    fun entryNamesThatLeaveTheFolderAreRefused() {
        val fit = fixtureFit()
        val unsafe = listOf(
            "../activity.fit",
            "a/../../activity.fit",
            "/activity.fit",
            "..\\activity.fit",
            "C:activity.fit",
        )
        for (name in unsafe) {
            val archive = zip(name to bytes(fit))
            assertNull(name, FitRuns.fitBytes(archive.inputStream()))
        }
        // An unsafe name before the FIT entry refuses the archive too.
        val archive = zip("../notes.txt" to zeros(1), "activity.fit" to bytes(fit))
        assertNull(FitRuns.fitBytes(archive.inputStream()))
    }

    @Test
    fun safeEntryNames() {
        assertTrue(FitRuns.isSafeEntryName("123_ACTIVITY.fit"))
        assertTrue(FitRuns.isSafeEntryName("folder/123_ACTIVITY.fit"))
        assertTrue(FitRuns.isSafeEntryName("a..b.fit"))
        assertFalse(FitRuns.isSafeEntryName(""))
        assertFalse(FitRuns.isSafeEntryName("a/../b.fit"))
        assertFalse(FitRuns.isSafeEntryName("\\b.fit"))
        assertFalse(FitRuns.isSafeEntryName("a\u0000.fit"))
    }

    @Test
    fun aDamagedZipIsNotAFit() {
        val archive = zip("activity.fit" to bytes(fixtureFit()))
        assertNull(FitRuns.fitBytes(archive.copyOfRange(0, archive.size / 2).inputStream()))
    }

    @Test
    fun aLargeNormalActivityStillUnzips() {
        // A FIT file of 20 MiB: about two days recorded every second, well over any usual activity.
        val fit = fixtureFit()
        val large = fit + ByteArray(20 * 1024 * 1024 - fit.size)
        val archive = zip("123_ACTIVITY.fit" to bytes(large))
        val bytes = FitRuns.fitBytes(archive.inputStream())
        assertNotNull(bytes)
        assertEquals(large.size, bytes!!.size)
    }

    @Test
    fun theStoreReportsADownloadOverTheCapAsUnreadable() = runTest {
        val repo = object : GarminRepository by FakeGarminRepository() {
            override suspend fun downloadActivityFile(id: Long, target: File) =
                ActivityFileDownload.TooLarge
        }
        val dispatcher = StandardTestDispatcher(testScheduler)
        val store = ActivityRunsStore(repo, dir, SessionFence(), dispatcher, dispatcher)
        assertEquals(FitFileResult.Unreadable, store.load(ACTIVITY_ID))
        assertTrue(dir.walkTopDown().none { it.isFile })
    }

    @Test
    fun theStoreReportsAZipBombAsUnreadable() = runTest {
        val bomb = zip("bomb.fit" to zeros(FitLimits.MAX_FIT_BYTES + 1))
        val repo = object : GarminRepository by FakeGarminRepository() {
            override suspend fun downloadActivityFile(
                id: Long,
                target: File,
            ): ActivityFileDownload {
                target.parentFile?.mkdirs()
                target.writeBytes(bomb)
                return ActivityFileDownload.Saved
            }
        }
        val dispatcher = StandardTestDispatcher(testScheduler)
        val store = ActivityRunsStore(repo, dir, SessionFence(), dispatcher, dispatcher)
        assertEquals(FitFileResult.Unreadable, store.load(ACTIVITY_ID))
        assertTrue(dir.walkTopDown().none { it.isFile })
    }

    private companion object {
        const val ACTIVITY_ID = 7L
    }
}
