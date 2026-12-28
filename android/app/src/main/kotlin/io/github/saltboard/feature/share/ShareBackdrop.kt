// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import io.github.saltboard.core.ui.art.SceneBox
import io.github.saltboard.core.ui.art.SceneLight
import io.github.saltboard.core.ui.theme.PartColors
import kotlin.math.PI
import kotlin.math.sin

/**
 * Fixed palette of a share look (3.2): sky gradient, sun or moon, wave bands (back to front), foam,
 * the frosted panel and its ink. Never dynamic color, so the image looks the same on every phone. Ink contrast on the panel:
 * Sunset 12.3:1, Night 14.0:1; secondary ink at least 6.7:1.
 */
@Immutable
data class SharePalette(
    val sky: List<Color>,
    /** The sun from its top to its foot, or the dark and the lit part of the moon ([light]). */
    val disc: Pair<Color, Color>,
    val waves: List<Color>,
    val foam: Color,
    /** What stands in the sky: the sun on the horizon or high above it, or the moon with the stars. */
    val light: SceneLight,
    val panel: Color,
    val ink: Color,
    val inkSecondary: Color,
    /** Dark map style for Night, light for the others. */
    val darkMap: Boolean,
    /** The tracks, bars and numbers of joined sessions, at least 3:1 on the panel and the maps. */
    val parts: PartColors = if (darkMap) PartColors.Dark else PartColors.Light,
) {
    companion object {
        fun of(look: ShareLook): SharePalette = when (look) {
            // Sunset with the sky and the sun of the day.
            ShareLook.Day -> of(ShareLook.Sunset).copy(
                sky = listOf(Color(0xFF58B9EE), Color(0xFF93D5F6), Color(0xFFD3F0FA)),
                disc = Color(0xFFFFE873) to Color(0xFFFFCB3D),
                light = look.light,
            )

            ShareLook.Night -> SharePalette(
                sky = listOf(Color(0xFF0A1434), Color(0xFF1A2C5E), Color(0xFF484482)),
                disc = Color(0xFF4C5C94) to Color(0xFFF3E7C4),
                waves = listOf(
                    Color(0xFF2B6A96),
                    Color(0xFF1D5580),
                    Color(0xFF17446D),
                    Color(0xFF113459),
                    Color(0xFF0B2546),
                ),
                foam = Color(0x66CFF3EC),
                light = look.light,
                panel = Color(0xD60E1C26),
                ink = Color(0xFFF2F7F8),
                inkSecondary = Color(0xFFB9C9D2),
                darkMap = true,
            )

            ShareLook.Lagoon -> SharePalette(
                sky = listOf(Color(0xFFE9FFF9), Color(0xFFC4F5EA), Color(0xFF8DEBDF)),
                disc = Color(0xFFFFE08A) to Color(0xFFFFB23F),
                waves = listOf(
                    Color(0xFF38C2C4),
                    Color(0xFF1FA597),
                    Color(0xFF0E8C7E),
                    Color(0xFF0E7C6B),
                    Color(0xFF00574D),
                ),
                foam = Color(0x99FFFFFF),
                light = look.light,
                panel = Color(0xE0FFFFFF),
                ink = Color(0xFF003731),
                inkSecondary = Color(0xFF2F5550),
                darkMap = false,
            )

            ShareLook.Sunset -> SharePalette(
                sky = listOf(Color(0xFFFFF6E8), Color(0xFFFFE2C2), Color(0xFFFFC9A6)),
                disc = Color(0xFFFFC24B) to Color(0xFFFF7A3D),
                waves = listOf(
                    Color(0xFF3CC3C4),
                    Color(0xFF1C9DB5),
                    Color(0xFF1385A6),
                    Color(0xFF0E6E96),
                    Color(0xFF0B5A86),
                ),
                foam = Color(0x99FFFFFF),
                light = look.light,
                panel = Color(0xE0FFFFFF),
                ink = Color(0xFF0B3550),
                inkSecondary = Color(0xFF3B5A6E),
                darkMap = false,
            )
        }
    }
}

/**
 * The surf backdrop of the share image: sky over the top [horizon] fraction, the sun sitting on the horizon,
 * layered waves with foam dashes below; by day the sun high above it, at night the moon and stars. Stars and foam stay out
 * from under the panel and the pill ([covers], read while drawing). Deterministic (no randomness), decorative only.
 */
