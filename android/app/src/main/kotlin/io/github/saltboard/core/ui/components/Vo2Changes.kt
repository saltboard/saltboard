// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.metric.Vo2Medians
import io.github.saltboard.core.metric.Vo2Trend
import io.github.saltboard.core.metric.Vo2Year
import io.github.saltboard.core.metric.Vo2YearsChange
import io.github.saltboard.core.stats.Change
import io.github.saltboard.core.stats.Direction
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.spokenLabel
import io.github.saltboard.core.ui.spokenList
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.tabularNumbers

/*
 * The changes of VO2max in words and the values of its years (docs/ux-fitness-metrics.md section
 * 3), the same on Me and in the detail: medians against medians, which the app calls typical
 * values.
 */

/**
 * A change of a fitness value: [shown] next to its arrow, [spoken] with the direction in words, and
 * optionally the numbers behind it in [detail].
 */
data class FitnessChange(
    val change: Change,
    val shown: String,
    val spoken: String,
    val detail: String? = null,
)

/** "1.2 vs the 90 days before", with both typical values. */
@Composable
fun vo2RecentChange(medians: Vo2Medians): FitnessChange {
    val days = Format.integer(Vo2Trend.HALF_DAYS)
    return FitnessChange(
        change = medians.change,
        shown = recentText(medians.change, days, spoken = false),
        spoken = recentText(medians.change, days, spoken = true),
        detail = stringResource(
            R.string.fitness_vo2_medians,
            days,
            Format.decimal(medians.recent),
            Format.decimal(medians.before),
        ),
    )
}

/** "3.7 from 2022 to 2026 (typical value per year)". */
@Composable
fun vo2YearsChange(years: Vo2YearsChange): FitnessChange {
    val first = vo2YearText(years.first)
    val last = vo2YearText(years.last)
    return FitnessChange(
        change = years.change,
        shown = yearsText(years.change, first, last, spoken = false),
        spoken = yearsText(years.change, first, last, spoken = true),
    )
}

@Composable
private fun recentText(change: Change, days: String, spoken: Boolean): String =
    if (change.direction == Direction.Same) {
        stringResource(R.string.fitness_vo2_change_before_same, days)
    } else {
        val amount = fitnessChangeAmount(change, spoken)
        if (spoken) {
            spokenLabel(R.string.fitness_vo2_change_before, amount, days)
        } else {
            stringResource(R.string.fitness_vo2_change_before, amount, days)
        }
    }

@Composable
private fun yearsText(change: Change, first: String, last: String, spoken: Boolean): String =
    if (change.direction == Direction.Same) {
        stringResource(R.string.fitness_vo2_change_years_same, first, last)
    } else {
        stringResource(
            R.string.fitness_vo2_change_years,
            fitnessChangeAmount(change, spoken),
            first,
            last,
        )
    }

/** The year in the locale's digits, without a thousands separator. */
fun vo2YearText(year: Vo2Year): String = Format.digits(year.year.toLong())

/**
 * Under a chart of all years: "Typical value per year", then each year with its value, the values
 * in the card's text colour and the rest in its [quiet] one. The card says it to TalkBack in one
 * text ([vo2YearsText]), so the caller clears the texts of the list.
 */
@Composable
fun Vo2YearList(
    years: List<Vo2Year>,
    modifier: Modifier = Modifier,
    quiet: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.numberToLabel)) {
        Text(
            stringResource(R.string.fitness_vo2_year_median),
            style = MaterialTheme.typography.labelMedium,
            color = quiet,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.m)) {
            years.forEach { year ->
                Row(horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs)) {
                    Text(
                        vo2YearText(year),
                        style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
                        color = quiet,
                        modifier = Modifier.alignByBaseline(),
                    )
                    Text(
                        Format.decimal(year.median),
                        style = MaterialTheme.typography.titleSmall.tabularNumbers(),
                        modifier = Modifier.alignByBaseline(),
                    )
                }
            }
        }
    }
}

/** The typical value of each of [years] for TalkBack: "Typical value per year, 2025: 45.9, …". */
@Composable
fun vo2YearsText(years: List<Vo2Year>): String = spokenList(
    listOf(stringResource(R.string.fitness_vo2_year_median)) + years.map {
        stringResource(R.string.label_value, vo2YearText(it), Format.decimal(it.median))
    },
)
