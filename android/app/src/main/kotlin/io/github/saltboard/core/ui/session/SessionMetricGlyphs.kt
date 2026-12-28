// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.session

import io.github.saltboard.core.ui.art.MetricGlyph

/**
 * The metric icon of a session's metric (design.md 10.1), the same glyph as the activity's stat
 * tile: time-type metrics get the stopwatch, pace and speed the board with speed lines.
 */
val SessionMetricKind.glyph: MetricGlyph
    get() = when (this) {
        SessionMetricKind.Distance -> MetricGlyph.Distance
        SessionMetricKind.Duration -> MetricGlyph.Duration
        SessionMetricKind.AvgPace -> MetricGlyph.Speed
        SessionMetricKind.AvgSpeed -> MetricGlyph.Speed
        SessionMetricKind.AvgHr -> MetricGlyph.HeartRate
        SessionMetricKind.MaxHr -> MetricGlyph.HeartRate
        SessionMetricKind.ElevGain -> MetricGlyph.Elevation
        SessionMetricKind.Calories -> MetricGlyph.Calories
        SessionMetricKind.Pace100 -> MetricGlyph.Swim
        SessionMetricKind.Pace500 -> MetricGlyph.Speed
        SessionMetricKind.Intervals -> MetricGlyph.Duration
        SessionMetricKind.Waves -> MetricGlyph.Waves
        SessionMetricKind.LongestWave -> MetricGlyph.Distance
        SessionMetricKind.MaxSpeed -> MetricGlyph.Speed
        SessionMetricKind.RidingTime -> MetricGlyph.Duration
        SessionMetricKind.MovingTime -> MetricGlyph.Duration
    }