@Composable
fun ShareBackdrop(
    palette: SharePalette,
    horizon: Float,
    covers: () -> ShareCovers?,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) { drawBackdrop(palette, horizon, covers()) }
}

private fun DrawScope.drawBackdrop(p: SharePalette, horizon: Float, covers: ShareCovers?) {
    val texts = listOfNotNull(covers?.panel, covers?.pill)
    val w = size.width
    val h = size.height
    val horizonY = h * horizon
    drawRect(Brush.verticalGradient(p.sky, startY = 0f, endY = horizonY))
    drawSkyLight(p, horizonY, texts)
    // Wave bands: each a sine-topped band, darker towards the bottom.
    val bands = p.waves.size
    val waterH = h - horizonY
    for (i in 0 until bands) {
        val top = horizonY + waterH * (i.toFloat() / bands) * 0.92f
        val amp = h * 0.006f * (1 + i * 0.5f)
        val length = w / (1.3f + i * 0.35f)
        val phase = i * 1.7f
        val path = Path().apply {
            moveTo(0f, h)
            lineTo(0f, top)
            var x = 0f
            while (x <= w) {
                lineTo(x, top + amp * sin((x / length) * 2 * PI.toFloat() + phase))
                x += w / 60f
            }
            lineTo(w, top + amp * sin((w / length) * 2 * PI.toFloat() + phase))
            lineTo(w, h)
            close()
        }
        drawPath(path, p.waves[i])
        // Foam dashes along the crest.
        var fx = (i * 0.13f % 0.2f) * w
        while (fx < w) {
            val fy = top + amp * sin((fx / length) * 2 * PI.toFloat() + phase) + h * 0.012f
            val dash = SceneBox(fx, fy, fx + w * 0.035f, fy).grown(h * 0.0022f)
            if (texts.none(dash::overlaps)) {
                drawLine(
                    p.foam,
                    Offset(fx, fy),
                    Offset(fx + w * 0.035f, fy),
                    strokeWidth = h * 0.0022f,
                    cap = StrokeCap.Round,
                )
            }
            fx += w * 0.12f
        }
    }
    when (p.light) {
        SceneLight.Moon -> drawStripes(w * 0.72f, horizonY, texts, MOON_STRIPES, MOONLIGHT)
        SceneLight.HighSun -> drawStripes(w * 0.72f, horizonY, texts, SUN_STRIPES, Color.White)
        SceneLight.LowSun -> Unit
    }
}

/** What stands in the sky, clear of the [texts]: the sun on the horizon or high up, or the moon and stars. */
private fun DrawScope.drawSkyLight(p: SharePalette, horizonY: Float, texts: List<SceneBox>) {
    val w = size.width
    when (p.light) {
        SceneLight.Moon -> {
            drawStars(horizonY, texts)
            drawMoon(p.disc, Offset(w * 0.72f, horizonY - w * 0.06f), w * 0.045f)
        }

        SceneLight.HighSun -> {
            // Halfway up the sky that is free above the horizon, up to HIGH_SUN_MAX.
            val roof = texts.filter { it.bottom < horizonY }.maxOfOrNull { it.bottom } ?: 0f
            val up = ((horizonY - roof) / 2).coerceIn(w * 0.06f, w * HIGH_SUN_MAX)
            drawHighSun(p.disc, Offset(w * 0.72f, horizonY - up), w * 0.045f)
        }

        SceneLight.LowSun -> drawSun(p.disc, Offset(w * 0.72f, horizonY), w * 0.11f)
    }
}

/** The sun on the horizon, cut by the water. */
private fun DrawScope.drawSun(disc: Pair<Color, Color>, center: Offset, radius: Float) =
    clipRect(bottom = center.y) {
        val (top, foot) = disc
        drawCircle(
            Brush.verticalGradient(listOf(top, foot), center.y - radius, center.y),
            radius,
            center,
        )
    }

