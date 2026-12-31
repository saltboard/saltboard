// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.motion.rememberAnimatorDurationScale
import io.github.saltboard.core.ui.theme.SaltboardTheme
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * Surf art (docs/ux-art.md): background scenes - island with a palm and two boards, the sun on the
 * horizon, layered waves. Sky, sun and waves are parametric (they stretch with the box); the island
 * motif is generated (SurfSceneData.kt). Paths are built once per size in drawWithCache; no
 * bitmaps. Always decorative: cleared from semantics, never under a control. Placements read
 * [LocalSurfArt] ("Surf art" in Settings).
 */

/**
 * One tonal motif shape: path data in motif units and its alpha of `primary` (≤ [TONAL_ALPHA_CAP]).
 */
@Immutable
internal class TonalLayer(val d: String, val alpha: Float)

/**
 * The fixed full-mode palette (ARGB): three sky stops (top, 60 %, horizon), the sun's top and
 * bottom, five sea bands from the horizon down, the foam dashes, and whether the sky has stars
 * (dark/dusk only).
 */
@Immutable
internal class SurfPalette(
    val sky: List<Long>,
    val sun: List<Long>,
    val sea: List<Long>,
    val foam: Long,
    val stars: Boolean,
)

/**
 * The "Surf art" setting (ux-art.md §4), provided once by the activity from the stored preference;
 * true by default. Every round-2 placement checks it, so `core.ui` never reads preferences itself.
 */
val LocalSurfArt = compositionLocalOf { true }

/**
 * The Login entrance (ux-art.md §5.4): the sun rises 16 dp (slow spatial spring), the five wave
 * layers settle from +8 dp with a 40 ms stagger, and the sheet slides up 24 dp and fades in. Values
 * run 0 → 1 (springs may overshoot slightly). Create with [rememberSurfEntrance].
 */
@Stable
class SurfEntrance internal constructor(start: Float) {
    internal val sun = Animatable(start)
    internal val waves = List(WAVE_LAYERS) { Animatable(start) }
    private val sheetMove = Animatable(start)
    private val sheetFade = Animatable(start)

    /** Sheet progress for its slide (0 = 24 dp below its place, 1 = in place). */
    val sheetOffsetProgress: Float get() = sheetMove.value

    /** Sheet alpha (0..1). */
    val sheetAlpha: Float get() = sheetFade.value.coerceIn(0f, 1f)

    /**
     * Runs the entrance once; with [animate] false (reduced motion) everything snaps into place.
     */
    internal suspend fun play(motion: MotionScheme, animate: Boolean) = coroutineScope {
        if (!animate) {
            sun.snapTo(1f)
            waves.forEach { it.snapTo(1f) }
            sheetMove.snapTo(1f)
            sheetFade.snapTo(1f)
            return@coroutineScope
        }
        launch { sun.animateTo(1f, motion.slowSpatialSpec()) }
        waves.forEachIndexed { i, wave ->
            launch {
                delay(WAVE_STAGGER_MS * i)
                wave.animateTo(1f, motion.defaultSpatialSpec())
            }
        }
        launch { sheetMove.animateTo(1f, motion.defaultSpatialSpec()) }
        launch { sheetFade.animateTo(1f, motion.defaultEffectsSpec()) }
    }

    internal companion object {
        const val WAVE_LAYERS = 5
        const val WAVE_STAGGER_MS = 40L

        /** How far the sun rises, the waves settle and the sheet slides, in dp. */
        const val SUN_RISE_DP = 16f
        const val WAVE_SETTLE_DP = 8f
        const val SHEET_SLIDE_DP = 24f
    }
}

/**
 * The entrance, played once per screen (not again after a rotation). With "Remove animations"
 * (animator duration scale 0) it snaps.
 */
@Composable
fun rememberSurfEntrance(): SurfEntrance {
    var played by rememberSaveable { mutableStateOf(false) }
    val entrance = remember { SurfEntrance(if (played) 1f else 0f) }
    val motion = MaterialTheme.motionScheme
    val animate = rememberAnimatorDurationScale() > 0f
    LaunchedEffect(entrance) {
        if (!played) {
            entrance.play(motion, animate)
            played = true
        }
    }
    return entrance
}

