// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.map

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.saltboard.R

/**
 * How far the full-screen map is turned. The map that is drawn writes it, [MapCompass] shows it.
 */
@Stable
class MapTurn {
    /** The direction at the top of the map in degrees clockwise from north, 0 to 360. */
    var bearing by mutableFloatStateOf(0f)

    /** Turns the map back to north; the map that is drawn sets how. */
    var toNorth: () -> Unit = { bearing = 0f }

    /** Whether the map is visibly turned: a degree or less nobody sees. */
    val turned: Boolean get() = bearing > 1f && bearing < 359f
}

/**
 * The compass at the top end of the full-screen map, opposite the close button ([MapButton]): its
 * needle points north, and a tap turns the map back there. Only while the map is turned. It stands
 * in for MapLibre's own compass, which knows neither the system bars nor right to left.
 */
@Composable
internal fun MapCompass(turn: MapTurn, modifier: Modifier = Modifier) {
    val turned by remember(turn) { derivedStateOf { turn.turned } }
    val fade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    AnimatedVisibility(turned, modifier, enter = fadeIn(fade), exit = fadeOut(fade)) {
        MapButton(onClick = { turn.toNorth() }) {
            val ink = LocalContentColor.current
            Canvas(
                Modifier.size(24.dp).graphicsLayer { rotationZ = -turn.bearing },
                contentDescription = stringResource(R.string.act_map_to_north),
            ) { drawNeedle(ink) }
        }
    }
}

/** A compass needle that points up: the half to the north is solid, the other one faint. */
private fun DrawScope.drawNeedle(ink: Color) {
    val half = 5.dp.toPx()
    val end = 1.dp.toPx()
    fun side(tip: Float) = Path().apply {
        moveTo(center.x - half, center.y)
        lineTo(center.x, tip)
        lineTo(center.x + half, center.y)
        close()
    }
    drawPath(side(end), ink)
    drawPath(side(size.height - end), ink, alpha = SOUTH_ALPHA)
}

/** The south half of the needle, which only completes its shape. */
private const val SOUTH_ALPHA = 0.4f
