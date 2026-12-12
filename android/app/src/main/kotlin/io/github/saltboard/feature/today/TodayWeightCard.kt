// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalUnitSystem
import io.github.saltboard.core.ui.components.AutoSizeNumber
import io.github.saltboard.core.ui.components.LastWeighInLine
import io.github.saltboard.core.ui.components.lastWeighInText
import io.github.saltboard.core.ui.components.numberWithUnit
import io.github.saltboard.core.ui.is24HourClock
import io.github.saltboard.core.ui.spokenMeasure
import io.github.saltboard.core.ui.theme.metricNumber
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.core.ui.vibe.MetricGlyph
import java.time.LocalDate

/**
 * The Weight card (docs/ux-home.md §5.6): the latest weigh-in on or before the shown day. One
 * from an earlier day is muted and dated ("Last weigh-in 3 Dec", read with the month spelled
 * out), with the history icon when it is out of date, so it never reads as the shown day's.
 * [today] decides whether the date needs its year.
 */
@Composable
internal fun WeightCard(
    weight: WeightModel,
    today: LocalDate,
    onOpen: (DetailMetric) -> Unit = {},
) {
    TodayCard(
        title = stringResource(R.string.today_weight_title),
        onClick = { onOpen(DetailMetric.Weight) },
        icon = MetricGlyph.Weight.mono,
        iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        val weightStyle = MaterialTheme.typography.displaySmall.metricNumber()
        val shown = Format.weightMeasure(weight.kg, LocalUnitSystem.current)
        val spokenWeight = spokenMeasure(shown)
        AutoSizeNumber(
            numberWithUnit(shown.number, shown.unit.symbol, weightStyle),
            style = if (weight.earlier) {
                weightStyle.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                weightStyle
            },
            modifier = Modifier.semantics { contentDescription = spokenWeight },
        )
        val details = listOfNotNull(
            weight.bodyFatPercent?.let {
                stringResource(R.string.today_weight_body_fat, Format.decimal(it))
            },
            weight.bmi?.let { stringResource(R.string.today_weight_bmi, Format.decimal(it)) },
        )
        if (details.isNotEmpty()) {
            Text(
                details.joinToString(" · "),
                style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (weight.earlier) {
            val spokenDate = lastWeighInText(weight.date, today, long = true)
            LastWeighInLine(
                lastWeighInText(weight.date, today),
                weight.outOfDate,
                MaterialTheme.typography.labelMedium,
                Modifier.semantics { contentDescription = spokenDate },
            )
        }
        weight.time?.let { time ->
            val clock = Format.timeOfDay(time, is24HourClock())
            Text(
                stringResource(R.string.today_weight_latest_at, clock),
                style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
