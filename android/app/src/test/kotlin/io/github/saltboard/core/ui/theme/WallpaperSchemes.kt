// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * The hues of [wallpaperScheme] that stand for every wallpaper, in degrees; null for a grey one.
 */
internal val WALLPAPER_HUES: List<Int?> = (0 until 360 step 30).toList() + null

/**
 * A scheme as the system derives it from a wallpaper of [hue] (null: a grey one, whose palettes are
 * all grey) in its default style ("tonal spot"): the M3 tones, with the saturation of the primary,
 * secondary and neutral palettes. Roles that no test reads keep M3's baseline.
 */
internal fun wallpaperScheme(hue: Int?, dark: Boolean): ColorScheme {
    fun strong(tone: Int) = lch(tone, 36.0, hue)
    fun quiet(tone: Int) = lch(tone, 16.0, hue)
    fun grey(tone: Int) = lch(tone, 0.0, hue)
    return if (dark) {
        darkColorScheme(
            primary = strong(80),
            onPrimary = strong(20),
            surfaceTint = strong(80),
            secondary = quiet(80),
            onSecondary = quiet(20),
            secondaryContainer = quiet(30),
            background = grey(6),
            surface = grey(6),
            onSurface = grey(90),
            onSurfaceVariant = grey(80),
            outline = grey(60),
            outlineVariant = grey(30),
            surfaceContainerLowest = grey(4),
            surfaceContainerLow = grey(10),
            surfaceContainer = grey(12),
            surfaceContainerHigh = grey(17),
            surfaceContainerHighest = grey(22),
        )
    } else {
        lightColorScheme(
            primary = strong(40),
            onPrimary = strong(100),
            surfaceTint = strong(40),
            secondary = quiet(40),
            onSecondary = quiet(100),
            secondaryContainer = quiet(90),
            background = grey(98),
            surface = grey(98),
            onSurface = grey(10),
            onSurfaceVariant = grey(30),
            outline = grey(50),
            outlineVariant = grey(80),
            surfaceContainerLowest = grey(100),
            surfaceContainerLow = grey(96),
            surfaceContainer = grey(94),
            surfaceContainerHigh = grey(92),
            surfaceContainerHighest = grey(90),
        )
    }
}

/** How saturated this colour is: its CIELAB chroma, 0 for a grey. */
internal fun Color.chroma(): Double = convert(ColorSpaces.CieLab).let {
    hypot(it.green.toDouble(), it.blue.toDouble())
}

/** The colour of a [tone] (CIE L*), [chroma] and [hue]; white has no hue, and null is a grey. */
private fun lch(tone: Int, chroma: Double, hue: Int?): Color {
    val angle = Math.toRadians((hue ?: 0).toDouble())
    val reach = if (tone == 100 || hue == null) 0.0 else chroma
    return Color(
        tone.toFloat(),
        (reach * cos(angle)).toFloat(),
        (reach * sin(angle)).toFloat(),
        colorSpace = ColorSpaces.CieLab,
    ).convert(ColorSpaces.Srgb)
}
