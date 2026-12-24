// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalUnitSystem
import io.github.saltboard.core.ui.art.MetricGlyph
import io.github.saltboard.core.ui.spokenMeasure
import io.github.saltboard.core.ui.spokenParts
import io.github.saltboard.core.ui.theme.Topic
import java.time.LocalDate

/** A weigh-in as a row shows it; [outOfDate] mutes it ([WeighInAge]). */
@Immutable
data class WeightModel(
    val kg: Double,
    val bodyFatPercent: Double?,
    val date: LocalDate,
    val outOfDate: Boolean,
)

/**
 * The latest weigh-in with its day; an old one is muted, with the history icon before its day. The
 * weight is a fact without a comparison (docs/health.md).
 */
@Composable
fun WeightRow(
    weight: WeightModel,
    today: LocalDate,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = stringResource(R.string.today_weight_title)
    val shown = Format.weightMeasure(weight.kg, LocalUnitSystem.current)
    val bodyFat = weight.bodyFatPercent?.let {
        stringResource(R.string.today_weight_body_fat, Format.decimal(it))
    }
    QuietRow(
        topic = Topic.Body,
        glyph = MetricGlyph.Weight,
        title = title,
        value = shown.number,
        unit = shown.unit.symbol,
        spoken = spokenParts(
            title,
            spokenMeasure(shown),
            lastWeighInText(weight.date, today, long = true),
            bodyFat,
        ),
        onClick = onOpen,
        modifier = modifier,
        muted = weight.outOfDate,
    ) {
        LastWeighInLine(
            lastWeighInText(weight.date, today),
            weight.outOfDate,
            quietRowDetailStyle(),
        )
        bodyFat?.let {
            WholeWordsText(
                it,
                quietRowDetailStyle(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
