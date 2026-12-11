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
import io.github.saltboard.core.ui.components.numberWithUnit
import io.github.saltboard.core.ui.is24HourClock
import io.github.saltboard.core.ui.spokenMeasure
import io.github.saltboard.core.ui.theme.metricNumber
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.core.ui.vibe.MetricGlyph

@Composable
internal fun WeightCard(weight: WeightModel, onOpen: (DetailMetric) -> Unit = {}) {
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
            style = weightStyle,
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
