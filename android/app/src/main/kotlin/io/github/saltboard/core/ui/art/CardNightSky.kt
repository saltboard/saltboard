// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.LayoutDirection

/*
 * The night sky (docs/ux-art.md §6.4): the Today Sleep card's tonal art. A crescent moon with
 * three small four-point stars in the card's top end corner, and a calm night swell (the row
 * wave's two layers, CardWaveLayout.kt) inside the card's bottom padding. Flat tonal shapes:
 * `primary` blended into the card as opaque colours, so overlaps never add up. Static,
 * decorative, no inset: the card keeps its size with the art on or off. Original geometry,
 * drawn here; no third-party data.
 */

/**
 * A round shape of the sky: its centre [endDp] from the card's end edge and [topDp] from its
 * top, [radiusDp] in size.
 */
internal data class NightSkyMark(val endDp: Float, val topDp: Float, val radiusDp: Float)

/** The moon's disc, between the header's text and its chevron at 100 % font. */
internal val NightMoon = NightSkyMark(endDp = 72f, topDp = 26f, radiusDp = 13f)

/**
 * The disc cut out of [NightMoon] to leave a crescent lit on its start side: shifted towards the
 * end and up, a little smaller than the moon.
 */
internal val NightMoonShadow = NightSkyMark(endDp = 64f, topDp = 22f, radiusDp = 11.5f)

/** The four-point stars around the moon (radius = half the span of a star's points). */
internal val NightStars: List<NightSkyMark> = listOf(
    NightSkyMark(endDp = 108f, topDp = 14f, radiusDp = 3.5f),
    NightSkyMark(endDp = 96f, topDp = 36f, radiusDp = 2.5f),
    NightSkyMark(endDp = 40f, topDp = 10f, radiusDp = 3f),
)

/** The lowest point (dp from the card's top) any mark of the sky reaches. */
internal fun nightSkyBottomDp(): Float = (NightStars + NightMoon).maxOf { it.topDp + it.radiusDp }

/** The swell's band height on a card [cardWidthDp] wide: the row wave's 10..12 dp. */
internal fun nightSwellHeightDp(cardWidthDp: Float): Float =
    cardWaveHeightDp(cardWidthDp, CardWaveSize.Row)

/**
 * Tonal strength (alpha of `primary` over the card, before [tonalAlphaScale]) of each shape: the
 * moon and the stars, then the swell's back and front layer. All at most 0.12, below the tonal cap
 * of 0.16 ([TONAL_ALPHA_CAP]), so `onSurfaceVariant` text over the moon keeps ≥ 7:1 in the
 * default schemes.
 */
internal val NightSkyAlphas = listOf(0.12f, 0.12f, 0.06f, 0.10f)

/**
 * The opaque colours of the night sky on a card of colour [card], in the order of
 * [NightSkyAlphas]: `primary` blended into the card, scaled down with dynamic colour by
 * [tonalAlphaScale] (measured against the card) when a strong wallpaper `primary` would pass
 * 1.3:1 in light or 1.4:1 in dark.
 */
fun nightSkyColors(card: Int, primary: Int, dark: Boolean): List<Int> {
    val scale = tonalAlphaScale(primary, card, dark)
    return NightSkyAlphas.map { blendArgb(card, primary, it * scale) }
}

/**
 * Draws the night sky behind the content of a card of colour [containerColor], clipped to
 * [shape]. The moon and the stars sit at the card's end (mirrored in right-to-left layouts with
 * the rest of the card; the motif has no direction of its own); the swell runs along the bottom
 * edge inside the content's bottom padding, which must be at least [nightSwellHeightDp].
 */
@Composable
internal fun Modifier.nightSky(shape: Shape, containerColor: Color): Modifier {
    val card = containerColor.toArgb()
    val primary = MaterialTheme.colorScheme.primary.toArgb()
    val dark = containerColor.luminance() < 0.5f
    val colors = remember(card, primary, dark) {
        nightSkyColors(card, primary, dark).map { Color(it) }
    }
    return drawWithCache {
        val dp = density
        val w = size.width
        val h = size.height
        val rtl = layoutDirection == LayoutDirection.Rtl
        fun centre(mark: NightSkyMark) =
            Offset(if (rtl) mark.endDp * dp else w - mark.endDp * dp, mark.topDp * dp)
        fun disc(mark: NightSkyMark) = Path().apply {
            addOval(Rect(centre(mark), mark.radiusDp * dp))
        }
        val moon = Path.combine(PathOperation.Difference, disc(NightMoon), disc(NightMoonShadow))
        val stars = Path().apply { NightStars.forEach { addStar(centre(it), it.radiusDp * dp) } }
        val widthDp = w / dp
        val band = nightSwellHeightDp(widthDp) * dp
        val top = h - band
        val step = 3f * dp
        val swell = CardWaveRowLayers.map { layer ->
            Path().apply {
                var x = 0f
                moveTo(x, top + cardWaveY(layer, x / dp, widthDp) * band)
                while (x < w) {
                    x = (x + step).coerceAtMost(w)
                    lineTo(x, top + cardWaveY(layer, x / dp, widthDp) * band)
                }
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
        }
        val outline = shape.createOutline(size, layoutDirection, this)
        val clip = Path().apply { addOutline(outline) }
        onDrawBehind {
            clipPath(clip) {
                drawPath(swell[0], colors[2])
                drawPath(swell[1], colors[3])
                drawPath(stars, colors[1])
                drawPath(moon, colors[0])
            }
        }
    }
}

/** A four-point star with concave sides, its points [radius] from [centre]. */
private fun Path.addStar(centre: Offset, radius: Float) {
    val (x, y) = centre
    moveTo(x, y - radius)
    quadraticTo(x, y, x + radius, y)
    quadraticTo(x, y, x, y + radius)
    quadraticTo(x, y, x - radius, y)
    quadraticTo(x, y, x, y - radius)
    close()
}
