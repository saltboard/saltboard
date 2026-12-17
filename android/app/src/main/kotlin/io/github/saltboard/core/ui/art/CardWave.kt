// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset

/**
 * Draws [decoration] inside a card, behind its content, and adds the bottom inset it owns
 * ([CardDecoration.bottomInsetDp]). Put it on the card's content (inside the card's own
 * background) after `fillMaxWidth()` and before the content padding, whose bottom value is
 * [contentBottomPadding]. Decorative only: no semantics, never under text.
 *
 * @param shape the card's shape: the decoration is clipped to it.
 * @param containerColor the card's colour, the base the wave's tones are fitted against.
 */
@Composable
fun Modifier.cardDecoration(
    decoration: CardDecoration,
    shape: Shape,
    containerColor: Color,
    contentBottomPadding: Dp,
): Modifier = when (decoration) {
    CardDecoration.None -> this

    is CardDecoration.Wave -> if (decoration.size == CardWaveSize.Row) {
        rowWave(shape, containerColor)
    } else {
        cardWave(shape, containerColor, waveSize = decoration.size, bandKind = null)
            .cardDecorationInset(decoration, contentBottomPadding)
    }

    is CardDecoration.SportBand ->
        cardWave(shape, containerColor, waveSize = null, bandKind = decoration.kind)
            .cardDecorationInset(decoration, contentBottomPadding)

    CardDecoration.SnowRidge ->
        snowRidge(shape, containerColor).cardDecorationInset(decoration, contentBottomPadding)

    CardDecoration.NightSky -> nightSky(shape, containerColor)
}

/**
 * Only the bottom inset of [decoration], nothing drawn: for skeletons, so the loaded card and
 * its placeholder have the same height.
 */
fun Modifier.cardDecorationInset(decoration: CardDecoration, contentBottomPadding: Dp): Modifier =
    if (decoration == CardDecoration.None) {
        this
    } else {
        layout { measurable, constraints ->
            // Unbounded width (never in a card, which fills its width): the largest band.
            val widthDp = if (constraints.hasBoundedWidth) {
                constraints.maxWidth.toDp().value
            } else {
                Float.POSITIVE_INFINITY
            }
            val inset = decoration.bottomInsetDp(widthDp, contentBottomPadding.value).dp
                .roundToPx()
            val placeable = measurable.measure(constraints.offset(vertical = -inset))
            layout(placeable.width, placeable.height + inset) { placeable.place(0, 0) }
        }
    }

/**
 * The list-row wave ([CardWaveSize.Row]): two faint translucent layers in the row's bottom strip,
 * drawn over the row's own container (a segmented list item paints its container itself) and
 * clipped to [shape]. Translucent, so the strip stays readable; static (no roll-in: rows recycle
 * while scrolling); paths built once per size.
 */
@Composable
private fun Modifier.rowWave(shape: Shape, containerColor: Color): Modifier {
    val scheme = MaterialTheme.colorScheme
    val roles = CardWaveRoles(
        card = containerColor.toArgb(),
        primary = scheme.primary.toArgb(),
        primaryContainer = scheme.primaryContainer.toArgb(),
        tertiaryContainer = scheme.tertiaryContainer.toArgb(),
    )
    val dark = containerColor.luminance() < 0.5f
    val colors = remember(roles, dark) {
        cardWaveRowColors(roles, dark).map { (argb, alpha) -> Color(argb).copy(alpha = alpha) }
    }
    return drawWithCache {
        val paths = rowWavePaths(size.width, size.height, density)
        val outline = shape.createOutline(size, layoutDirection, this)
        val clip = Path().apply { addOutline(outline) }
        onDrawWithContent {
            drawContent()
            clipPath(clip) { paths.forEachIndexed { i, path -> drawPath(path, colors[i]) } }
        }
    }
}

/**
 * The list-row wave's two layers ([CardWaveRowLayers]), back to front, as closed paths filling
 * the bottom strip ([CardWaveSize.Row] band) of an area [w] × [h] px at [dp] px per dp. Shared by
 * the list-row wave and the night sky's swell (`CardNightSky.kt`), so both have one geometry.
 */
