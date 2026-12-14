// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.art.MetricGlyph
import io.github.saltboard.core.ui.chart.ChartLabel
import io.github.saltboard.core.ui.chart.ChartReferenceLine
import io.github.saltboard.core.ui.chart.SaltboardLineChart
import io.github.saltboard.core.ui.is24HourClock
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.tabularNumbers
import kotlin.math.roundToInt

@Composable
internal fun HeartRateCard(hr: HeartRateModel, onOpen: (DetailMetric) -> Unit = {}) {
    val bpm = stringResource(R.string.unit_bpm)
    val description =
        stringResource(R.string.today_hr_a11y, Format.integer(hr.min), Format.integer(hr.max))
    val is24Hour = is24HourClock()
    TodayCard(
        title = stringResource(R.string.today_hr_title),
        onClick = { onOpen(DetailMetric.HeartRate) },
        icon = MetricGlyph.HeartRate.duo,
        iconTint = SaltboardTheme.colors.seriesSteps,
        trailing = {
            val minLabel = stringResource(R.string.today_hr_min).lowercase()
            val maxLabel = stringResource(R.string.today_hr_max).lowercase()
            Text(
                listOfNotNull(
                    hr.min?.let { "$minLabel ${Format.integer(it)}" },
                    hr.max?.let { "$maxLabel ${Format.integer(it)}" },
                ).joinToString(" · "),
                style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
    ) {
        SaltboardLineChart(
            x = hr.hours,
            y = hr.bpm,
            areaFill = true,
            xRange = 0.0..24.0,
            xLabels = listOf(0, 6, 12, 18).map {
                ChartLabel(it.toDouble(), Format.axisHour(it, is24Hour))
            },
            unit = bpm,
            gapThreshold = TodayModelBuilder.HR_GAP_HOURS,
            referenceLines = listOfNotNull(hr.resting?.let { ChartReferenceLine(it.toDouble()) }),
            tooltip = { i ->
                "${Format.integer(hr.bpm[i])} $bpm · ${hourLabel(hr.hours[i], is24Hour)}"
            },
            contentDescription = description,
        )
    }
}

/** Hours since midnight of a day chart -> its time of day, the end of the day kept at 23:59. */
private fun hourLabel(hours: Double, is24Hour: Boolean): String {
    val totalMinutes = (hours * 60).roundToInt().coerceIn(0, 24 * 60 - 1)
    return Format.hourOfDay(totalMinutes / 60.0, is24Hour)
}
