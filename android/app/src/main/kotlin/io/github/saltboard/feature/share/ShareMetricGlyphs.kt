// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import io.github.saltboard.core.ui.art.MetricGlyph

/**
 * The metric icon of a share-image metric (design.md 10.1), the same glyph as the activity's stat
 * tile: time-type metrics get the stopwatch, pace and speed the board with speed lines.
 */
val ShareMetricKind.glyph: MetricGlyph
    get() = when (this) {
        ShareMetricKind.Distance -> MetricGlyph.Distance
        ShareMetricKind.Duration -> MetricGlyph.Duration
        ShareMetricKind.AvgPace -> MetricGlyph.Speed
        ShareMetricKind.AvgSpeed -> MetricGlyph.Speed
        ShareMetricKind.AvgHr -> MetricGlyph.HeartRate
        ShareMetricKind.MaxHr -> MetricGlyph.HeartRate
        ShareMetricKind.ElevGain -> MetricGlyph.Elevation
        ShareMetricKind.Calories -> MetricGlyph.Calories
        ShareMetricKind.Pace100 -> MetricGlyph.Swim
        ShareMetricKind.Pace500 -> MetricGlyph.Speed
        ShareMetricKind.Intervals -> MetricGlyph.Duration
        ShareMetricKind.Waves -> MetricGlyph.Waves
        ShareMetricKind.LongestWave -> MetricGlyph.Distance
        ShareMetricKind.MaxSpeed -> MetricGlyph.Speed
        ShareMetricKind.OnTheWater -> MetricGlyph.Duration
    }
