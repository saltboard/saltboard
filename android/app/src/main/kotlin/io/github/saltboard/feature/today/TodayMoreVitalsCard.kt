// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.components.numberWithUnit
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.metricNumber
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.core.ui.vibe.MetricGlyph

/** Below the fold: SpO2 average and lowest of the day; opens the SpO2 detail. */
@Composable
internal fun MoreVitalsCard(model: MoreVitalsModel, onOpen: (DetailMetric) -> Unit = {}) {
    TodayCard(
        title = stringResource(R.string.today_more_vitals_title),
        onClick = { onOpen(DetailMetric.Spo2) },
        icon = MetricGlyph.Spo2.mono,
        iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.numberToLabel)) {
                Text(
                    stringResource(R.string.today_spo2),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val style = MaterialTheme.typography.headlineSmall.metricNumber()
                Text(numberWithUnit(Format.integer(model.spo2Average), "%", style), style = style)
            }
            model.spo2Lowest?.let {
                Text(
                    stringResource(R.string.today_spo2_lowest, Format.integer(it)),
                    style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
