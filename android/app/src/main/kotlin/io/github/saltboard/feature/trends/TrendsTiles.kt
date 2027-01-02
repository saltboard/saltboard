// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.MetricChange
import io.github.saltboard.core.stats.TrendMath
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalUnitSystem
import io.github.saltboard.core.ui.art.MetricGlyph
import io.github.saltboard.core.ui.chart.SmallBars
import io.github.saltboard.core.ui.components.AutoSizeNumber
import io.github.saltboard.core.ui.components.CardSkeleton
import io.github.saltboard.core.ui.components.MetricTile
import io.github.saltboard.core.ui.components.MetricTilePair
import io.github.saltboard.core.ui.components.StatusLine
import io.github.saltboard.core.ui.components.TileRowScope
import io.github.saltboard.core.ui.components.TopicTile
import io.github.saltboard.core.ui.components.durationText
import io.github.saltboard.core.ui.loadingText
import io.github.saltboard.core.ui.spokenActivityDuration
import io.github.saltboard.core.ui.spokenList
import io.github.saltboard.core.ui.spokenMeasure
import io.github.saltboard.core.ui.spokenParts
import io.github.saltboard.core.ui.spokenVigorousMinutes
import io.github.saltboard.core.ui.theme.CardTone
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.Topic
import io.github.saltboard.core.ui.theme.metricNumber
import io.github.saltboard.core.ui.unbroken
import io.github.saltboard.core.ui.vigorousMinutesText

/*
 * The four tiles under the steps (docs/ux-trends.md section 3): on foot, active calories, intensity
 * and activity time, each with small bars: a day each in a week, a week each in a month.
 */

/** The two rows of the four tiles. */
internal enum class TileRow { MovedAndBurned, Effort }

private enum class SumTile(val input: TrendsInput, @StringRes val label: Int) {
    OnFoot(TrendsInput.Days, R.string.trends_on_foot),
    ActiveKcal(TrendsInput.Days, R.string.trends_active_kcal),
    Intensity(TrendsInput.Days, R.string.today_intensity_title),
    ActivityTime(TrendsInput.Activities, R.string.trends_activity_time),
}

private val TileRow.tiles: List<SumTile>
    get() = when (this) {
        TileRow.MovedAndBurned -> listOf(SumTile.OnFoot, SumTile.ActiveKcal)
        TileRow.Effort -> listOf(SumTile.Intensity, SumTile.ActivityTime)
    }

/** One [row] of tiles; each shows its own skeleton while its own part loads. */
@Composable
internal fun SumTiles(row: TileRow, summary: TrendsSummary, modifier: Modifier = Modifier) {
    val usual = remember(summary) { TrendsUsual.tiles(summary) }
    MetricTilePair(row.tiles.map { stringResource(it.label) }, modifier) {
        row.tiles.forEach { tile ->
            if (summary.showsSkeleton(tile.input)) {
                CardSkeleton(loadingText(stringResource(tile.label)), tile.tone()) {
                    SumTileOf(tile, usual, clickable = false)
                }
            } else {
                SumTileOf(tile, summary, clickable = true)
            }
        }
    }
}

/** The activity time is the one coloured block of the four (android/docs/design.md section 1). */
@Composable
private fun SumTile.tone(): CardTone = when (this) {
    SumTile.ActivityTime -> SaltboardTheme.topics.of(Topic.Water).block
    else -> SaltboardTheme.topics.neutral
}

@Composable
private fun TileRowScope.SumTileOf(tile: SumTile, summary: TrendsSummary, clickable: Boolean) {
    if (summary.failed.any(tile.input)) {
        NoValueTile(tile, stringResource(R.string.trends_tile_failed), clickable)
        return
    }
    when (tile) {
        SumTile.OnFoot -> OnFootTile(summary, clickable)
        SumTile.ActiveKcal -> ActiveKcalTile(summary, clickable)
        SumTile.Intensity -> IntensityTile(summary, clickable)
        SumTile.ActivityTime -> ActivityTimeTile(summary, clickable)
    }
}

