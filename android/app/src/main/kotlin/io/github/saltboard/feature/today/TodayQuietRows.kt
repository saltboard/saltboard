// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.metric.FitnessAgeTile
import io.github.saltboard.core.metric.FitnessCardModel
import io.github.saltboard.core.metric.Vo2Tile
import io.github.saltboard.core.ui.DateSkeleton
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalUnitSystem
import io.github.saltboard.core.ui.art.MetricGlyph
import io.github.saltboard.core.ui.components.FitnessChangeLine
import io.github.saltboard.core.ui.components.LastWeighInLine
import io.github.saltboard.core.ui.components.QuietRow
import io.github.saltboard.core.ui.components.WholeWordsText
import io.github.saltboard.core.ui.components.fitnessAgeDateLine
import io.github.saltboard.core.ui.components.fitnessAgeLines
import io.github.saltboard.core.ui.components.fitnessAgeSpoken
import io.github.saltboard.core.ui.components.fitnessChangeText
import io.github.saltboard.core.ui.components.lastWeighInText
import io.github.saltboard.core.ui.components.quietRowDetailStyle
import io.github.saltboard.core.ui.components.vo2DateLine
import io.github.saltboard.core.ui.components.vo2Spoken
import io.github.saltboard.core.ui.is24HourClock
import io.github.saltboard.core.ui.spokenMeasure
import io.github.saltboard.core.ui.spokenWhole
import io.github.saltboard.core.ui.theme.Topic
import java.time.LocalDate

/*
 * The rows at the end of Today (docs/ux-home.md section 5.8): values that change slowly, each with
 * the date or range that belongs to it.
 */

/** Blood oxygen of the day: the average, and the lowest reading. */
@Composable
internal fun Spo2Row(model: Spo2Model, onOpen: (DetailMetric) -> Unit) {
    val title = stringResource(R.string.metric_title_spo2)
    val average = Format.integer(model.average)
    val lowest = model.lowest?.let {
        stringResource(R.string.today_spo2_lowest, Format.integer(it))
    }
    QuietRow(
        topic = Topic.Heart,
        glyph = MetricGlyph.Spo2,
        title = title,
        value = average,
        unit = "%",
        spoken = spokenParts(title, spokenWhole(R.plurals.unit_spoken_percent, average), lowest),
        onClick = { onOpen(DetailMetric.Spo2) },
    ) {
        if (lowest != null) DetailLine(lowest)
    }
}

/**
 * The latest weigh-in on or before the shown day. One from an earlier day is muted and dated ("Last
 * weigh-in 3 Dec", read with the month spelled out), with the history icon when it is out of date,
 * so it never reads as the shown day's. [today] decides whether the date needs its year.
 */
@Composable
internal fun WeightRow(weight: WeightModel, today: LocalDate, onOpen: (DetailMetric) -> Unit) {
    val title = stringResource(R.string.today_weight_title)
    val shown = Format.weightMeasure(weight.kg, LocalUnitSystem.current)
    val time = weight.time?.let {
        stringResource(R.string.today_weight_latest_at, Format.timeOfDay(it, is24HourClock()))
    }
    val bodyFat = weight.bodyFatPercent?.let {
        stringResource(R.string.today_weight_body_fat, Format.decimal(it))
    }
    val earlier = if (weight.earlier) lastWeighInText(weight.date, today) else null
    QuietRow(
        topic = Topic.Body,
        glyph = MetricGlyph.Weight,
        title = title,
        value = shown.number,
        unit = shown.unit.symbol,
        spoken = spokenParts(
            title,
            spokenMeasure(shown),
            earlier?.let { lastWeighInText(weight.date, today, long = true) },
            time,
            bodyFat,
        ),
        onClick = { onOpen(DetailMetric.Weight) },
        muted = weight.earlier,
    ) {
        earlier?.let { LastWeighInLine(it, weight.outOfDate, quietRowDetailStyle()) }
        time?.let { DetailLine(it) }
        bodyFat?.let { DetailLine(it) }
    }
}

/** VO2max and fitness age, each where Garmin has one. */
@Composable
internal fun FitnessRows(
    fitness: FitnessCardModel,
    onOpen: (DetailMetric) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(DAY_CARD_GAP)) {
        fitness.vo2?.let { Vo2MaxRow(it, onOpen) }
        fitness.fitnessAge?.let { FitnessAgeRow(it, onOpen) }
    }
}

/** Garmin's latest VO2max estimate: its change over 90 days and its date, or how old it is. */
@Composable
private fun Vo2MaxRow(tile: Vo2Tile, onOpen: (DetailMetric) -> Unit) {
    val change = tile.change.takeUnless { tile.stale }
    QuietRow(
        topic = Topic.Fitness,
        glyph = MetricGlyph.Vo2Max,
        title = stringResource(R.string.fitness_vo2max),
        value = Format.integer(tile.estimate.rounded),
        unit = stringResource(R.string.unit_vo2max),
        spoken = vo2Spoken(
            tile,
            change?.let { fitnessChangeText(it, DetailRange.D90, spoken = true) },
        ),
        onClick = { onOpen(DetailMetric.Vo2Max) },
        muted = tile.stale,
    ) {
        change?.let { FitnessChangeLine(it, fitnessChangeText(it, DetailRange.D90)) }
        DetailLine(vo2DateLine(tile, DateSkeleton.DAY_MONTH))
    }
}

/** Garmin's fitness age beside the actual and the achievable one; an earlier day's is dated. */
@Composable
private fun FitnessAgeRow(tile: FitnessAgeTile, onOpen: (DetailMetric) -> Unit) {
    val from = tile.from
    QuietRow(
        topic = Topic.Fitness,
        glyph = MetricGlyph.FitnessAge,
        title = stringResource(R.string.fitness_age),
        value = Format.integer(tile.age),
        unit = stringResource(R.string.fitness_unit_years),
        spoken = fitnessAgeSpoken(tile),
        onClick = { onOpen(DetailMetric.FitnessAge) },
        muted = from != null,
    ) {
        fitnessAgeLines(tile).forEach { DetailLine(it) }
        from?.let { DetailLine(fitnessAgeDateLine(it, DateSkeleton.DAY_MONTH)) }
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
