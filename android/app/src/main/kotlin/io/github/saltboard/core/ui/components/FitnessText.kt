// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.metric.FitnessAgeTile
import io.github.saltboard.core.metric.HISTORY_YEARS
import io.github.saltboard.core.stats.Change
import io.github.saltboard.core.stats.Direction
import io.github.saltboard.core.stats.Tone
import io.github.saltboard.core.ui.DateSkeleton
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.spokenMetricValue
import io.github.saltboard.core.ui.spokenParts
import io.github.saltboard.core.ui.spokenSentences
import io.github.saltboard.core.ui.theme.SaltboardTheme
import java.time.LocalDate
import kotlin.math.abs

/*
 * Words of the two fitness estimates, VO2max and fitness age, that Me and the metric details share
 * (docs/ux-fitness-metrics.md), and the line of a change, the same for every metric.
 */

/** The actual and the achievable age, each where Garmin gives it. */
@Composable
internal fun fitnessAgeLines(tile: FitnessAgeTile): List<String> = listOfNotNull(
    tile.actualAge?.let { stringResource(R.string.fitness_actual_age, it) },
    tile.achievable?.let { stringResource(R.string.fitness_achievable, Format.decimal(it)) },
)

/** What TalkBack reads for [tile]: the value, its [fitnessAgeLines], and an earlier day whole. */
@Composable
internal fun fitnessAgeSpoken(tile: FitnessAgeTile): String {
    val date = tile.from?.let { fitnessAgeDateLine(it, DateSkeleton.DAY_MONTH_LONG) }
    val age = spokenParts(
        stringResource(R.string.fitness_age),
        spokenMetricValue(DetailMetric.FitnessAge, tile.age),
    )
    return spokenSentences(listOf(age) + fitnessAgeLines(tile) + listOfNotNull(date))
}

/** "Updated 26 Nov": the day an earlier fitness age is from, written by [skeleton]. */
@Composable
internal fun fitnessAgeDateLine(day: LocalDate, skeleton: String): String =
    stringResource(R.string.fitness_age_updated, Format.date(day, skeleton))

/**
 * A change as arrow + text in the trend colour ([Tone.Good] green, [Tone.Attention] amber, neutral grey);
 * the text always carries the number and the period, so colour is never the only cue. On a coloured
 * card, and where a change is not judged, it takes the card's own [color].
 */
@Composable
fun ChangeLine(change: Change, text: String, modifier: Modifier = Modifier, color: Color? = null) {
    val ink = color ?: when (change.tone) {
        Tone.Good -> SaltboardTheme.colors.trendGood
        Tone.Attention -> SaltboardTheme.colors.trendWarn
        Tone.Neutral -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val direction = when (change.direction) {
        Direction.Up -> ChangeDirection.Up
        Direction.Down -> ChangeDirection.Down
        Direction.Same -> ChangeDirection.Same
    }
    ChangeIndicator(direction, text, ink, modifier)
}

/**
 * The period a fitness change or chart covers: "30 days" (7D and 30D: fitness metrics change
 * slowly), "90 days", "a year" or "3 years", with the number through [Format].
 */
@Composable
fun fitnessPeriodText(range: DetailRange): String = when (range) {
    DetailRange.D7, DetailRange.D30 ->
        stringResource(R.string.fitness_period_30d, Format.integer(DetailRange.D30.days))

    DetailRange.D90 ->
        stringResource(R.string.fitness_period_90d, Format.integer(DetailRange.D90.days))

    DetailRange.Y1 -> stringResource(R.string.fitness_period_1y)

    DetailRange.All ->
        stringResource(R.string.fitness_period_all, Format.integer(HISTORY_YEARS))
}

/**
 * "1.7 in 90 days" / "About the same over 90 days" for a change over [range] (one decimal, the arrow is drawn by
 * [ChangeLine]). [spoken] writes it for TalkBack: "1.7 higher in 90 days".
 */
@Composable
fun fitnessChangeText(change: Change, range: DetailRange, spoken: Boolean = false): String {
    val period = fitnessPeriodText(range)
    return if (change.direction == Direction.Same) {
        stringResource(R.string.fitness_change_same, period)
    } else {
        stringResource(R.string.fitness_change, fitnessChangeAmount(change, spoken), period)
    }
}

/**
 * How much a fitness value changed: "1.7" next to the drawn arrow, or, [spoken], with the arrow's
 * direction in words, "1.7 higher" or "1.7 lower".
 */
@Composable
fun fitnessChangeAmount(change: Change, spoken: Boolean): String {
    val amount = Format.decimal(abs(change.delta))
    return when {
        !spoken || change.direction == Direction.Same -> amount
        change.direction == Direction.Up -> stringResource(R.string.change_higher, amount)
        else -> stringResource(R.string.change_lower, amount)
    }
}