/** Sheet offset of [entrance] in dp (24 dp at the start, 0 in place). */
fun SurfEntrance.sheetOffsetDp(): Float = SurfEntrance.SHEET_SLIDE_DP * (1f - sheetOffsetProgress)

private val motifCache = HashMap<SurfArtMode, List<Path>>()

/** Parses the motif once per process (main thread only, like composition). */
private fun motifPaths(mode: SurfArtMode): List<Path> = motifCache.getOrPut(mode) {
    val data = if (mode ==
        SurfArtMode.Full
    ) {
        SurfMotifFull.map { it.d }
    } else {
        SurfMotifTonal.map { it.d }
    }
    data.map { PathParser().parsePathString(it).toPath() }
}

/**
 * A surf scene filling [modifier]'s size (give it one, e.g. `fillMaxWidth().height(64.dp)`).
 *
 * @param variant the placement; its [SurfSceneVariant.mode] decides full palette or tonal.
 * @param horizon horizon as a fraction of the height; the variant's own by default (Login animates
 *   it).
 * @param palmHeight palm height; by default the variant's, shrunk to fit ([fitPalm]). 0 dp hides
 *   the motif.
 * @param entrance the Login entrance offsets; null draws everything in place.
 */
@Composable
fun SurfScene(
    variant: SurfSceneVariant,
    modifier: Modifier = Modifier,
    horizon: Float = variant.spec.horizon,
    palmHeight: Dp? = null,
    entrance: SurfEntrance? = null,
) {
    val spec = variant.spec
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() < 0.5f
    val surface = colors.surface.toArgb()
    val primary = colors.primary.toArgb()
    val alphaScale = remember(primary, surface, dark) { tonalAlphaScale(primary, surface, dark) }
    val paths = remember(spec.mode) { motifPaths(spec.mode) }
    val brushes: List<Brush> = remember(spec.mode, dark, surface, primary, alphaScale) {
        if (spec.mode == SurfArtMode.Full) {
            SurfMotifFull.map { checkNotNull(if (dark) it.dark else it.light).brush() }
        } else {
            SurfMotifTonal.map {
                SolidColor(Color(blendArgb(surface, primary, it.alpha * alphaScale)))
            }
        }
    }
    val palette = if (dark) SurfPaletteDark else SurfPaletteLight
    val corners = SaltboardTheme.corners
    Spacer(
        modifier
            .clearAndSetSemantics {}
            .drawWithCache {
                val dp = density
                val w = size.width
                val h = size.height
                if (w <= 0f || h <= 0f) return@drawWithCache onDrawBehind {}
                val hz = h * horizon
                val palmDp = palmHeight?.value ?: fitPalm(spec.palmDp, hz / dp)
                val motifScale = palmDp * dp / 100f
                val islandX = w * spec.islandX
                val sunX = w * spec.sunX

                fun bandPaths(band: WaveBand): Pair<Path, Path> {
                    val pts = waveLine(band, w / dp)
                    val line = Path()
                    val fill = Path()
                    for (i in 0 until pts.size / 2) {
                        val x = pts[2 * i] * dp
                        val y = pts[2 * i + 1] * dp
                        if (i == 0) {
                            line.moveTo(x, y)
                            fill.moveTo(x, y)
                        } else {
                            line.lineTo(x, y)
                            fill.lineTo(x, y)
                        }
                    }
                    fill.lineTo(w + 10f * dp, h)
                    fill.lineTo(-10f * dp, h)
                    fill.close()
                    return fill to line
                }

                if (spec.mode == SurfArtMode.Full) {
                    val bands = fullWaveBands(hz / dp, h / dp).map(::bandPaths)
                    val sky = Brush.verticalGradient(
                        0f to Color(palette.sky[0]),
                        0.6f to Color(palette.sky[1]),
                        1f to Color(palette.sky[2]),
                        startY = 0f,
                        endY = hz,
                    )
                    val sunR = fullSunRadius(w / dp, hz / dp) * dp
                    val sun = Brush.verticalGradient(
                        listOf(Color(palette.sun[0]), Color(palette.sun[1])),
                        startY = hz - sunR,
                        endY = hz + sunR,
                    )
                    val foam = Color(palette.foam).copy(alpha = 0.5f)
                    val foamStroke = Stroke(
                        width = 1.4f * dp,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f * dp, 26f * dp)),
                    )
                    val glint = Color(palette.sun[0]).copy(alpha = 0.55f)
                    onDrawBehind {
                        drawRect(sky)
                        if (palette.stars) {
                            SURF_STARS.forEach { (sx, sy) ->
                                drawCircle(
                                    Color.White.copy(alpha = 0.7f),
                                    1.2f * dp,
                                    Offset(
                                        w * sx,
                                        hz * sy,
                                    ),
                                )
                            }
                        }
                        val rise =
                            SurfEntrance.SUN_RISE_DP * dp * (1f - (entrance?.sun?.value ?: 1f))
                        translate(top = rise) { drawCircle(sun, sunR, Offset(sunX, hz)) }
                        bands.forEachIndexed { i, (fill, line) ->
                            val settle =
                                SurfEntrance.WAVE_SETTLE_DP * dp *
                                    (1f - (entrance?.waves?.get(i)?.value ?: 1f))
                            translate(top = settle) {
                                drawPath(fill, Color(palette.sea[i]))
                                if (i > 0) drawPath(line, foam, style = foamStroke)
                                if (i == 0) {
                                    for (k in 0 until 4) {
                                        corners.fillRoundRect(
                                            this,
                                            glint,
                                            topLeft = Offset(
                                                sunX + (-30f + k * 6f) * dp,
                                                hz + (8f + k * 9f) * dp,
                                            ),
                                            size = Size((60f - k * 12f) * dp, 2.4f * dp),
                                            radius = 1.2f * dp,
                                        )
                                    }
                                }
                            }
                        }
                        if (motifScale > 0f) {
                            withTransform({
                                translate(islandX, hz)
                                scale(motifScale, motifScale, pivot = Offset.Zero)
                            }) { paths.forEachIndexed { i, p -> drawPath(p, brushes[i]) } }
                        }
                    }
                } else {
                    val bands = tonalWaveBands(hz / dp).map { bandPaths(it).first }
                    val sunColor = Color(
                        blendArgb(
                            surface,
                            primary,
                            SURF_TONAL_SUN_ALPHA * alphaScale,
                        ),
                    )
                    val seaColors = SurfTonalSeaAlphas.map {
                        Color(
                            blendArgb(
                                surface,
                                primary,
                                it * alphaScale,
                            ),
                        )
                    }
                    val sunR = tonalSunRadius(w / dp, h / dp) * dp
                    onDrawBehind {
                        // Opaque blends instead of alpha: overlapping shapes never add up past the
                        // cap.
                        drawCircle(sunColor, sunR, Offset(sunX, hz))
                        bands.forEachIndexed { i, fill -> drawPath(fill, seaColors[i]) }
                        if (motifScale > 0f) {
                            withTransform({
                                translate(islandX, hz)
                                scale(motifScale, motifScale, pivot = Offset.Zero)
                            }) { paths.forEachIndexed { i, p -> drawPath(p, brushes[i]) } }
                        }
                    }
                }
            },
    )
}

/**
 * The empty-state postcard (ux-art.md §2): the full scene in a 300 x 160 dp card with `extraLarge`
 * corners (narrower on small screens). Replaces the outline state icon when "Surf art" is on.
 */
@Composable
fun SurfPostcard(modifier: Modifier = Modifier) {
    SurfScene(
        SurfSceneVariant.Postcard,
        modifier
            .widthIn(max = 300.dp)
            .fillMaxWidth()
            .height(160.dp)
            .clip(MaterialTheme.shapes.extraLarge),
    )
}

/**
 * Widens the element by [bleed] on both sides (it is measured wider and placed [bleed] earlier) so
 * art can reach the screen edges from inside a list with horizontal content padding. Needs a
 * bounded max width.
 */
fun Modifier.bleedHorizontally(bleed: Dp): Modifier = layout { measurable, constraints ->
    val extra = bleed.roundToPx()
    val width = constraints.maxWidth + 2 * extra
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-extra, 0) }
}
