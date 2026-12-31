// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import android.graphics.Matrix
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RadialGradientShader
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin

/*
 * Sport art (design.md "Surf art"): flat vector scenes in the "Barrel Shaka" palette of the app
 * icon (deep blue -> aqua water, white foam, amber -> coral sunset), one per [SportMotif]. The
 * geometry is generated (SportArtData.kt); this file only draws it. A scene is painted under one
 * [SceneLight].
 * Purely decorative: no semantics, no text on it.
 */

@Immutable
internal sealed interface ArtPaint {
    data class Solid(val argb: Long) : ArtPaint

    /**
     * What a person rides, holds or wears by day: a bright colour, close to those of the sky, the
     * snow and the sand, with a thin line in the ink of the figure around it ([CONTOUR]).
     */
    data class Outlined(val argb: Long) : ArtPaint

    data class Linear(
        val x0: Float,
        val y0: Float,
        val x1: Float,
        val y1: Float,
        val stops: List<Pair<Float, Long>>,
    ) : ArtPaint

    /**
     * Light around ([x], [y]) that fades out to an oval of the half axes [rx] and [ry], turned by
     * [turn] degrees.
     */
    data class Radial(
        val x: Float,
        val y: Float,
        val rx: Float,
        val ry: Float,
        val turn: Float,
        val stops: List<Pair<Float, Long>>,
    ) : ArtPaint
}

/**
 * What shines on a scene. Each has its own paints, and some shapes are there under one of them
 * only. Which one an image takes is up to its caller ([skyLight]).
 */
enum class SceneLight {
    /** The sun high in a blue sky with a few clouds. */
    HighSun,

    /** The sun on the horizon in the colours of a sunrise or a sunset. */
    LowSun,

    /** The moon with the stars, and the lamps of the people. */
    Moon,
}

/**
 * The paints of a shape under the low sun, the high sun and the moon, null where it is not there.
 */
@Immutable
internal class ArtPaints(val light: ArtPaint?, val day: ArtPaint?, val dark: ArtPaint?)

/**
 * One filled shape: its outline ([sceneOutline]) in the scene's viewport and its paint under the
 * low sun ([light]), the moon ([dark]) and the high sun ([day]), null where the shape is not there.
 */
@Immutable
internal class ArtLayer(
    val d: String,
    val light: ArtPaint?,
    val dark: ArtPaint?,
    val day: ArtPaint? = light,
) {
    fun paint(under: SceneLight): ArtPaint? = when (under) {
        SceneLight.HighSun -> day
        SceneLight.LowSun -> light
        SceneLight.Moon -> dark
    }

    /** This shape in other [paints]. */
    fun painted(paints: ArtPaints) = ArtLayer(d, paints.light, paints.dark, paints.day)
}

/**
 * A scene: [layers] drawn back to front in a [width] x [height] viewport, and the [parts] among
 * them that the share image may move or leave out. Shapes reach far past the sides.
 */
@Immutable
internal class ArtScene(
    val width: Float,
    val height: Float,
    val layers: List<ArtLayer>,
    val parts: List<ScenePart>,
) {
    /** The layers and the parts that are there under [light]. */
    fun under(light: SceneLight): ArtScene {
        val there = layers.indices.filter { layers[it].paint(light) != null }
        val places = there.withIndex().associate { (place, layer) -> layer to place }
        val shown = parts.mapNotNull { part ->
            part.layers.mapNotNull(places::get).takeIf {
                it.isNotEmpty()
            }?.let { part.copy(layers = it) }
        }
        return ArtScene(width, height, there.map(layers::get), shown)
    }
}

private class PreparedScene(val scene: ArtScene, light: SceneLight) {
    val paths: List<Path> = scene.layers.map { sceneOutline(it.d) }
    val brushes: List<Brush> = scene.layers.map { checkNotNull(it.paint(light)).brush() }

    /** Whether each layer has a [CONTOUR]. */
    val outlined: List<Boolean> = scene.layers.map { it.paint(light) is ArtPaint.Outlined }

    /**
     * The sky of the day, the first layer of a scene outdoors; null in a hall and under another
     * light. Above the scene its colours go on to the top of the image.
     */
    val openSky: ArtPaint.Linear? = scene.layers.first().paint(light)
        .takeIf { scene.parts.any { it.kind == ScenePartKind.HighSun } } as? ArtPaint.Linear

    /** The index of the part that each layer belongs to, null for the core and the background. */
    val partOfLayer: List<Int?> = scene.layers.indices.map { layer ->
        scene.parts.indexOfFirst { layer in it.layers }.takeIf { it >= 0 }
    }
}

private val preparedCache =
    HashMap<Triple<SportMotif, SceneSetting, SceneLight>, PreparedScene>()

