// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform

/**
 * A cloud of the day in pixels of the image: [width] wide around [x], its flat foot at the row
 * [foot].
 */
data class SkyCloud(val x: Float, val foot: Float, val width: Float) {
    /** All that is painted of it. */
    val box: SceneBox
        get() = SceneBox(x - width / 2, foot - width * CLOUD_HEIGHT, x + width / 2, foot)
}

private val cloudPaths: List<Path> by lazy { CLOUD_SHAPES.map(::sceneOutline) }

/**
 * The [clouds] where no scene draws its own: above the map, and in the generic backdrop. They have
 * the two silhouettes of the clouds of the scenes in turn and are a little weaker.
 */
internal fun DrawScope.drawClouds(clouds: List<SkyCloud>) = clouds.forEachIndexed { i, cloud ->
    withTransform({
        translate(cloud.x, cloud.foot)
        val scale = cloud.width / CLOUD_SHAPE_WIDTH
        scale(scale, scale, pivot = Offset.Zero)
    }) { drawPath(cloudPaths[i % cloudPaths.size], CLOUD_COLOR) }
}

private val CLOUD_COLOR = Color.White.copy(alpha = 0.6f)

/** The width of the [CLOUD_SHAPES], and how high they are at most as a share of it. */
private const val CLOUD_SHAPE_WIDTH = 60f
private const val CLOUD_HEIGHT = 0.37f
