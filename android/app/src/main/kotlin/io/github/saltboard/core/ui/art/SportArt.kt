// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.PathParser
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin

/*
 * Sport art (design.md "Surf art"): flat vector scenes in the "Barrel Shaka" palette of the app
 * icon (deep blue -> aqua water, white foam, amber -> coral sunset), one per [SportMotif], in a
 * light and a dark variant. The geometry is generated (SportArtData.kt); this file only draws it.
 * Purely decorative: no semantics, no text on it.
 */

@Immutable
internal sealed interface ArtPaint {
    data class Solid(val argb: Long) : ArtPaint
    data class Linear(
        val x0: Float,
        val y0: Float,
        val x1: Float,
        val y1: Float,
        val stops: List<Pair<Float, Long>>,
    ) : ArtPaint
}

/** One filled shape: SVG path data in the scene's viewport and its paint in light and dark. */
@Immutable
internal class ArtLayer(val d: String, val light: ArtPaint, val dark: ArtPaint)

/** How the viewport sits in a wider box: centered, or pinned to the end. */
internal enum class ArtAnchor { Center, End }

/** A scene: layers drawn back to front in a [width] x [height] viewport. Shapes reach far past the sides for wide screens. */
@Immutable
internal class ArtScene(
    val width: Float,
    val height: Float,
    val anchor: ArtAnchor,
    val layers: List<ArtLayer>,
)

private class PreparedScene(val scene: ArtScene, val paths: List<Path>)

private val preparedCache = HashMap<Pair<SportMotif, SceneSetting>, PreparedScene>()

/** Parses a scene once per process (main thread only, like composition). */
private fun prepared(motif: SportMotif, setting: SceneSetting): PreparedScene =
    preparedCache.getOrPut(motif to setting) {
        val scene = sportArtScene(motif, setting)
        PreparedScene(scene, scene.layers.map { PathParser().parsePathString(it.d).toPath() })
    }

/**
 * The scene of [motif] in [setting] (docs/ux-art.md §7): a family sport's scene (its
 * environment in the setting and its foreground, SportArtFamilyData.kt), a land sport's own local scene, a
 * water sport's tropical scene with the setting's water palette on its sky, sun, sea and beach,
 * or the tropical scene unchanged.
 */
internal fun sportArtScene(motif: SportMotif, setting: SceneSetting): ArtScene {
    familyScene(motif, setting)?.let { return it }
    localLandScene(motif, setting)?.let { return it }
    val base = sportArtScene(motif)
    val water = setting.water
    if (water == null || !sceneChanges(motif, setting)) return base
    val paints = waterPaints(motif, water)
    if (paints.isEmpty()) return base
    val layers = base.layers.mapIndexed { i, layer ->
        paints[i]?.let { (light, dark) -> ArtLayer(layer.d, light, dark) } ?: layer
    }
    return ArtScene(base.width, base.height, base.anchor, layers)
}

/** The Compose brush of this paint (gradient coordinates in the scene's own units). */
internal fun ArtPaint.brush(): Brush = when (this) {
    is ArtPaint.Solid -> SolidColor(Color(argb))

    is ArtPaint.Linear -> Brush.linearGradient(
        *stops.map { (offset, argb) -> offset to Color(argb) }.toTypedArray(),
        start = Offset(x0, y0),
        end = Offset(x1, y1),
    )
}

/**
 * The scene of [motif], scaled so the viewport rows [cropTop]..[cropBottom] fill the height, centered horizontally
 * (wider boxes show more of the full-bleed sky and water). Follows the app theme (light/dark), not dynamic color:
 * the art has fixed identity colors like the activity colors.
 *
 * @param nudgeX moves the visible window right by this many viewport units (the scene moves left), so the
 *   subject can sit off centre in a narrow crop; 0 keeps it centred.
 * @param dark the dark paints instead of the light ones; null follows the app theme.
 * @param setting where the activity happened ([SceneClassifier]); tropical by default.
 */
@Composable
fun SportArt(
    motif: SportMotif,
    modifier: Modifier = Modifier,
    cropTop: Float = 0f,
    cropBottom: Float? = null,
    nudgeX: Float = 0f,
    dark: Boolean? = null,
    setting: SceneSetting = SceneSetting.Tropical,
) {
    val isDark = dark ?: (MaterialTheme.colorScheme.surface.luminance() < 0.5f)
    val prepared = remember(motif, setting) { prepared(motif, setting) }
    val brushes = remember(prepared, isDark) { sceneBrushes(prepared, isDark) }
    Canvas(modifier) {
        drawScene(prepared, brushes, cropTop, cropBottom ?: prepared.scene.height, nudgeX)
    }
}

/**
 * The scene of [motif] as a full backdrop (the share image, docs/ux-activity-extras.md 3.2): the whole
 * scene fills the rows [bandTop]..[bandBottom] (px) at the full width, centred; above it the scene's top
 * row (sky) and below it its bottom row (sea, sand, road or hills) are stretched to the edges, so the
 * backdrop has no seams for any scene. The band is cut at a whole pixel row above its bottom: the
 * layers end together a little below the viewport, and there the anti-aliased edge of each would
 * let the layers behind it show through as a hairline. [wash], when set, is laid over everything
 * (a theme tint). [setting] picks the local scene (docs/ux-art.md §7). [centerX], when set, is the scene x
 * (viewport units) drawn at the image's horizontal centre (the subject group's centre,
 * [sportSubject]); null centres the viewport. Decorative: draws nothing for screen readers.
 */
