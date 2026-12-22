// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.map

/**
 * What a map with laps draws for the selected lap (docs/ux-activity-extras.md 2.3): whether the
 * whole track is dimmed as context, the [lap] drawn on top of it, and where the start dot and the
 * end flag sit ([ends], null = neither is drawn). [TrackMap] and [TrackMapStandIn] both draw it.
 */
internal data class LapMapLook(
    val trackDimmed: Boolean,
    val lap: TrackRun?,
    val ends: Pair<Pair<Double, Double>, Pair<Double, Double>>?,
)

/** The [LapMapLook] of [geometry] with the laps [runs] when lap [selected] (null = none) is chosen. */
internal fun lapMapLook(
    geometry: TrackGeometry,
    runs: List<TrackRun>,
    selected: Int?,
): LapMapLook {
    val lap = selected?.let { n -> runs.firstOrNull { it.number == n } }
        ?.takeIf { it.points.size >= 2 }
    val start = lap?.points?.first() ?: geometry.start
    val end = lap?.points?.last() ?: geometry.end
    return LapMapLook(
        trackDimmed = lap != null,
        lap = lap,
        ends = if (start != null && end != null) start to end else null,
    )
}
