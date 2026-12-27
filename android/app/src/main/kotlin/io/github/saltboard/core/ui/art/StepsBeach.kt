// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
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

/** The shapes of the beach and of its footprints, parsed once per process. */
private val beachPaths: List<Path> by lazy { StepsBeachLayers.map { it.path() } }
private val footprintPaths: List<Path> by lazy { StepsBeachFootprints.map { it.path() } }

private fun ArtLayer.path(): Path = PathParser().parsePathString(d).toPath()

/**
 * The beach of the steps card (docs/ux-art.md section 2): the sea with the sun behind, a palm and
 * two boards on the sand, and the first [footprints] of the bare footprints that lead to the palm.
 * Those still to come are not drawn, not even faintly.
 *
 * The trail starts at the bottom start corner, beside the text, so the scene is mirrored in a
 * right-to-left language, where the text and the goal bar start at the right too.
 *
 * Give it the shape of [STEPS_BEACH_WIDTH] x [STEPS_BEACH_HEIGHT] dp: all of it is generated
 * (design/surf-scene/surf_scene.py). It is hidden from TalkBack, as the number and the goal stand
 * beside it in words, and is never animated.
 */
@Composable
internal fun StepsBeach(footprints: Int, modifier: Modifier = Modifier) {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val brushes = remember(dark) { StepsBeachLayers.brushes(dark) }
    val prints = remember(dark) { StepsBeachFootprints.brushes(dark) }
    Spacer(
        modifier
            .clearAndSetSemantics {}
            .drawWithCache {
                val scale = size.width / STEPS_BEACH_WIDTH
                val rtl = layoutDirection == LayoutDirection.Rtl
                onDrawBehind {
                    withTransform({
                        if (rtl) translate(left = size.width)
                        scale(if (rtl) -scale else scale, scale, pivot = Offset.Zero)
                    }) {
                        beachPaths.forEachIndexed { i, path -> drawPath(path, brushes[i]) }
                        for (i in 0 until footprints.coerceAtMost(footprintPaths.size)) {
                            drawPath(footprintPaths[i], prints[i])
                        }
                    }
                }
            },
    )
}

private fun List<ArtLayer>.brushes(dark: Boolean): List<Brush> =
    map { (if (dark) it.dark else it.light).brush() }
