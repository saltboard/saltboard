// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.fit.FitLimits
import io.github.saltboard.testing.RecordingDispatcher
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType
import okhttp3.ResponseBody
import okio.Buffer
import okio.BufferedSource
import okio.ForwardingSource
import okio.Source
import okio.Timeout
import okio.buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * [DefaultGarminRepository]'s activities: the paged search with its offset, limit and filters,
 * and the activity file streamed to its target within the size cap (a cut-off or oversized
 * download leaves no file). All bodies are synthetic.
 */
class DefaultGarminRepositoryActivitiesTest : DefaultGarminRepositoryTestBase() {
    // ------------------------------------------------------------------ activities

    @Test
    fun anActivityPageSendsOffsetLimitAndFilters() = runBlocking {
        val repo = repository { Answer(body = "[]") }
        val week = DateRange(LocalDate.parse("2026-11-09"), LocalDate.parse("2026-11-15"))
        repo.activities(start = 40, limit = 20, range = week, activityType = "running")
        repo.activities(start = 0, limit = 20)
        val (filtered, open) = requests.map { it.url }
        assertEquals("40", filtered.queryParameter("start"))
        assertEquals("20", filtered.queryParameter("limit"))
        assertEquals("2026-11-09", filtered.queryParameter("startDate"))
        assertEquals("2026-11-15", filtered.queryParameter("endDate"))
        assertEquals("running", filtered.queryParameter("activityType"))
        assertNull(open.queryParameter("startDate"))
        assertNull(open.queryParameter("activityType"))
    }

    @Test
    fun activitiesInPagesThroughTheSearchUntilAShortPage() = runBlocking {
        val total = 230
        val repo = repository { request ->
            val start = request.url.queryParameter("start")!!.toInt()
            val limit = request.url.queryParameter("limit")!!.toInt()
            val ids = (start until minOf(start + limit, total)).map { total - it }
            Answer(body = ids.joinToString(",", "[", "]") { """{"activityId":$it}""" })
        }
        val all = repo.activitiesIn(DateRange(today.minusDays(400), today))
        assertEquals((230L downTo 1L).toList(), all.map { it.activityId })
        assertEquals(listOf("0", "100", "200"), requests.map { it.url.queryParameter("start") })
        assertTrue(requests.all { it.url.queryParameter("limit") == "100" })
    }

    @Test
    fun activitiesInKeepsPagingWhenGarminCapsThePageSilently() = runBlocking {
        // Only limit=40 is verified: a Garmin that returns at most 50 rows must not end the sweep.
        val total = 120
        val repo = repository { request ->
            val start = request.url.queryParameter("start")!!.toInt()
            val ids = (start until minOf(start + 50, total)).map { total - it }
            Answer(body = ids.joinToString(",", "[", "]") { """{"activityId":$it}""" })
        }
        val all = repo.activitiesIn(DateRange(today.minusDays(400), today))
        assertEquals((120L downTo 1L).toList(), all.map { it.activityId })
        assertEquals(listOf("0", "50", "100"), requests.map { it.url.queryParameter("start") })
    }

    @Test
    fun oneActivityWithoutAnIdDoesNotFailThePage() = runBlocking {
        val repo = repository {
            Answer(body = """[{"activityId":2},{"activityName":"broken"},{"activityId":1}]""")
        }
        val all = repo.activitiesIn(DateRange(today.minusDays(7), today))
        assertEquals(listOf(2L, 1L), all.map { it.activityId })
    }