/** Parses a scene once per process (main thread only, like composition). */
private fun prepared(motif: SportMotif, setting: SceneSetting, light: SceneLight): PreparedScene =
    preparedCache.getOrPut(Triple(motif, setting, light)) {
        PreparedScene(sportArtScene(motif, setting).under(light), light)
    }

/**
 * The scene of [motif] in [setting] (docs/ux-art.md §7): a family sport's scene (its environment in
 * the setting and its foreground, SportArtFamilyData.kt), a land sport's own local scene, a water
 * sport's scene with the paints and the far shore of the setting's water, or the tropical scene
 * unchanged. A place that the person chose has to be one of the sport's own ([scenePlaces]). It
 * holds what is there under every light ([ArtScene.under]).
 */
internal fun sportArtScene(motif: SportMotif, setting: SceneSetting): ArtScene {
    require(setting.place == null || setting in scenePlaces(motif)) { "$motif has no $setting" }
    familyScene(motif, setting)?.let { return it }
    localLandScene(motif, setting)?.let { return it }
    if (!sceneChanges(motif, setting)) return sportArtScene(motif)
    val inland = if (setting.isLake) inlandWaterScene(motif) else null
    val base = inland ?: sportArtScene(motif)
    val paints = waterPaints(motif, setting)
    val layers = base.layers.mapIndexed { i, layer ->
        paints[i]?.let(layer::painted) ?: layer
    }
    val scene = ArtScene(base.width, base.height, layers, base.parts)
    val shore = waterShore(setting)
    return if (shore.isEmpty()) scene else scene.withShore(shore, setting)
}

/**
 * This water scene with the [shore] of [setting] in the distance, which leaves the lights of its
 * sky whole.
 */
private fun ArtScene.withShore(shore: List<ArtLayer>, setting: SceneSetting): ArtScene {
    val parts = parts.map { part ->
        part.copy(
            layers = part.layers.map { if (it < WATER_SHORE_AT) it else it + shore.size },
            spans = part.spans?.flatMap { own ->
                waterShoreFree(setting, part.kind).mapNotNull(own::common)
            },
        )
    }
    val layers = layers.take(WATER_SHORE_AT) + shore + layers.drop(WATER_SHORE_AT)
    return ArtScene(width, height, layers, parts)
}

/** The Compose brush of this paint (gradient coordinates in the scene's own units). */
internal fun ArtPaint.brush(): Brush = when (this) {
    is ArtPaint.Solid -> SolidColor(Color(argb))

    is ArtPaint.Outlined -> SolidColor(Color(argb))

    is ArtPaint.Linear -> Brush.linearGradient(
        *stops.map { (offset, argb) -> offset to Color(argb) }.toTypedArray(),
        start = Offset(x0, y0),
        end = Offset(x1, y1),
    )

    is ArtPaint.Radial -> OvalBrush(this)
}

/** A radial gradient in the form of its oval: Compose has round ones only. */
private class OvalBrush(private val paint: ArtPaint.Radial) : ShaderBrush() {
    override fun createShader(size: Size): Shader = RadialGradientShader(
        center = Offset(paint.x, paint.y),
        radius = paint.rx,
        colors = paint.stops.map { Color(it.second) },
        colorStops = paint.stops.map { it.first },
    ).apply {
        setLocalMatrix(
            Matrix().apply {
                setScale(1f, paint.ry / paint.rx, paint.x, paint.y)
                postRotate(paint.turn, paint.x, paint.y)
            },
        )
    }
}

/**
 * The parts of a scene that the share image may move or leave out (main thread only, like
 * composition).
 */
internal fun sportSceneParts(
    motif: SportMotif,
    setting: SceneSetting,
    light: SceneLight,
): List<ScenePart> = prepared(motif, setting, light).scene.parts

/**
 * A piece of the image, [box] in pixels with [shape], behind which the scene is one plain colour.
 */
data class SceneCover(val box: SceneBox, val shape: Shape)

/**
 * The scene of [motif] as a full backdrop (the share image, docs/ux-activity-extras.md 3.2). The
 * whole viewport fills the rows of [placement] at its scale, and each of the scene's parts stands
 * where the placement puts it or is left out. Above the scene its top row (sky) and below it its
 * bottom row (sea, sand, road or hills) are stretched to the edges, so the backdrop has no seams
 * for any scene. The scene is cut at a whole pixel row above its bottom: the layers end together a
 * little below the viewport, and there the anti-aliased edge of each would let the layers behind it
 * show through as a hairline.
 *
 * Behind [covers] (the text panel and the pill) lies only the stretched sky ([skyBehind]) or
 * ground, so that no foam, line or peak shines through under the text. By day the sky runs from the
 * top of the image to the horizon, with [clouds] above the scene. [setting] picks the local scene
 * (docs/ux-art.md §7). [placement] and [covers] are read while drawing, when the panel and the pill
 * have their places. Decorative: draws nothing for screen readers.
 */
