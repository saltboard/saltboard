// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import androidx.annotation.StringRes
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.FitnessMath
import io.github.saltboard.core.metric.Vo2Sport
import io.github.saltboard.core.metric.Vo2Status
import io.github.saltboard.core.ui.DateSkeleton
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.components.ChangeLine
import io.github.saltboard.core.ui.components.FitnessChange
import io.github.saltboard.core.ui.components.Vo2StaleInfoButton
import io.github.saltboard.core.ui.components.fitnessChangeText
import io.github.saltboard.core.ui.components.vo2RecentChange
import io.github.saltboard.core.ui.components.vo2YearsChange
import io.github.saltboard.core.ui.formatValue
import io.github.saltboard.core.ui.spokenList
import io.github.saltboard.core.ui.spokenMetricNumber
import io.github.saltboard.core.ui.titleRes
import io.github.saltboard.core.ui.unitOf
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val DayFormat: DateTimeFormatter get() = Format.formatter(DateSkeleton.DAY_TITLE)

/** What [FitnessHero] writes and reads under the number. */
private class FitnessHeroText(val changes: List<FitnessChange>, val lines: List<HeroLine>)

/**
 * Hero of the two fitness details: Garmin's number, its changes (fitness age: over the range;
 * VO2max: [Vo2Hero]) and plain context lines (VO2max: [vo2Lines], with an info button while the
 * estimate is stale). Like the other heroes it says "loading" until there is a value or none, and
 * "Offline" or "not loaded" when the history could not be loaded.
 */
@Composable
internal fun FitnessHero(state: MetricDetailUiState) {
    val metric = state.metric
    val hero = state.fitnessHero()
    val text = hero?.let { fitnessHeroText(it, state) }
    val missing = fitnessGapText(state.fitnessGap, metric)
    val number = hero?.let { heroNumber(it) }
    val spoken = if (text == null || number == null) {
        listOf(missing)
    } else {
        listOf(spokenMetricNumber(metric, number)) +
            text.changes.flatMap { listOfNotNull(it.spoken, it.detail) } +
            text.lines.map { it.spoken }
    }
    DetailHero(
        spoken = spokenList(listOf(stringResource(metric.titleRes())) + spoken),
        action = { if (hero is Vo2Hero && hero.status.stale) Vo2StaleInfoButton() },
    ) {
        when {
            text != null -> {
                // In the colour of the page's own text.
                HeroValue(number, unitOf(metric), color = LocalContentColor.current)
                text.changes.forEach { change ->
                    ChangeLine(change.change, change.shown)
                    change.detail?.let { HeroText(it) }
                }
                text.lines.forEach { HeroText(it.shown) }
            }

            state.fitnessGap == FitnessGap.None -> Text(
                missing,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            else -> {
                HeroValue(value = null, beside = null)
                if (state.fitnessGap != FitnessGap.Loading) HeroNote(missing)
            }
        }
    }
}

/** The number of [hero]: a VO2max is whole, a fitness age has one decimal. */
private fun heroNumber(hero: FitnessHeroModel): String = when (hero) {
    is Vo2Hero -> Format.integer(hero.status.latest.rounded)
    is AgeHero -> formatValue(DetailMetric.FitnessAge, hero.age)
}

/** What is read, and but for [FitnessGap.Loading] shown, without an estimate of [metric]. */
@Composable
private fun fitnessGapText(gap: FitnessGap, metric: DetailMetric): String = stringResource(
    when (gap) {
        FitnessGap.Loading -> R.string.metric_loading_value

        FitnessGap.Offline -> R.string.metric_gap_offline

        FitnessGap.NotLoaded -> R.string.reason_not_loaded

        FitnessGap.None -> if (metric == DetailMetric.Vo2Max) {
            R.string.fitness_vo2_none
        } else {
            R.string.fitness_age_none
        }
    },
)

@Composable
private fun HeroText(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** The words of [hero]. */
@Composable
private fun fitnessHeroText(hero: FitnessHeroModel, state: MetricDetailUiState): FitnessHeroText =
    when (hero) {
        is Vo2Hero -> FitnessHeroText(
            changes = listOfNotNull(
                hero.recent?.let { vo2RecentChange(it) },
                hero.years?.let { vo2YearsChange(it) },
            ),
            lines = vo2Lines(hero.status, state.vo2Sport, hero.showsLastChange),
        )

        is AgeHero -> FitnessHeroText(
            changes = listOfNotNull(
                hero.change?.let {
                    FitnessChange(
                        change = it,
                        shown = fitnessChangeText(it, state.range),
                        spoken = fitnessChangeText(it, state.range, spoken = true),
                    )
                },
            ),
            lines = listOf(ageLine(hero.ages)),
        )
    }

/** A hero line as shown (short date) and as TalkBack reads it (long date). */
private data class HeroLine(val shown: String, val spoken: String)

/** A line with [date] as its last argument, after [values]. */
@Composable
private fun datedLine(@StringRes res: Int, date: LocalDate, vararg values: String): HeroLine =
    HeroLine(
        stringResource(res, *values, Format.date(date, DateSkeleton.DAY_MONTH)),
        stringResource(res, *values, Format.date(date, DateSkeleton.DAY_MONTH_LONG)),
    )

/**
 * The VO2max hero's lines (ux-fitness-metrics.md section 3): the last integer change ("Changed
 * from 41 to 42 on 12 Nov", or "No change since" the first estimate within 12 months; only
 * [withLastChange]), then the estimate's day, or "No new estimate since" when it is more than
 * [FitnessMath.STALE_DAYS] days old.
 */
@Composable
private fun vo2Lines(status: Vo2Status, sport: Vo2Sport, withLastChange: Boolean): List<HeroLine> {
    val lastChange = status.step?.let {
        datedLine(
            R.string.fitness_vo2_changed,
            it.date,
            Format.integer(it.from),
            Format.integer(it.to),
        )
    } ?: status.unchangedSince?.let { datedLine(R.string.fitness_vo2_no_change_since, it) }
    val estimate = if (status.stale) {
        datedLine(R.string.fitness_vo2_stale, status.latest.date)
    } else {
        val text = stringResource(
            if (sport == Vo2Sport.Cycling) {
                R.string.fitness_vo2_cycling_estimate
            } else {
                R.string.fitness_vo2_running_estimate
            },
            status.latest.date.format(DayFormat),
        )
        HeroLine(text, text)
    }
    return listOfNotNull(lastChange.takeIf { withLastChange }, estimate)
}

/** The fitness-age hero's line: the actual and the achievable age Garmin sent with it. */
@Composable
private fun ageLine(ages: GarminAges): HeroLine {
    val actual = ages.actual
    val achievable = ages.achievable?.let { Format.decimal(it) }
    val text = when {
        actual != null && achievable != null -> stringResource(
            R.string.fitness_age_line,
            actual,
            achievable,
        )

        actual != null -> stringResource(R.string.fitness_age_line_no_achievable, actual)

        else -> stringResource(R.string.fitness_age_line_estimate)
    }
    return HeroLine(text, text)
}