private val SumTile.metric: DetailMetric?
    get() = when (this) {
        SumTile.OnFoot -> DetailMetric.Distance
        SumTile.ActiveKcal -> DetailMetric.Calories
        SumTile.Intensity -> DetailMetric.Intensity
        SumTile.ActivityTime -> null
    }

private val SumTile.topic: Topic
    get() = when (this) {
        SumTile.OnFoot, SumTile.ActiveKcal -> Topic.Activity
        SumTile.Intensity -> Topic.Fitness
        SumTile.ActivityTime -> Topic.Water
    }

private val SumTile.glyph: MetricGlyph
    get() = when (this) {
        SumTile.OnFoot -> MetricGlyph.Distance
        SumTile.ActiveKcal -> MetricGlyph.Calories
        SumTile.Intensity -> MetricGlyph.Intensity
        SumTile.ActivityTime -> MetricGlyph.Duration
    }

/** The tile opens its metric, the activity time the period's activities. */
@Composable
private fun SumTile.opens(clickable: Boolean): (() -> Unit)? {
    val metric = metric
    val openMetric = LocalOpenMetric.current
    val openActivities = LocalOpenActivities.current
    return when {
        !clickable -> null
        metric != null -> openMetric?.let { { it(metric) } }
        else -> openActivities?.let { { it(null) } }
    }
}

/** "—" with the [reason]: no reading, or not loaded; never 0. */
@Composable
private fun TileRowScope.NoValueTile(tile: SumTile, reason: String, clickable: Boolean) {
    val label = stringResource(tile.label)
    MetricTile(
        topic = tile.topic,
        glyph = tile.glyph,
        label = label,
        value = stringResource(R.string.today_value_missing),
        unit = null,
        spoken = spokenParts(label, reason),
        onClick = tile.opens(clickable),
        muted = true,
        tone = tile.tone(),
    ) { StatusLine(reason) }
}

/**
 * The values of a tile: what it shows ([value] with [unit], [lines]) and what TalkBack reads, with
 * [spokenLines] where the lines have other words for it.
 */
private class TileText(
    val value: String,
    val unit: String?,
    val lines: List<String>,
    val spokenValue: String,
    val spokenHighLow: String?,
    val spokenLines: List<String> = lines,
)

@Composable
private fun TileRowScope.ValueTile(
    tile: SumTile,
    text: TileText,
    bars: List<Double?>,
    clickable: Boolean,
) {
    val label = stringResource(tile.label)
    // With very large text a line holds one item: the unit then starts the lines under the number.
    val unitBelow = text.unit?.takeIf { oneItemPerLine }
    MetricTile(
        topic = tile.topic,
        glyph = tile.glyph,
        label = label,
        value = text.value,
        unit = text.unit.takeIf { unitBelow == null },
        spoken = spokenList(
            listOf(label, text.spokenValue) + text.spokenLines +
                listOfNotNull(text.spokenHighLow),
        ),
        onClick = tile.opens(clickable),
        tone = tile.tone(),
        footer = { TileBars(bars, SaltboardTheme.topics.of(tile.topic).accent) },
    ) {
        (listOfNotNull(unitBelow) + text.lines).forEach { StatusLine(it) }
    }
}

/** The total holds a today that its average leaves out, so the tile says so. */
private fun includesToday(summary: TrendsSummary, sum: SumStats): Boolean =
    sum.headline?.soFar == false && summary.todayIndex()?.let { sum.perDay[it] } != null

