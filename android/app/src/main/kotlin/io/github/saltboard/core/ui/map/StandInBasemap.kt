// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.map

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope

/**
 * A drawn map under the track of [TrackMapStandIn], for renders that show more than its plain
 * surface. The app has none: the tests that draw such a picture bring their own
 * ([LocalStandInBasemap]).
 */
interface StandInBasemap {
    /**
     * Fills the canvas with the map in the light or [dark] look. [project] gives the pixels of
     * points (latitude, longitude) with the camera of the track, turned as the map is.
     */
    fun DrawScope.drawUnder(dark: Boolean, project: (List<Pair<Double, Double>>) -> List<Offset>)
}

/** The map under the stand-in's tracks; null, its plain surface, unless a test provides one. */
val LocalStandInBasemap = staticCompositionLocalOf<StandInBasemap?> { null }

/**
 * What a picture without any map data says in the place of the map credit, which names the sources
 * of the real map's data: [onMap] over a map, [onImage] on a share image.
 */
class StandInCredit(val onMap: String, val onImage: String)

/** The [StandInCredit] of the QA renders; null, the real credit, unless a test provides one. */
val LocalStandInCredit = staticCompositionLocalOf<StandInCredit?> { null }

/**
 * The credit to show instead of the real one; always null with the real map ([MapEngine.MapLibre]).
 */
@Composable
internal fun standInCredit(): StandInCredit? =
    LocalStandInCredit.current.takeIf { LocalMapEngine.current == MapEngine.StandIn }