/** The sun of the day with its light in the air. */
private fun DrawScope.drawHighSun(disc: Pair<Color, Color>, center: Offset, radius: Float) {
    val (top, foot) = disc
    val glow = radius * HIGH_SUN_GLOW
    drawCircle(
        Brush.radialGradient(
            1 / HIGH_SUN_GLOW to SUNLIGHT.copy(alpha = 0.75f),
            0.6f to SUNLIGHT.copy(alpha = 0.26f),
            1f to SUNLIGHT.copy(alpha = 0f),
            center = center,
            radius = glow,
        ),
        glow,
        center,
    )
    drawCircle(
        Brush.verticalGradient(listOf(top, foot), center.y - radius, center.y + radius),
        radius,
        center,
    )
}

/** How high the sun of the day stands at most, as a share of the width, and how many radii its light reaches. */
private const val HIGH_SUN_MAX = 0.3f
private const val HIGH_SUN_GLOW = 2.6f

/** The light of the high sun in the air. */
private val SUNLIGHT = Color(0xFFFFF6C4)

/** The moon above the horizon: a crescent like the one of the sport scenes (design/sport-art/sky.py). */
private fun DrawScope.drawMoon(disc: Pair<Color, Color>, center: Offset, radius: Float) {
    val (dark, lit) = disc
    val glow = radius * MOON_GLOW
    drawCircle(
        Brush.radialGradient(
            0f to MOONLIGHT.copy(alpha = 0.4f),
            0.45f to MOONLIGHT.copy(alpha = 0.13f),
            1f to MOONLIGHT.copy(alpha = 0f),
            center = center,
            radius = glow,
        ),
        glow,
        center,
    )
    drawCircle(dark, radius, center)
    // The outer edge is half a circle, the inner one half an ellipse on the same diameter.
    val crescent = Path().apply {
        arcTo(Rect(center, radius), -90f, 180f, forceMoveTo = true)
        val inner = radius * (1 - 2 * MOON_LIT)
        arcTo(
            Rect(center.x - inner, center.y - radius, center.x + inner, center.y + radius),
            90f,
            -180f,
            forceMoveTo = false,
        )
        close()
    }
    rotate(MOON_TILT, center) { drawPath(crescent, lit) }
}

/** How much of the moon's width is lit, how far it leans (degrees) and how many radii its light reaches. */
private const val MOON_LIT = 0.36f
private const val MOON_TILT = 32f
private const val MOON_GLOW = 4f

/** The blue light of the moon in the air and on the water. */
private val MOONLIGHT = Color(0xFFA9C1EA)

/**
 * The stripes of moonlight on the water: how far below the horizon and half how wide, as shares of the
 * width of the image.
 */
private val MOON_STRIPES = listOf(
    0.022f to 0.030f,
    0.043f to 0.044f,
    0.066f to 0.024f,
    0.091f to 0.039f,
    0.118f to 0.050f,
    0.147f to 0.027f,
)

/** The same for the high sun: two short ones. */
private val SUN_STRIPES = listOf(0.022f to 0.040f, 0.043f to 0.024f)

/** The [stripes] of [light] on the water straight under the moon or the sun at [x], clear of the [texts]. */
private fun DrawScope.drawStripes(
    x: Float,
    horizonY: Float,
    texts: List<SceneBox>,
    stripes: List<Pair<Float, Float>>,
    light: Color,
) {
    val thick = size.width * 0.007f
    stripes.forEachIndexed { i, (below, half) ->
        val y = horizonY + below * size.width
        val middle = x + (if (i % 2 == 0) 1 else -1) * size.width * 0.005f
        val from = middle - half * size.width
        val to = middle + half * size.width
        if (texts.none(SceneBox(from, y, to, y).grown(thick)::overlaps)) {
            drawLine(
                light.copy(alpha = 0.55f),
                Offset(from, y),
                Offset(to, y),
                strokeWidth = thick,
                cap = StrokeCap.Round,
            )
        }
    }
}

/** A fixed scatter of small stars in the upper sky, clear of the [texts]. */
private fun DrawScope.drawStars(horizonY: Float, texts: List<SceneBox>) {
    for (i in 0 until 40) {
        val x = ((i * 97 + 13) % 100) / 100f * size.width
        val y = ((i * 61 + 7) % 100) / 100f * horizonY * 0.75f
        val radius = size.width * (0.0018f + (i % 2) * 0.0012f)
        if (texts.none(SceneBox(x, y, x, y).grown(radius)::overlaps)) {
            drawCircle(
                Color.White.copy(alpha = 0.35f + (i % 3) * 0.2f),
                radius = radius,
                center = Offset(x, y),
            )
        }
    }
}