@Composable
fun SportArtBackdrop(
    motif: SportMotif,
    dark: Boolean,
    bandTop: Float,
    bandBottom: Float,
    modifier: Modifier = Modifier,
    wash: Color? = null,
    setting: SceneSetting = SceneSetting.Tropical,
    centerX: Float? = null,
) {
    val prepared = remember(motif, setting) { prepared(motif, setting) }
    val brushes = remember(prepared, dark) { sceneBrushes(prepared, dark) }
    Canvas(modifier) {
        val scene = prepared.scene
        val s = (bandBottom - bandTop) / scene.height
        val dx = if (centerX != null) {
            size.width / 2f - centerX * s
        } else {
            (size.width - scene.width * s) / 2f
        }
        // The thin edge rows, stretched: from 0 to the band top, and from the band bottom to the end.
        val edge = SCENE_EDGE_ROW
        val seam = if (bandBottom < size.height) floor(bandBottom) else size.height
        if (bandTop > 0f) {
            clipRect(bottom = bandTop + 1f) {
                withTransform({
                    translate(dx, 0f)
                    scale(s, (bandTop + 1f) / edge, pivot = Offset.Zero)
                }) { prepared.paths.forEachIndexed { i, path -> drawPath(path, brushes[i]) } }
            }
        }
        if (bandBottom < size.height) {
            clipRect(top = seam - 1f) {
                val sy = (size.height - seam + 1f) / edge
                withTransform({
                    translate(dx, seam - 1f)
                    scale(s, sy, pivot = Offset.Zero)
                    translate(0f, -(scene.height - edge))
                }) { prepared.paths.forEachIndexed { i, path -> drawPath(path, brushes[i]) } }
            }
        }
        clipRect(bottom = seam) {
            withTransform({
                translate(dx, bandTop)
                scale(s, s, pivot = Offset.Zero)
            }) { prepared.paths.forEachIndexed { i, path -> drawPath(path, brushes[i]) } }
        }
        if (wash != null) drawRect(wash)
    }
}

/** Height (viewport units) of the top and bottom rows [SportArtBackdrop] stretches past the band. */
private const val SCENE_EDGE_ROW = 0.5f

private fun sceneBrushes(p: PreparedScene, dark: Boolean): List<Brush> =
    p.scene.layers.map { (if (dark) it.dark else it.light).brush() }

private fun DrawScope.drawScene(
    p: PreparedScene,
    brushes: List<Brush>,
    top: Float,
    bottom: Float,
    nudgeX: Float = 0f,
) {
    val scene = p.scene
    val s = size.height / (bottom - top)
    val dx = when (scene.anchor) {
        ArtAnchor.Center -> (size.width - scene.width * s) / 2f
        ArtAnchor.End -> size.width - scene.width * s
    } - nudgeX * s
    withTransform({
        translate(dx, -top * s)
        scale(s, s, pivot = Offset.Zero)
    }) {
        p.paths.forEachIndexed { i, path -> drawPath(path, brushes[i]) }
    }
}

/**
 * The list-row accent inside an activity glyph: a small band at the bottom of the glyph container (water, a lane rope,
 * hills or a road) in the activity [color]. It stays below the icon (which spans 25-75% of the height), so the icon
 * keeps its contrast.
 */
fun DrawScope.drawGlyphAccent(accent: GlyphAccent, color: Color, foam: Color) {
    val w = size.width
    val h = size.height
    val top = h * 0.79f
    when (accent) {
        GlyphAccent.None -> Unit

        GlyphAccent.Water -> {
            val crest = Path()
            val fill = Path()
            val steps = 24
            for (i in 0..steps) {
                val x = w * i / steps
                val y = top - h * 0.035f * sin(2f * PI.toFloat() * x / (w * 0.5f) + 0.6f)
                if (i == 0) {
                    crest.moveTo(x, y)
                    fill.moveTo(x, y)
                } else {
                    crest.lineTo(x, y)
                    fill.lineTo(x, y)
                }
            }
            fill.lineTo(w, h)
            fill.lineTo(0f, h)
            fill.close()
            drawPath(fill, color.copy(alpha = 0.30f))
            drawPath(crest, foam, style = Stroke(width = h * 0.03f, cap = StrokeCap.Round))
        }

        GlyphAccent.Lane -> {
            drawRect(color.copy(alpha = 0.28f), topLeft = Offset(0f, top), size = Size(w, h - top))
            val r = h * 0.032f
            var x = r
            var i = 0
            while (x < w) {
                drawCircle(
                    if (i % 2 ==
                        0
                    ) {
                        color
                    } else {
                        foam
                    },
                    radius = r,
                    center = Offset(x, top + h * 0.005f),
                )
                x += r * 3f
                i++
            }
        }

        GlyphAccent.Hills -> {
            val back = Path().apply {
                moveTo(0f, h)
                lineTo(0f, top + h * 0.02f)
                quadraticTo(w * 0.28f, top - h * 0.09f, w * 0.62f, top + h * 0.02f)
                quadraticTo(w * 0.85f, top + h * 0.08f, w, top - h * 0.02f)
                lineTo(w, h)
                close()
            }
            val front = Path().apply {
                moveTo(0f, h)
                lineTo(0f, top + h * 0.10f)
                quadraticTo(w * 0.55f, top + h * 0.0f, w, top + h * 0.12f)
                lineTo(w, h)
                close()
            }
            drawPath(back, color.copy(alpha = 0.22f))
            drawPath(front, color.copy(alpha = 0.34f))
        }

        GlyphAccent.Road -> {
            drawRect(color.copy(alpha = 0.30f), topLeft = Offset(0f, top), size = Size(w, h - top))
            val y = top + (h - top) * 0.45f
            var x = w * 0.06f
            while (x < w) {
                drawLine(
                    foam,
                    Offset(x, y),
                    Offset(x + w * 0.09f, y),
                    strokeWidth = h * 0.028f,
                    cap = StrokeCap.Round,
                )
                x += w * 0.18f
            }
        }
    }
}
