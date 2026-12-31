// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.metric.DetailMetric

/*
 * The surf-art metric icon family (android/docs/design.md section 10.1): which glyph each metric
 * gets, and the one composable that draws it. The art is generated into MetricIcons.kt by
 * tools/generate_metric_icons.py.
 */

/**
 * The icon of each metric with a detail screen: the same glyph on Home, in Trends and in the detail
 * hero.
 */
val DetailMetric.glyph: MetricGlyph
    get() = when (this) {
        DetailMetric.HeartRate -> MetricGlyph.HeartRate
        DetailMetric.Hrv -> MetricGlyph.Hrv
        DetailMetric.BodyBattery -> MetricGlyph.BodyBattery
        DetailMetric.Stress -> MetricGlyph.Stress
        DetailMetric.Spo2 -> MetricGlyph.Spo2
        DetailMetric.Sleep -> MetricGlyph.Sleep
        DetailMetric.Steps -> MetricGlyph.Steps
        DetailMetric.Intensity -> MetricGlyph.Intensity
        DetailMetric.ActiveKcal -> MetricGlyph.Calories
        DetailMetric.Distance -> MetricGlyph.Distance
        DetailMetric.Weight -> MetricGlyph.Weight
        DetailMetric.Vo2Max -> MetricGlyph.Vo2Max
        DetailMetric.FitnessAge -> MetricGlyph.FitnessAge
    }

/**
 * A metric glyph in an M3E icon slot, drawn for 18 to 24 dp (design.md 10.1). [duo] draws the surf
 * detail at reduced alpha (rings and card headers that already use colour); otherwise one colour.
 * Decorative: its label or value always stands next to it, so TalkBack does not read it twice.
 *
 * @param tint the theme colour (e.g. `onSurfaceVariant`, a series colour); never a fixed colour.
 */
@Composable
fun MetricIcon(
    glyph: MetricGlyph,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    tint: Color = LocalContentColor.current,
    duo: Boolean = false,
) {
    Icon(
        if (duo) glyph.duo else glyph.mono,
        contentDescription = null,
        tint = tint,
        modifier = modifier.size(size),
    )
}
