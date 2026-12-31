// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.LayoutDirection

/** The shapes of the beach, back to front: SVG path data in dp of its window. */
@Immutable
internal class BeachShapes(
    val sky: String,
    val sea: List<String>,
    val ground: List<String>,
    val standing: List<String>,
    val footprints: List<String>,
)

/** The colours of the [BeachShapes] in one scene and theme, in their order. */
@Immutable
internal class BeachPaints(
    val sky: ArtPaint,
    val sea: List<ArtPaint>,
    val ground: List<ArtPaint>,
    val standing: List<ArtPaint>,
    val footprint: ArtPaint,
)

/**
 * What a [BeachScene] adds to the [BeachShapes].
 *
 * @property lights the sun, or the stars and the moon, between the sky and the sea.
 * @property glint their reflection, between the sea and the ground.
 * @property shadow the shadows of what stands on the sand, as this light throws them.
 */
@Immutable
internal class BeachSceneArt(
    val lights: List<ArtLayer>,
    val glint: ArtLayer,
    val shadow: ArtLayer,
    val light: BeachPaints,
    val dark: BeachPaints,
)

/** The [StepsBeachShapes], parsed once per process. */
private object BeachPaths {
    val sky = StepsBeachShapes.sky.toPath()
    val sea = StepsBeachShapes.sea.map { it.toPath() }
    val ground = StepsBeachShapes.ground.map { it.toPath() }
    val standing = StepsBeachShapes.standing.map { it.toPath() }
    val footprints = StepsBeachShapes.footprints.map { it.toPath() }
}

private fun String.toPath(): Path = PathParser().parsePathString(this).toPath()

/**
 * A scene in one theme, ready to draw: the layers back to front and the colour of the footprints.
 */
private class BeachDrawing(val layers: List<Pair<Path, Brush>>, val footprint: Brush)

private fun beachDrawing(scene: BeachScene, dark: Boolean): BeachDrawing {
    val art = StepsBeachScenes.getValue(scene)
    val paints = if (dark) art.dark else art.light
    fun drawn(layer: ArtLayer) =
        layer.d.toPath() to checkNotNull(if (dark) layer.dark else layer.light).brush()
    val layers = buildList {
        add(BeachPaths.sky to paints.sky.brush())
        art.lights.mapTo(this, ::drawn)
        addAll(BeachPaths.sea.zip(paints.sea.map { it.brush() }))
        add(drawn(art.glint))
        addAll(BeachPaths.ground.zip(paints.ground.map { it.brush() }))
        add(drawn(art.shadow))
        addAll(BeachPaths.standing.zip(paints.standing.map { it.brush() }))
    }
    return BeachDrawing(layers, paints.footprint.brush())
}

/**
 * The beach of the steps card (docs/ux-art.md section 2.1): the sea under the sun or the moon of
 * [scene], a palm and two boards on the sand, and the first [footprints] of the bare footprints
 * that lead to the palm. Those still to come are not drawn, not even faintly.
 *
 * All scenes share one set of shapes; a scene has its own colours, in the dark theme with less
 * light, and its own lights in the sky.
 *
 * The trail starts at the bottom start corner, beside the text, so the scene is mirrored in a
 * right-to-left language, where the text and the goal bar start at the right too.
 *
 * Give it the shape of [STEPS_BEACH_WIDTH] x [STEPS_BEACH_HEIGHT] dp: all of it is generated
 * (design/surf-scene/steps_beach.py). It is hidden from TalkBack, as the number and the goal stand
 * beside it in words, and is never animated.
 */
@Composable
internal fun StepsBeach(footprints: Int, scene: BeachScene, modifier: Modifier = Modifier) {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val drawing = remember(scene, dark) { beachDrawing(scene, dark) }
    Spacer(
        modifier
            .clearAndSetSemantics {}
            .drawWithCache {
                val scale = size.width / STEPS_BEACH_WIDTH
                val walked = BeachPaths.footprints.take(footprints)
                val rtl = layoutDirection == LayoutDirection.Rtl
                onDrawBehind {
                    withTransform({
                        if (rtl) translate(left = size.width)
                        scale(if (rtl) -scale else scale, scale, pivot = Offset.Zero)
                    }) {
                        drawing.layers.forEach { (path, brush) -> drawPath(path, brush) }
                        walked.forEach { drawPath(it, drawing.footprint) }
                    }
                }
            },
    )
}