    @Test
    fun theActivityFileIsStreamedToTheTargetOnTheIoDispatcher() = runBlocking {
        val dir = Files.createTempDirectory("saltboard-download").toFile()
        try {
            val target = File(dir, "nested/1.zip")
            val io = RecordingDispatcher(Dispatchers.IO)
            val repo = repository(io = io) { Answer(body = "PK-synthetic") }
            assertEquals(ActivityFileDownload.Saved, repo.downloadActivityFile(1L, target))
            assertEquals("PK-synthetic", target.readText())
            assertTrue(io.dispatches > 0)
            assertEquals("/download-service/files/activity/1", requests.single().url.encodedPath)

            val none = repository { Answer(body = null) }
            assertEquals(
                ActivityFileDownload.NoFile,
                none.downloadActivityFile(2L, File(dir, "2.zip")),
            )
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun aDownloadCutOffMidwayIsANetworkErrorAndLeavesNoFile() = runBlocking {
        val dir = Files.createTempDirectory("saltboard-download").toFile()
        try {
            val target = File(dir, "1.zip")
            val repo = repository(respondBody = { cutOffBody() })
            try {
                repo.downloadActivityFile(1L, target)
                fail("Expected a network error")
            } catch (e: GarminException.Network) {
                assertFalse(target.exists())
            }
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun aDownloadOverTheCapStopsThereAndLeavesNoFile() = runBlocking {
        val dir = Files.createTempDirectory("saltboard-download").toFile()
        try {
            val target = File(dir, "1.zip")
            val zeros = EndlessZeros(declaredLength = -1L)
            val repo = repository(respondBody = { zeros })
            assertEquals(ActivityFileDownload.TooLarge, repo.downloadActivityFile(1L, target))
            assertFalse(target.exists())
            // It stopped at the cap instead of reading the endless body.
            assertTrue(zeros.served <= FitLimits.MAX_DOWNLOAD_BYTES + 2 * 64 * 1024)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun aDeclaredLengthOverTheCapIsRefusedBeforeReading() = runBlocking {
        val dir = Files.createTempDirectory("saltboard-download").toFile()
        try {
            val target = File(dir, "1.zip")
            val zeros = EndlessZeros(declaredLength = FitLimits.MAX_DOWNLOAD_BYTES + 1)
            val repo = repository(respondBody = { zeros })
            assertEquals(ActivityFileDownload.TooLarge, repo.downloadActivityFile(1L, target))
            assertFalse(target.exists())
            assertEquals(0L, zeros.served)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun aLargeActivityFileUnderTheCapIsSavedWhole() = runBlocking {
        val dir = Files.createTempDirectory("saltboard-download").toFile()
        try {
            val target = File(dir, "1.zip")
            // A 24-hour activity recorded every second is well under 10 MB; twice that is kept.
            val size = 20L * 1024 * 1024
            val repo =
                repository(respondBody = { EndlessZeros(declaredLength = -1L, limit = size) })
            assertEquals(ActivityFileDownload.Saved, repo.downloadActivityFile(1L, target))
            assertEquals(size, target.length())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun copyAtMostCopiesUpToTheLimitAndRefusesOneByteMore() {
        val exact = ByteArrayOutputStream()
        assertTrue(copyAtMost(ByteArray(10).inputStream(), exact, 10))
        assertEquals(10, exact.size())
        val over = ByteArrayOutputStream()
        assertFalse(copyAtMost(ByteArray(11).inputStream(), over, 10))
        assertTrue(over.size() <= 10)
    }

    /** A body whose first bytes arrive, then the connection resets. */
    private fun cutOffBody(): ResponseBody = object : ResponseBody() {
        override fun contentType(): MediaType? = null

        override fun contentLength(): Long = -1L

        override fun source(): BufferedSource {
            val firstBytes = Buffer().writeUtf8("PK")
            return object : ForwardingSource(firstBytes) {
                private var sent = false

                override fun read(sink: Buffer, byteCount: Long): Long {
                    if (sent) throw IOException("connection reset")
                    sent = true
                    return super.read(sink, byteCount)
                }
            }.buffer()
        }
    }

    /**
     * A body of zeros: endless, or [limit] bytes long; [declaredLength] is its Content-Length
     * (-1 for none). [served] counts the bytes read from it.
     */
    private class EndlessZeros(
        private val declaredLength: Long,
        private val limit: Long = Long.MAX_VALUE,
    ) : ResponseBody() {
        var served = 0L
            private set

        override fun contentType(): MediaType? = null

        override fun contentLength(): Long = declaredLength

        override fun source(): BufferedSource = object : Source {
            override fun read(sink: Buffer, byteCount: Long): Long {
                if (served >= limit) return -1L
                val n = minOf(byteCount, CHUNK, limit - served)
                sink.write(ByteArray(n.toInt()))
                served += n
                return n
            }

            override fun timeout(): Timeout = Timeout.NONE

            override fun close() = Unit
        }.buffer()

        private companion object {
            const val CHUNK = 64L * 1024
        }
    }
}