@Composable
fun SportArtBackdrop(
    motif: SportMotif,
    light: SceneLight,
    placement: () -> ScenePlacement?,
    covers: () -> List<SceneCover>,
    skyBehind: Boolean,
    modifier: Modifier = Modifier,
    clouds: List<SkyCloud> = emptyList(),
    setting: SceneSetting = SceneSetting.Tropical,
) {
    val prepared = remember(motif, setting, light) { prepared(motif, setting, light) }
    Canvas(modifier) {
        val place = placement() ?: return@Canvas
        val seam = if (place.bottom < size.height) floor(place.bottom) else size.height
        val openSky = prepared.openSky.takeIf { place.top > 0f }
        if (openSky != null) {
            drawOpenSky(openSky, place)
            drawClouds(clouds)
        } else if (place.top > 0f) {
            drawEdgeRow(prepared, place, sky = true, 0f..place.top + 1f)
        }
        if (place.bottom < size.height) {
            drawEdgeRow(prepared, place, sky = false, seam - 1f..size.height)
        }
        clipRect(bottom = seam) { drawScene(prepared, place, from = if (openSky == null) 0 else 1) }
        covers().forEach { (box, shape) ->
            val outline = shape.createOutline(Size(box.width, box.height), layoutDirection, this)
            val path = Path().apply {
                addOutline(outline)
                translate(Offset(box.left, box.top))
            }
            clipPath(path) {
                drawEdgeRow(prepared, place, skyBehind, box.top..box.bottom)
            }
        }
    }
}

/**
 * The line around an [ArtPaint.Outlined] shape (viewport units); the shape covers its inner half.
 */
private val CONTOUR = Stroke(width = 1.5f, join = StrokeJoin.Round)

/** The [sky] of the scene at [place], stretched up to the top of the image. */
private fun DrawScope.drawOpenSky(sky: ArtPaint.Linear, place: ScenePlacement) {
    val stretched = ArtPaint.Linear(0f, 0f, 0f, place.top + sky.y1 * place.scale, sky.stops)
    drawRect(stretched.brush())
}

/** The layers of the scene at [place] but those before [from], its parts moved to their places. */
private fun DrawScope.drawScene(prepared: PreparedScene, place: ScenePlacement, from: Int) =
    withTransform({
        translate(size.width / 2f - place.centerX * place.scale, place.top)
        scale(place.scale, place.scale, pivot = Offset.Zero)
    }) {
        val brushes = prepared.brushes
        val ink = Color(sceneFigureInk(dark = false))
        prepared.paths.forEachIndexed { i, path ->
            if (i < from) return@forEachIndexed
            val index = prepared.partOfLayer[i]
            if (index == null) {
                if (prepared.outlined[i]) drawPath(path, ink, style = CONTOUR)
                drawPath(path, brushes[i])
            } else {
                val at = place.parts[index] ?: return@forEachIndexed
                val box = prepared.scene.parts[index].box
                withTransform({
                    translate(at.dx, 0f)
                    scale(at.scale, at.scale, pivot = Offset(box.centerX, box.bottom))
                }) { drawPath(path, brushes[i]) }
            }
        }
    }

/**
 * The scene's top row ([sky]) or its bottom row, without its parts, stretched over the [rows] (px).
 */
private fun DrawScope.drawEdgeRow(
    prepared: PreparedScene,
    place: ScenePlacement,
    sky: Boolean,
    rows: ClosedFloatingPointRange<Float>,
) = clipRect(top = rows.start, bottom = rows.endInclusive) {
    withTransform({
        translate(size.width / 2f - place.centerX * place.scale, rows.start)
        val height = rows.endInclusive - rows.start
        scale(place.scale, height / SCENE_EDGE_ROW, pivot = Offset.Zero)
        if (!sky) translate(0f, -(prepared.scene.height - SCENE_EDGE_ROW))
    }) {
        prepared.paths.forEachIndexed { i, path ->
            if (prepared.partOfLayer[i] == null) drawPath(path, prepared.brushes[i])
        }
    }
}

/**
 * Height (viewport units) of the top and bottom rows [SportArtBackdrop] stretches past the scene.
 */
private const val SCENE_EDGE_ROW = 0.5f

/**
 * The list-row accent inside an activity glyph: a small band at the bottom of the glyph container
 * (water, a lane rope, hills or a road) in the activity [color]. It stays below the icon (which
 * spans 25-75% of the height), so the icon keeps its contrast.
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