internal fun rowWavePaths(w: Float, h: Float, dp: Float): List<Path> {
    val widthDp = w / dp
    val band = cardWaveHeightDp(widthDp, CardWaveSize.Row) * dp
    val top = h - band
    val step = 3f * dp
    return CardWaveRowLayers.map { layer ->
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
}

/** Share of the card width a layer starts shifted by in the roll-in (drawn past the edges). */
private const val CARD_WAVE_ROLL_FRACTION = 0.18f

/** Width of the foam line along the front crest. */
private const val CARD_WAVE_FOAM_STROKE_DP = 1.5f

/** How far each layer travels in the roll-in, back to front: the near swell moves most. */
private val CardWaveRollDepth = listOf(0.5f, 0.75f, 1f)

/** Parsed paths of each sport band scene, once per process (main thread only, like composition). */
private val bandPathCache = HashMap<SportBandKind, List<Path>>()

private fun bandPaths(kind: SportBandKind): List<Path> = bandPathCache.getOrPut(kind) {
    cardBandArt(kind).layers.map { PathParser().parsePathString(it.d).toPath() }
}

/**
 * The card wave (docs/ux-art.md §6.1): three filled swell layers along the bottom of the
 * card, [cardWaveHeightDp] tall, clipped to [shape], in tones from [cardWaveColors], with a thin
 * foam line on the front crest. With a sport [bandKind] (docs/ux-art.md §6.2) the water is
 * [cardBandWaterDp] tall and the band's scene ([cardBandArt]) is drawn over it in the roles of
 * [cardBandColors]. On the card's first appearance the layers (and the scene, with the front
 * layer) roll in once from below with `motionScheme.slowSpatialSpec` (a gentle settle); never
 * looping, and still when "Remove animations" is on. Exactly one of [waveSize] and [bandKind] is
 * set.
 */
@Composable
private fun Modifier.cardWave(
    shape: Shape,
    containerColor: Color,
    waveSize: CardWaveSize?,
    bandKind: SportBandKind?,
): Modifier {
    val scheme = MaterialTheme.colorScheme
    val roles = CardWaveRoles(
        card = containerColor.toArgb(),
        primary = scheme.primary.toArgb(),
        primaryContainer = scheme.primaryContainer.toArgb(),
        tertiaryContainer = scheme.tertiaryContainer.toArgb(),
        tertiary = scheme.tertiary.toArgb(),
    )
    val dark = containerColor.luminance() < 0.5f
    val colors = remember(roles, dark) { cardBandColors(roles, dark).map { Color(it) } }
    val artPaths = remember(bandKind) { bandKind?.let { bandPaths(it) } }
    val artLayers = remember(bandKind) { bandKind?.let { cardBandArt(it).layers } }
    val rollIn = rememberCardWaveRollIn()
    return drawWithCache {
        val dp = density
        val w = size.width
        val h = size.height
        val widthDp = w / dp
        val waterDp = if (bandKind != null) {
            cardBandWaterDp(widthDp)
        } else {
            cardWaveHeightDp(widthDp, waveSize ?: CardWaveSize.Stats)
        }
        val band = waterDp * dp
        val artHeight = if (bandKind != null) cardBandHeightDp(widthDp) * dp else 0f
        val artLeft = if (bandKind != null) cardBandLeftDp(widthDp, bandKind) * dp else 0f
        val artScale = artHeight / CARD_BAND_VIEWPORT_HEIGHT
        val top = h - band
        val roll = w * CARD_WAVE_ROLL_FRACTION
        val step = 2f * dp
        // Each layer's surface as an open line (the front one also carries the foam stroke).
        val surfaces = CardWaveLayers.map { layer ->
            Path().apply {
                var x = -roll
                moveTo(x, top + cardWaveY(layer, x / dp, widthDp) * band)
                while (x < w + roll) {
                    x = (x + step).coerceAtMost(w + roll)
                    lineTo(x, top + cardWaveY(layer, x / dp, widthDp) * band)
                }
            }
        }
        val paths = surfaces.map { surface ->
            Path().apply {
                addPath(surface)
                lineTo(w + roll, h)
                lineTo(-roll, h)
                close()
            }
        }
        val foam = Stroke(width = CARD_WAVE_FOAM_STROKE_DP * dp, cap = StrokeCap.Round)
        val outline = shape.createOutline(size, layoutDirection, this)
        val clip = Path().apply { addOutline(outline) }
        onDrawBehind {
            val remaining = 1f - rollIn.value
            clipPath(clip) {
                // Opaque fitted tones, back to front: overlaps never add up past the front target.
                paths.forEachIndexed { i, path ->
                    val depth = CardWaveRollDepth[i]
                    // A spring overshoot settles sideways but never lifts a layer above the band.
                    val dx = (remaining * roll * depth).coerceIn(-roll, roll)
                    val dy = (remaining * band * depth).coerceAtLeast(0f)
                    translate(dx, dy) {
                        drawPath(path, colors[i])
                        if (i == paths.lastIndex) {
                            drawPath(surfaces[i], colors[BandRole.Foam.ordinal], style = foam)
                        }
                    }
                }
                // The sport band's scene rides in with the front layer, from below the card.
                if (artPaths != null && artLayers != null) {
                    val dx = (remaining * roll).coerceIn(-roll, roll)
                    val dy = (remaining * artHeight).coerceAtLeast(0f)
                    withTransform({
                        translate(artLeft + dx, h - artHeight + dy)
                        scale(artScale, artScale, pivot = Offset.Zero)
                    }) {
                        artPaths.forEachIndexed { i, path ->
                            drawPath(path, colors[artLayers[i].role.ordinal])
                        }
                    }
                }
            }
        }
    }
}

/**
 * Progress (0 → 1) of the one-shot roll-in. Plays on the card's first composition only: the flag
 * is saved, so scrolling a lazy list back to the card does not replay it. Starts at 1 when the
 * system animator scale is 0.
 */
@Composable
private fun rememberCardWaveRollIn(): Animatable<Float, AnimationVector1D> {
    val motionOn = rememberAnimatorDurationScale() > 0f
    var played by rememberSaveable { mutableStateOf(false) }
    val progress = remember { Animatable(if (played || !motionOn) 1f else 0f) }
    val spec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    LaunchedEffect(Unit) {
        played = true
        if (progress.value < 1f) progress.animateTo(1f, spec)
    }
    return progress
}