@Composable
private fun TileRowScope.OnFootTile(summary: TrendsSummary, clickable: Boolean) {
    val distance = summary.distance
    val total = distance.total
    if (total == null) {
        NoValueTile(SumTile.OnFoot, noReadingsText(summary.period), clickable)
        return
    }
    val units = LocalUnitSystem.current
    val measure = Format.longDistanceMeasure(total, units)
    val headline = distance.headline
    ValueTile(
        SumTile.OnFoot,
        TileText(
            value = measure.number,
            unit = measure.unit.symbol,
            lines = listOfNotNull(
                stringResource(R.string.trends_today_included)
                    .takeIf { includesToday(summary, distance) },
                headline?.let {
                    if (it.soFar) {
                        stringResource(R.string.trends_today_so_far)
                    } else {
                        stringResource(
                            R.string.trends_per_day_value,
                            unbroken(Format.longDistanceMeasure(it.value, units).text),
                        )
                    }
                },
            ),
            spokenValue = spokenMeasure(measure),
            spokenHighLow = spokenHighLow(summary.days, distance.perDay) {
                spokenMeasure(Format.longDistanceMeasure(it, units))
            },
        ),
        bars = slots(summary, distance.perDay, averaged = true),
        clickable = clickable,
    )
}

@Composable
private fun TileRowScope.ActiveKcalTile(summary: TrendsSummary, clickable: Boolean) {
    val kcal = summary.activeKcal
    val headline = kcal.headline
    if (headline == null) {
        NoValueTile(SumTile.ActiveKcal, noReadingsText(summary.period), clickable)
        return
    }
    val number = Format.integer(headline.value)
    val soFar = stringResource(R.string.trends_today_so_far)
    ValueTile(
        SumTile.ActiveKcal,
        TileText(
            value = number,
            unit = if (headline.soFar) null else stringResource(R.string.me_a_day),
            lines = listOf(
                if (headline.soFar) {
                    soFar
                } else {
                    stringResource(
                        if (includesToday(summary, kcal)) {
                            R.string.trends_total_so_far
                        } else {
                            R.string.trends_total_value
                        },
                        Format.integer(kcal.total),
                    )
                },
            ),
            spokenValue = if (headline.soFar) {
                number
            } else {
                stringResource(R.string.trends_per_day_value, number)
            },
            spokenHighLow = spokenHighLow(summary.days, kcal.perDay) { Format.integer(it) },
        ),
        bars = slots(summary, kcal.perDay, averaged = true),
        clickable = clickable,
    )
}

/** A week's minutes of the 150 of the WHO (Garmin's goal), or a month's average week. */
@Composable
private fun TileRowScope.IntensityTile(summary: TrendsSummary, clickable: Boolean) {
    val intensity = summary.intensity
    val minutes = intensity.perWeek?.takeIf { !it.soFar }?.value ?: intensity.total
    if (minutes == null) {
        NoValueTile(SumTile.Intensity, noReadingsText(summary.period), clickable)
        return
    }
    val highLow = spokenHighLow(summary.days, intensity.perDay) { Format.integer(it) }
    ValueTile(
        SumTile.Intensity,
        if (summary.period == TrendsPeriod.Week) {
            weekMinutes(minutes, intensity, highLow)
        } else {
            monthMinutes(minutes, intensity, highLow)
        },
        bars = slots(summary, intensity.perDay, averaged = false),
        clickable = clickable,
    )
}

/** "123 of 150", "active minutes" or "Goal met", and "Vigorous 34 min ×2" where it is known. */
@Composable
private fun weekMinutes(minutes: Double, intensity: IntensityStats, highLow: String?): TileText {
    val number = Format.integer(minutes)
    val goal = Format.integer(intensity.weeklyGoal)
    val met = minutes >= intensity.weeklyGoal
    val status = stringResource(
        if (met) R.string.today_goal_met_short else R.string.trends_active_minutes,
    )
    return TileText(
        value = number,
        unit = stringResource(R.string.today_intensity_of_goal, goal),
        lines = listOfNotNull(status, intensity.vigorous?.let { vigorousMinutesText(it) }),
        spokenValue = stringResource(R.string.today_a11y_of_goal, number, goal),
        spokenHighLow = highLow,
        spokenLines = listOfNotNull(status, intensity.vigorous?.let { spokenVigorousMinutes(it) }),
    )
}

