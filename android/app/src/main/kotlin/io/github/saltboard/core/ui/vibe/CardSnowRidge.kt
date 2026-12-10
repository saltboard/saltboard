// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.vibe

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import kotlin.math.PI
import kotlin.math.cos

/*
 * The snow ridge (docs/ux-art.md §8.1): the winter sports' card decoration instead of the
 * surf wave, which belongs to the water sports. A far mountain ridge in a tonal colour and a near
 * snow drift with a fine edge, along the stats card's bottom. Static, decorative, never under text.
 */

/** Band height of the snow ridge: the stats wave's ([CardWaveSize.Stats]), for the same rhythm. */
fun cardSnowRidgeHeightDp(cardWidthDp: Float): Float =
    cardWaveHeightDp(cardWidthDp, CardWaveSize.Stats)

/** Highest point of the ridge as a fraction of the band height, measured down from the band top. */
internal const val SNOW_RIDGE_PEAK = 0.04f

/** Bottom inset (dp) the ridge adds below content with [contentBottomPaddingDp] of padding. */
fun cardSnowRidgeInsetDp(cardWidthDp: Float, contentBottomPaddingDp: Float): Float {
    val needed =
        cardSnowRidgeHeightDp(cardWidthDp) * (1f - SNOW_RIDGE_PEAK) + CARD_WAVE_CLEARANCE_DP
    return (needed - contentBottomPaddingDp).coerceAtLeast(0f)
}

/** Peaks of the far ridge: (x as a fraction of the card width, y as a fraction of the band). */
private val RIDGE_PEAKS = listOf(
    0f to 0.62f,
    0.10f to 0.30f,
    0.17f to 0.50f,
    0.27f to SNOW_RIDGE_PEAK,
    0.38f to 0.46f,
    0.47f to 0.24f,
    0.56f to 0.52f,
    0.70f to 0.12f,
    0.82f to 0.48f,
    0.90f to 0.30f,
    1f to 0.58f,
)

/** The far ridge's height at [xFraction] (0..1 across the card), as a fraction of the band. */
internal fun snowRidgeFarY(xFraction: Float): Float {
    val x = xFraction.coerceIn(0f, 1f)
    val i = RIDGE_PEAKS.indexOfLast { it.first <= x }.coerceIn(0, RIDGE_PEAKS.size - 2)
    val (x0, y0) = RIDGE_PEAKS[i]
    val (x1, y1) = RIDGE_PEAKS[i + 1]
    return y0 + (y1 - y0) * (x - x0) / (x1 - x0)
}

/** The near snow drift's height at [xFraction]: a long, low swell (0.62..0.78 of the band). */
internal fun snowRidgeNearY(xFraction: Float): Float =
    0.70f + 0.08f * cos(2f * PI.toFloat() * (xFraction * 1.3f + 0.15f))

/** Whether a peak is high enough to carry a snow cap (the upper 30 % of the band). */
private fun isCap(y: Float) = y < 0.3f

/** Draws the snow ridge in the bottom band of the card, clipped to [shape]. */
@Composable
internal fun Modifier.snowRidge(shape: Shape, containerColor: Color): Modifier {
    val scheme = MaterialTheme.colorScheme
    val dark = containerColor.luminance() < 0.5f
    val ridge = lerp(containerColor, scheme.primaryContainer, if (dark) 0.75f else 0.9f)
    val cap = lerp(containerColor, Color.White, if (dark) 0.35f else 1f)
    val drift = lerp(containerColor, Color.White, if (dark) 0.14f else 0.75f)
    val edge = scheme.primary.copy(alpha = if (dark) 0.45f else 0.35f)
    return drawWithCache {
        val w = size.width
        val h = size.height
        val band = cardSnowRidgeHeightDp(w / density) * density
        val top = h - band
        val far = Path().apply {
            moveTo(0f, h)
            for (x in 0..100) {
                val f = x / 100f
                lineTo(f * w, top + snowRidgeFarY(f) * band)
            }
            lineTo(w, h)
            close()
        }
        // A snow cap under every high peak: a small triangle hanging from its tip.
        val caps = Path().apply {
            RIDGE_PEAKS.filter { isCap(it.second) }.forEach { (px, py) ->
                val depth = (0.3f - py) * band + band * 0.08f
                val x = px * w
                val y = top + py * band
                moveTo(x, y)
                lineTo(x + depth * 1.1f, y + depth)
                lineTo(x + depth * 0.3f, y + depth * 0.7f)
                lineTo(x - depth * 0.4f, y + depth * 1.05f)
                lineTo(x - depth * 1.0f, y + depth)
                close()
            }
        }
        val nearLine = Path()
        val near = Path().apply {
            moveTo(0f, h)
            for (x in 0..60) {
                val f = x / 60f
                val y = top + snowRidgeNearY(f) * band
                lineTo(f * w, y)
                if (x == 0) nearLine.moveTo(0f, y) else nearLine.lineTo(f * w, y)
            }
            lineTo(w, h)
            close()
        }
        val clip = Path().apply {
            addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache))
        }
        onDrawWithContent {
            clipPath(clip) {
                drawPath(far, ridge)
                drawPath(caps, cap)
                drawPath(near, drift)
                drawPath(nearLine, edge, style = Stroke(width = 1.5f * density))
            }
            drawContent()
        }
    }
}
