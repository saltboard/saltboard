// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.picture

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Matrix
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.min

/**
 * Makes the small square picture the app shows out of a file from the internet. Only a PNG, JPEG or
 * WebP file gets as far as Android's decoder, by its first bytes and not by what the server calls it,
 * and only with sides of at most [MAX_SIDE] pixels, which are read before any pixel. Everything else,
 * and a file the decoder cannot read to its end, is no picture. Of an animation it takes the first
 * frame.
 */
internal object PictureDecoder {
    /** The side of the picture that is kept, px: 40 dp on the densest screens, and a little more. */
    const val SIDE = 192

    /** The longest side a file may have, px. */
    const val MAX_SIDE = 4096

    private const val WEBP_MARK_AT = 8
    private val PNG = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
    private val JPEG = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())
    private val RIFF = "RIFF".toByteArray()
    private val WEBP = "WEBP".toByteArray()

    /** The middle of the picture in [file], at most [SIDE] px wide; null when it holds none. */
    fun decode(file: ByteArray): Bitmap? {
        if (!isPicture(file)) return null
        // Also an OutOfMemoryError: a picture that does not fit is no picture.
        return runCatching { middle(file) }.getOrNull()
    }

    private fun isPicture(file: ByteArray): Boolean = file.has(PNG) || file.has(JPEG) ||
        (file.has(RIFF) && file.has(WEBP, WEBP_MARK_AT))

    private fun ByteArray.has(mark: ByteArray, at: Int = 0): Boolean =
        size >= at + mark.size && mark.indices.all { this[at + it] == mark[it] }

    private fun middle(file: ByteArray): Bitmap {
        // ImageDecoder throws for a file that is cut off; BitmapFactory would fill the rest with grey.
        val source = ImageDecoder.createSource(ByteBuffer.wrap(file))
        val read = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val sides = info.size
            require(max(sides.width, sides.height) <= MAX_SIDE) { "Too large" }
            // The largest power of two that leaves at least SIDE px.
            val shorter = min(sides.width, sides.height)
            decoder.setTargetSampleSize(Integer.highestOneBit(max(1, shorter / SIDE)))
            decoder.setOnPartialImageListener { true }
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        val side = min(read.width, read.height)
        val scale = min(1f, SIDE.toFloat() / side)
        return Bitmap.createBitmap(
            read,
            (read.width - side) / 2,
            (read.height - side) / 2,
            side,
            side,
            Matrix().apply { setScale(scale, scale) },
            true,
        )
    }
}