/** "355 a week", "Goal of 150 met"; in the first days the minutes so far, which are no week yet. */
@Composable
private fun monthMinutes(minutes: Double, intensity: IntensityStats, highLow: String?): TileText {
    val number = Format.integer(minutes)
    val goal = Format.integer(intensity.weeklyGoal)
    if (intensity.perWeek?.soFar != false) {
        return TileText(
            value = number,
            unit = null,
            lines = listOf(stringResource(R.string.trends_active_minutes_so_far)),
            spokenValue = number,
            spokenHighLow = highLow,
        )
    }
    val unit = stringResource(R.string.trends_a_week)
    val met = minutes >= intensity.weeklyGoal
    return TileText(
        value = number,
        unit = unit,
        lines = listOf(
            stringResource(if (met) R.string.today_goal_met else R.string.trends_of_goal, goal),
        ),
        spokenValue = stringResource(R.string.trends_per_week_value, number),
        spokenHighLow = highLow,
    )
}

/** The recorded time with the number of recorded activities; opens their list. */
@Composable
private fun TileRowScope.ActivityTimeTile(summary: TrendsSummary, clickable: Boolean) {
    val tile = SumTile.ActivityTime
    val stats = summary.activities
    val tone = tile.tone()
    val label = stringResource(tile.label)
    val count = pluralStringResource(R.plurals.trends_activity_count, stats.count, stats.count)
    TopicTile(
        topic = tile.topic,
        glyph = tile.glyph,
        label = label,
        spoken = spokenList(
            listOfNotNull(
                label,
                spokenActivityDuration(stats.totalSeconds),
                count,
                spokenHighLow(summary.days, stats.secondsPerDay) { spokenActivityDuration(it) },
            ),
        ),
        onClick = tile.opens(clickable),
        tone = tone,
        footer = {
            TileBars(
                slots(summary, stats.secondsPerDay, averaged = false),
                SaltboardTheme.topics.of(tile.topic).accent,
            )
        },
        clickLabel = R.string.activities_show,
    ) {
        val style = MaterialTheme.typography.displaySmall.metricNumber()
        AutoSizeNumber(
            durationText(
                MetricChange.fullMinutes(stats.totalSeconds),
                style,
                MaterialTheme.typography.bodyLarge,
            ),
            style = style.copy(color = tone.content),
        )
        StatusLine(count)
    }
}

/** The small bars along the bottom of a tile; the tile says their highest and lowest in words. */
@Composable
private fun TileBars(values: List<Double?>, color: Color) = SmallBars(
    values,
    color,
    Modifier
        .padding(horizontal = SaltboardSpacing.s)
        .padding(top = SaltboardSpacing.xxs, bottom = SaltboardSpacing.s)
        .height(BARS_HEIGHT),
)

/**
 * The bars of a tile: the days of a week, or the calendar weeks of a month, each its own slot, also
 * the ones without a value. A week of the month is the average of its days ([averaged]), as the
 * first and the last one are short, or the sum of what was done in it.
 */
internal fun slots(
    summary: TrendsSummary,
    perDay: List<Double?>,
    averaged: Boolean,
): List<Double?> {
    if (summary.period == TrendsPeriod.Week) return perDay
    val weeks = summary.days.indices.groupBy { DateRange.isoWeek(summary.days[it]).start }
    return weeks.values.map { days ->
        val known = days.map { perDay[it] }
        if (averaged) {
            // An unfinished today pulls an average down; where it is alone it is all there is.
            val completed = days.filter { summary.days[it].isBefore(summary.today) }
            TrendMath.mean(completed.map { perDay[it] }) ?: TrendMath.mean(known)
        } else {
            TrendMath.sum(known)
        }
    }
}

private val BARS_HEIGHT = 28.dp
