// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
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
import io.github.saltboard.core.ui.spokenList
import io.github.saltboard.core.ui.spokenMetricNumber
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.metricNumber
import io.github.saltboard.core.ui.titleRes
import io.github.saltboard.core.ui.unitOf
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val DayFormat: DateTimeFormatter get() = Format.formatter(DateSkeleton.DAY_TITLE)

/** What [FitnessHero] shows and reads once there is a value. */
private class FitnessHeroContent(
    val number: String,
    val changes: List<FitnessChange>,
    val lines: List<HeroLine>,
    val stale: Boolean,
)

/**
 * Hero of the two fitness details: Garmin's number, its changes (fitness age: over the range;
 * VO2max: [vo2Changes]) and plain context lines (VO2max: [vo2Lines], with an info button while the
 * estimate is stale). Like the other heroes it is one polite live region that says "loading" until
 * there is a value or none; when the history could not be loaded it says that, as they do.
 */
@Composable
internal fun FitnessHero(state: MetricDetailUiState) {
    val metric = state.metric
    val values = if (metric == DetailMetric.Vo2Max) state.vo2Values() else state.history.primary
    val latest = MetricDetailMath.latestOnOrBefore(values, state.date)
    val content = latest?.let { (date, value) -> fitnessHeroContent(state, values, date, value) }
    val missing = stringResource(
        when {
            state.historyLoading -> R.string.metric_loading_value
            state.historyIncomplete -> R.string.reason_not_loaded
            metric == DetailMetric.Vo2Max -> R.string.fitness_vo2_none
            else -> R.string.fitness_age_none
        },
    )
    val spoken = if (content == null) {
        listOf(missing)
    } else {
        listOf(spokenMetricNumber(metric, content.number)) +
            content.changes.flatMap { listOfNotNull(it.spoken, it.detail) } +
            content.lines.map { it.spoken }
    }
    val description = spokenList(listOf(stringResource(metric.titleRes())) + spoken)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Column(
            modifier = Modifier.weight(1f).clearAndSetSemantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = description
            },
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.numberToLabel),
        ) {
            when {
                content != null -> FitnessHeroValue(content, metric)

                state.historyLoading -> HeroValue(value = null, beside = null)

                state.historyIncomplete -> {
                    HeroValue(value = null, beside = null)
                    Text(
                        missing,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                else -> Text(
                    missing,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        // Outside the merged hero node: its own TalkBack button.
        if (content?.stale == true) Vo2StaleInfoButton()
    }
}

/** The number with its unit, the changes and the context lines. */
@Composable
private fun FitnessHeroValue(content: FitnessHeroContent, metric: DetailMetric) {
    Row(horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs)) {
        Text(
            content.number,
            style = MaterialTheme.typography.displaySmall.metricNumber(),
            modifier = Modifier.alignByBaseline(),
        )
        Text(
            unitOf(metric).orEmpty(),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.alignByBaseline(),
        )
    }
    content.changes.forEach { change ->
        ChangeLine(change.change, change.shown)
        change.detail?.let { HeroText(it) }
    }
    content.lines.forEach { HeroText(it.shown) }
}

@Composable
private fun HeroText(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** The hero of the [latestValue] of [values], measured on [latestDate]. */
@Composable
private fun fitnessHeroContent(
    state: MetricDetailUiState,
    values: Map<LocalDate, Double>,
    latestDate: LocalDate,
    latestValue: Double,
): FitnessHeroContent {
    val estimates = if (state.metric == DetailMetric.Vo2Max) {
        MetricDetailMath.vo2Estimates(state.history, state.vo2Sport)
    } else {
        emptyList()
    }
    val vo2 = FitnessMath.vo2Status(estimates, state.date)
    if (vo2 != null) {
        val changes = vo2Changes(state, estimates, vo2.stale)
        return FitnessHeroContent(
            // Garmin's own integer of the shown sport, the number the watch shows.
            number = Format.integer(vo2.latest.rounded),
            changes = changes,
            // Next to the changes over the years the last step of 1 says little.
            lines = vo2Lines(
                vo2,
                state.vo2Sport,
                withLastChange = !state.showsAllVo2Years || changes.isEmpty(),
            ),
            stale = vo2.stale,
        )
    }
    val window = MetricDetailMath.window(state.date, state.range)
    val change = FitnessMath.fitnessAgeChange(values.filterKeys { it in window })
    return FitnessHeroContent(
        number = Format.integer(FitnessMath.roundHalfUp(latestValue)),
        changes = listOfNotNull(
            change?.let {
                FitnessChange(
                    change = it,
                    shown = fitnessChangeText(it, state.range),
                    spoken = fitnessChangeText(it, state.range, spoken = true),
                )
            },
        ),
        lines = listOf(ageLine(state, latestDate)),
        stale = false,
    )
}

/** A hero line as shown (short date) and as TalkBack reads it (long date). */
internal data class HeroLine(val shown: String, val spoken: String)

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
 * [withLastChange]), then the
 * estimate's day, or "No new estimate since" when it is more than [FitnessMath.STALE_DAYS] days
 * old.
 */
@Composable
internal fun vo2Lines(
    status: Vo2Status,
    sport: Vo2Sport,
    withLastChange: Boolean,
): List<HeroLine> {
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

/** The fitness-age hero's line: actual and achievable age from Garmin's response of [date]. */
@Composable
private fun ageLine(state: MetricDetailUiState, date: LocalDate): HeroLine {
    val age = state.fitnessAges[date]
    val actual = age?.chronologicalAge?.takeIf { it > 0 }
    val achievable = age?.achievableFitnessAge?.takeIf { it > 0.0 }?.let(FitnessMath::roundHalfUp)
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
