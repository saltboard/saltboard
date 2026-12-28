// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.Vo2Sport
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.art.MetricGlyph
import io.github.saltboard.core.ui.components.QuietRow
import io.github.saltboard.core.ui.components.WholeWordsText
import io.github.saltboard.core.ui.components.quietRowDetailStyle
import io.github.saltboard.core.ui.spokenLabel
import io.github.saltboard.core.ui.spokenParts
import io.github.saltboard.core.ui.spokenVo2max
import io.github.saltboard.core.ui.spokenWhole
import io.github.saltboard.core.ui.theme.Topic

/*
 * The quiet rows of Today (docs/ux-home.md section 5.8): values that change slowly.
 */

/** Blood oxygen of the day: the average, and the lowest reading. */
@Composable
internal fun Spo2Row(model: Spo2Model, onOpen: (DetailMetric) -> Unit) {
    val title = stringResource(R.string.metric_title_spo2)
    val average = Format.integer(model.average)
    val lowest = model.lowest?.let { Format.integer(it) }
    QuietRow(
        topic = Topic.Heart,
        glyph = MetricGlyph.Spo2,
        title = title,
        value = average,
        unit = "%",
        spoken = spokenParts(
            title,
            spokenWhole(R.plurals.unit_spoken_percent, average),
            lowest?.let { spokenLabel(R.string.today_spo2_lowest, it) },
        ),
        onClick = { onOpen(DetailMetric.Spo2) },
    ) {
        if (lowest != null) DetailLine(stringResource(R.string.today_spo2_lowest, lowest))
    }
}

/**
 * "New VO2max estimate", only on the day Garmin made it: the value itself, its history and what it
 * means live on Me.
 */
@Composable
internal fun NewVo2Row(estimate: NewVo2Model, onOpen: (DetailMetric) -> Unit) {
    val title = stringResource(R.string.today_vo2_new)
    val value = Format.integer(estimate.value)
    val sport = stringResource(
        when (estimate.sport) {
            Vo2Sport.Running -> R.string.fitness_running
            Vo2Sport.Cycling -> R.string.fitness_cycling
        },
    )
    QuietRow(
        topic = Topic.Fitness,
        glyph = MetricGlyph.Vo2Max,
        title = title,
        value = value,
        unit = stringResource(R.string.unit_vo2max),
        spoken = spokenParts(title, spokenVo2max(value), sport),
        onClick = { onOpen(DetailMetric.Vo2Max) },
    ) {
        DetailLine(sport)
    }
}

@Composable
private fun DetailLine(text: String) {
    WholeWordsText(
        text,
        quietRowDetailStyle(),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
