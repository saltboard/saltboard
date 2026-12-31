// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.picture

import android.graphics.Bitmap
import io.github.saltboard.qa.SyntheticPicture
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.util.zip.CRC32
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * What of a file from the internet becomes a picture ([PictureDecoder]), with Android's decoder.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class PictureDecoderTest {
    private fun file(
        width: Int,
        height: Int,
        format: Bitmap.CompressFormat = Bitmap.CompressFormat.PNG,
    ): ByteArray {
        val whole = SyntheticPicture.bitmap(maxOf(width, height))
        return ByteArrayOutputStream().also {
            Bitmap.createBitmap(whole, 0, 0, width, height).compress(format, 100, it)
        }.toByteArray()
    }

    @Test
    fun aPictureBecomesASmallSquare() {
        listOf(
            Bitmap.CompressFormat.PNG,
            Bitmap.CompressFormat.JPEG,
            Bitmap.CompressFormat.WEBP_LOSSLESS,
        ).forEach { format ->
            val picture = checkNotNull(PictureDecoder.decode(file(800, 600, format))) { "$format" }
            assertEquals("$format", 192 to 192, picture.width to picture.height)
        }
        val small = checkNotNull(PictureDecoder.decode(file(50, 80)))
        assertEquals("never enlarged", 50 to 50, small.width to small.height)
    }

    @Test
    fun theColoursStay() {
        val picture = checkNotNull(PictureDecoder.decode(file(384, 384)))
        assertEquals(SyntheticPicture.FIRST, picture.getPixel(20, 20))
        assertEquals(SyntheticPicture.SECOND, picture.getPixel(170, 20))
    }

    @Test
    fun whatIsNoPictureIsNone() {
        val png = file(64, 64)
        listOf(
            "nothing" to ByteArray(0),
            "text" to "<html><body>Not found</body></html>".toByteArray(),
            "svg" to "<svg xmlns='http://www.w3.org/2000/svg'/>".toByteArray(),
            "gif" to "GIF89a".toByteArray() + ByteArray(64),
            "only the first bytes" to png.copyOf(8),
            "a broken header" to png.copyOf(20),
            "noise after the first bytes" to png.copyOf(8) + ByteArray(500) { it.toByte() },
            "riff without webp" to "RIFF0000WAVE".toByteArray() + ByteArray(64),
        ).forEach { (name, bytes) -> assertNull(name, PictureDecoder.decode(bytes)) }
    }

    /** A download that ended early would otherwise stay as a picture with a grey part. */
    @Test
    fun aFileThatIsCutOffIsNone() {
        listOf(
            Bitmap.CompressFormat.PNG,
            Bitmap.CompressFormat.JPEG,
            Bitmap.CompressFormat.WEBP_LOSSLESS,
        ).forEach { format ->
            val whole = file(800, 600, format)
            assertNotNull("$format", PictureDecoder.decode(whole))
            assertNull("$format", PictureDecoder.decode(whole.copyOf(whole.size / 2)))
        }
    }

    /** The sides are read before a pixel is: this file claims 1.6 billion of them. */
    @Test
    fun hugeSidesAreRefused() {
        assertNull(PictureDecoder.decode(header(40_000, 40_000)))
        assertNull(PictureDecoder.decode(header(PictureDecoder.MAX_SIDE + 1, 10)))
        assertNull(PictureDecoder.decode(header(10, Int.MAX_VALUE)))
        assertNotNull(PictureDecoder.decode(file(PictureDecoder.MAX_SIDE, 40)))
    }

    /** A PNG file that starts with sides of [width] and [height] and has no pixels. */
    private fun header(width: Int, height: Int): ByteArray {
        val chunk = ByteArrayOutputStream().also { bytes ->
            DataOutputStream(bytes).apply {
                writeBytes("IHDR")
                writeInt(width)
                writeInt(height)
                write(byteArrayOf(8, 6, 0, 0, 0))
            }
        }.toByteArray()
        return ByteArrayOutputStream().also { bytes ->
            DataOutputStream(bytes).apply {
                write(file(1, 1).copyOf(8))
                writeInt(chunk.size - 4)
                write(chunk)
                writeInt(CRC32().apply { update(chunk) }.value.toInt())
            }
        }.toByteArray()
    }
}
