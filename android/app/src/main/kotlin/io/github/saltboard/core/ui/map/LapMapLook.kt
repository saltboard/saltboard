// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.map

/**
 * What the map shows for the selected run or lap of a scope bar (docs/ux-activity-extras.md 2.3,
 * §7).
 */
internal sealed interface TrackSelection {
    /** Nothing selected: the whole activity. */
    data object Whole : TrackSelection

    /** [run] is selected and has a GPS point or more: the map shows and frames only its points. */
    data class Segment(val run: TrackRun) : TrackSelection

    /**
     * Entry [number] is selected and has no GPS point: no segment is drawn and the map is framed
     * as for the whole activity. The screen says why ("No GPS for this lap").
     */
    data class NoGps(val number: Int) : TrackSelection
}

/**
 * The [TrackSelection] for entry [selected] (null = none) of [runs]. An entry missing from [runs]
 * has no points, like one with an empty track: the map never falls back to the whole track as if
 * nothing were selected.
 */
internal fun trackSelection(runs: List<TrackRun>, selected: Int?): TrackSelection {
    if (selected == null) return TrackSelection.Whole
    val run = runs.firstOrNull { it.number == selected }
    return if (run != null && run.points.isNotEmpty()) {
        TrackSelection.Segment(run)
    } else {
        TrackSelection.NoGps(selected)
    }
}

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

/**
 * The [LapMapLook] of [geometry] with the laps [runs] when lap [selected] (null = none) is chosen:
 * the plain track with its own ends for the whole activity; the track dimmed under the lap with
 * the lap's ends for a lap with GPS points (a single fix gets both at that point); the track
 * dimmed alone, without a segment, start dot or end flag, for a lap without any.
 */
internal fun lapMapLook(
    geometry: TrackGeometry,
    runs: List<TrackRun>,
    selected: Int?,
): LapMapLook = when (val selection = trackSelection(runs, selected)) {
    TrackSelection.Whole -> LapMapLook(
        trackDimmed = false,
        lap = null,
        ends = geometry.start?.let { start -> geometry.end?.let { start to it } },
    )

    is TrackSelection.Segment -> LapMapLook(
        trackDimmed = true,
        lap = selection.run,
        ends = selection.run.points.first() to selection.run.points.last(),
    )

    is TrackSelection.NoGps -> LapMapLook(trackDimmed = true, lap = null, ends = null)
}

/**
 * What a map with waves (or a snow sport's runs) draws (docs/ux-activity-extras.md §7.2).
 * [TrackMap] and [TrackMapStandIn] both draw it.
 *
 * @property session the whole session: the way between the [waves] muted under them, and the number
 *   of each where it starts.
 * @property waves the waves drawn, each cased, later ones over earlier ones.
 * @property ends the start dot and the end flag; null = neither is drawn.
 */
internal data class RunMapLook(
    val session: Boolean,
    val waves: List<TrackRun>,
    val ends: Pair<Pair<Double, Double>, Pair<Double, Double>>?,
) {
    /** Whether [wave] has the accent colour: the longest among the others, not when it is alone. */
    fun accents(wave: TrackRun): Boolean = session && wave.highlight
}

/**
 * The [RunMapLook] of the waves [runs] when wave [selected] (null = none) is chosen: only that
 * wave, with its own ends; the whole session without a choice or for a wave without GPS. Null when
 * no wave has a GPS point: the map draws the plain track.
 */
internal fun runMapLook(runs: List<TrackRun>, selected: Int?): RunMapLook? {
    val drawn = runs.filter { it.points.isNotEmpty() }.inDrawingOrder()
    if (drawn.isEmpty()) return null
    return when (val selection = trackSelection(drawn, selected)) {
        is TrackSelection.Segment -> RunMapLook(
            session = false,
            waves = listOf(selection.run),
            ends = selection.run.points.first() to selection.run.points.last(),
        )

        else -> RunMapLook(session = true, waves = drawn, ends = null)
    }
}

/** These runs by number, the highlighted one last, so that it lies over the others. */
internal fun List<TrackRun>.inDrawingOrder(): List<TrackRun> =
    sortedBy { if (it.highlight) Int.MAX_VALUE else it.number }
