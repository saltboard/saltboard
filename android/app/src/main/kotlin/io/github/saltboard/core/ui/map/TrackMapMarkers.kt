// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.ui.graphics.Color
import androidx.core.graphics.ColorUtils
import io.github.saltboard.core.ui.Format

/** 16 dp disk with a 4x4 black/white checker and a thin white ring (design.md 6: end marker). */
internal fun finishFlagBitmap(context: Context): Bitmap {
    val metrics = context.resources.displayMetrics
    val size = (16 * metrics.density).toInt().coerceAtLeast(16)
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    bitmap.density = metrics.densityDpi
    val canvas = Canvas(bitmap)
    val radius = size / 2f
    val ring = (1.5f * metrics.density).coerceAtLeast(1f)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = android.graphics.Color.WHITE
    canvas.drawCircle(radius, radius, radius, paint)
    val inner = radius - ring
    val clip = Path().apply { addCircle(radius, radius, inner, Path.Direction.CW) }
    canvas.save()
    canvas.clipPath(clip)
    val cells = 4
    val cell = size / cells.toFloat()
    for (row in 0 until cells) {
        for (col in 0 until cells) {
            paint.color =
                if ((row + col) % 2 ==
                    0
                ) {
                    android.graphics.Color.BLACK
                } else {
                    android.graphics.Color.WHITE
                }
            canvas.drawRect(col * cell, row * cell, (col + 1) * cell, (row + 1) * cell, paint)
        }
    }
    canvas.restore()
    return bitmap
}

/** 22 dp disk in the run color with a white ring and the run number (run start markers). */
internal fun numberMarkerBitmap(context: Context, number: Int, argb: Int): Bitmap {
    val metrics = context.resources.displayMetrics
    val size = (22 * metrics.density).toInt().coerceAtLeast(22)
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    bitmap.density = metrics.densityDpi
    val canvas = Canvas(bitmap)
    val radius = size / 2f
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = android.graphics.Color.WHITE
    canvas.drawCircle(radius, radius, radius, paint)
    paint.color = argb or (0xFF shl 24)
    canvas.drawCircle(radius, radius, radius - 2 * metrics.density, paint)
    val text = Format.integer(number)
    val fill = argb or (0xFF shl 24)
    // Light run colors (dark theme) get dark digits so the number keeps its contrast.
    paint.color =
        if (ColorUtils.calculateLuminance(fill) >
            0.45
        ) {
            android.graphics.Color.BLACK
        } else {
            android.graphics.Color.WHITE
        }
    paint.textAlign = Paint.Align.CENTER
    paint.typeface = android.graphics.Typeface.DEFAULT_BOLD
    paint.textSize = (if (text.length > 2) 9f else 11f) * metrics.density
    val baseline = radius - (paint.descent() + paint.ascent()) / 2
    canvas.drawText(text, radius, baseline, paint)
    return bitmap
}

/** trendGood light (design.md 6: start marker). */
internal val START_GREEN = android.graphics.Color.rgb(0x1A, 0x6B, 0x3C)
