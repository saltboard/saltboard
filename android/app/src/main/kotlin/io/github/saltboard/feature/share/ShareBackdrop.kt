// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import io.github.saltboard.core.ui.art.SceneBox
import io.github.saltboard.core.ui.theme.PartColors
import kotlin.math.PI
import kotlin.math.sin

/**
 * Fixed palette of a share style (3.2): sky gradient, sun, wave bands (back to front), foam, the frosted panel and
 * its ink. Never dynamic color, so the image looks the same on every phone. Ink contrast on the panel:
 * Sunset 12.3:1, Night 14.0:1; secondary ink at least 6.7:1.
 */
@Immutable
data class SharePalette(
    val sky: List<Color>,
    val sunTop: Color,
    val sunBottom: Color,
    val waves: List<Color>,
    val foam: Color,
    val stars: Boolean,
    val panel: Color,
    val ink: Color,
    val inkSecondary: Color,
    /** Light map style for Sunset and Lagoon, dark for Night. */
    val darkMap: Boolean,
    /** The tracks, bars and numbers of joined sessions, at least 3:1 on the panel and the maps. */
    val parts: PartColors = if (darkMap) PartColors.Dark else PartColors.Light,
) {
    companion object {
        fun of(style: ShareStyle): SharePalette = when (style) {
            ShareStyle.Night -> SharePalette(
                sky = listOf(Color(0xFF06121F), Color(0xFF0B2A44), Color(0xFF3A3352)),
                sunTop = Color(0xFFFF9A4A),
                sunBottom = Color(0xFFE8505B),
                waves = listOf(
                    Color(0xFF1C6F86),
                    Color(0xFF155F7A),
                    Color(0xFF0E4E6C),
                    Color(0xFF0A3F5E),
                    Color(0xFF072F4C),
                ),
                foam = Color(0x66CFF3EC),
                stars = true,
                panel = Color(0xD60E1C26),
                ink = Color(0xFFF2F7F8),
                inkSecondary = Color(0xFFB9C9D2),
                darkMap = true,
            )

            ShareStyle.Lagoon -> SharePalette(
                sky = listOf(Color(0xFFE9FFF9), Color(0xFFC4F5EA), Color(0xFF8DEBDF)),
                sunTop = Color(0xFFFFE08A),
                sunBottom = Color(0xFFFFB23F),
                waves = listOf(
                    Color(0xFF38C2C4),
                    Color(0xFF1FA597),
                    Color(0xFF0E8C7E),
                    Color(0xFF0E7C6B),
                    Color(0xFF00574D),
                ),
                foam = Color(0x99FFFFFF),
                stars = false,
                panel = Color(0xE0FFFFFF),
                ink = Color(0xFF003731),
                inkSecondary = Color(0xFF2F5550),
                darkMap = false,
            )

            else -> SharePalette(
                sky = listOf(Color(0xFFFFF6E8), Color(0xFFFFE2C2), Color(0xFFFFC9A6)),
                sunTop = Color(0xFFFFC24B),
                sunBottom = Color(0xFFFF7A3D),
                waves = listOf(
                    Color(0xFF3CC3C4),
                    Color(0xFF1C9DB5),
                    Color(0xFF1385A6),
                    Color(0xFF0E6E96),
                    Color(0xFF0B5A86),
                ),
                foam = Color(0x99FFFFFF),
                stars = false,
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
 * layered waves with foam dashes below, stars at night. Stars and foam stay out from under the panel and the pill
 * ([covers], read while drawing). Deterministic (no randomness), decorative only.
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
    if (p.stars) drawStars(horizonY, texts)
    // Sun on the horizon, cut by the water.
    val sunR = w * 0.11f
    val sunCenter = Offset(w * 0.72f, horizonY)
    clipRect(bottom = horizonY) {
        drawCircle(
            Brush.verticalGradient(
                listOf(p.sunTop, p.sunBottom),
                startY = horizonY - sunR,
                endY = horizonY,
            ),
            sunR,
            sunCenter,
        )
    }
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
