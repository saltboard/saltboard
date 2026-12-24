// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.FreshnessLabel
import io.github.saltboard.core.ui.art.MetricGlyph
import io.github.saltboard.core.ui.chart.DayCurve
import io.github.saltboard.core.ui.chart.DayCurveColors
import io.github.saltboard.core.ui.chart.DayMark
import io.github.saltboard.core.ui.chart.DayPoint
import io.github.saltboard.core.ui.chart.SaltboardStackSegment
import io.github.saltboard.core.ui.chart.SaltboardStackedBar
import io.github.saltboard.core.ui.chart.SegmentFill
import io.github.saltboard.core.ui.chart.SegmentSwatch
import io.github.saltboard.core.ui.components.AutoSizeNumber
import io.github.saltboard.core.ui.components.CardSkeleton
import io.github.saltboard.core.ui.components.GoalBar
import io.github.saltboard.core.ui.components.MetricTile
import io.github.saltboard.core.ui.components.MetricTilePair
import io.github.saltboard.core.ui.components.StatusLine
import io.github.saltboard.core.ui.components.TileRowScope
import io.github.saltboard.core.ui.components.TopicTile
import io.github.saltboard.core.ui.components.WavyGoalBar
import io.github.saltboard.core.ui.components.numberWithUnit
import io.github.saltboard.core.ui.currentFontScale
import io.github.saltboard.core.ui.is24HourClock
import io.github.saltboard.core.ui.loadingText
import io.github.saltboard.core.ui.spokenList
import io.github.saltboard.core.ui.spokenParts
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.Topic
import io.github.saltboard.core.ui.theme.metricNumber
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.data.model.TodayCard
import java.time.LocalTime

/*
 * The two rows of two tiles on Today (docs/ux-home.md sections 5.3 and 5.7): Body Battery and
 * intensity, and further down what Body Battery changed and how the day's stress splits.
 */

/** The day a pair of tiles belongs to. */
@Immutable
internal data class PairDay(val isToday: Boolean, val now: LocalTime)

/**
 * Body Battery now, on the blue block, with the day's curve along its bottom edge, and the intensity
 * minutes of the week against the goal, in the order of [cards]; one of them alone is a card as wide
 * as the page. Each tile loads on its own ([loading]).
 */
@Composable
internal fun EnergyAndIntensityRow(
    bodyBattery: BodyBatteryModel,
    intensity: IntensityModel,
    day: PairDay,
    missing: MissingReason,
    onOpen: (DetailMetric) -> Unit,
    modifier: Modifier = Modifier,
    loading: Set<DayTile> = emptySet(),
    cards: List<TodayCard> = listOf(TodayCard.BodyBattery, TodayCard.Intensity),
) {
    val energy = stringResource(R.string.today_body_battery_title)
    val active = stringResource(R.string.today_intensity_title)
    val alone = cards.size == 1
    val labels = cards.map { if (it == TodayCard.BodyBattery) energy else active }
    MetricTilePair(labels, modifier) {
        cards.forEach { card ->
            when {
                card == TodayCard.BodyBattery && DayTile.BodyBattery in loading -> {
                    val tone = SaltboardTheme.topics.of(Topic.Energy).block
                    CardSkeleton(loadingText(energy), tone) {
                        BodyBatteryTile(UsualBodyBattery, day, missing, alone, onClick = null)
                    }
                }

                card == TodayCard.BodyBattery -> BodyBatteryTile(bodyBattery, day, missing, alone) {
                    onOpen(DetailMetric.BodyBattery)
                }

                DayTile.Intensity in loading ->
                    CardSkeleton(loadingText(active), SaltboardTheme.topics.neutral) {
                        IntensityTile(UsualIntensity, day.isToday, missing, onClick = null)
                    }

                else -> IntensityTile(intensity, day.isToday, missing) {
                    onOpen(DetailMetric.Intensity)
                }
            }
        }
    }
}

@Composable
private fun TileRowScope.BodyBatteryTile(
    model: BodyBatteryModel,
    day: PairDay,
    missing: MissingReason,
    alone: Boolean,
    onClick: (() -> Unit)?,
) {
    val label = stringResource(R.string.today_body_battery_title)
    val scale = stringResource(R.string.today_bb_scale, Format.integer(SCALE_MAX))
    val level = model.level?.let { Format.integer(it) }
    val time = if (level != null) levelTime(model.levelAt, day) else null
    val reason = reasonText(missing)
    MetricTile(
        topic = Topic.Energy,
        glyph = MetricGlyph.BodyBattery,
        label = label,
        value = level ?: stringResource(R.string.today_value_missing),
        unit = time.takeUnless { oneItemPerLine },
        spoken = if (level != null) {
            spokenParts(label, level, time, scale, spokenHighLow(model.high, model.low))
        } else {
            spokenParts(label, spokenReasonText(missing))
        },
        onClick = onClick,
        muted = level == null,
        tone = SaltboardTheme.topics.of(Topic.Energy).block,
        footer = if (level != null && model.curve.size >= 2) {
            { BodyBatteryCurve(model, if (alone) WIDE_CURVE_HEIGHT else CURVE_HEIGHT) }
        } else {
            null
        },
    ) {
        if (level == null) {
            StatusLine(reason)
        } else {
            if (oneItemPerLine && time != null) StatusLine(time)
            StatusLine(scale)
        }
    }
}

/**
 * When the level was measured, at [hours] since midnight: "now" while it is fresh
 * ([FreshnessLabel.OLD_DATA_MINUTES]), else its time; "end of day" on a day that is over. Null when
 * Garmin does not say, as an undated level must not read as the present one.
 */
@Composable
private fun levelTime(hours: Double?, day: PairDay): String? {
    if (!day.isToday && (hours == null || hours >= DAY_END_HOURS)) {
        return stringResource(R.string.today_end_of_day)
    }
    if (hours == null) return null
    val age = day.now.toSecondOfDay() / SECONDS_PER_HOUR - hours
    if (day.isToday && age * MINUTES_PER_HOUR <= FreshnessLabel.OLD_DATA_MINUTES) {
        return stringResource(R.string.today_now)
    }
    return stringResource(R.string.today_at_time, Format.hourOfDay(hours, is24HourClock()))
}

/** The day's curve with its highest and lowest value, as wide as the tile. */
@Composable
private fun BodyBatteryCurve(model: BodyBatteryModel, height: Dp) {
    val energy = SaltboardTheme.topics.of(Topic.Energy)
    fun mark(value: Int?, at: Double?): DayMark? {
        val point = model.curve.firstOrNull { it.hours == at } ?: return null
        return value?.let { DayMark(point, Format.integer(it)) }
    }
    DayCurve(
        points = model.curve,
        marks = listOfNotNull(mark(model.high, model.highAt), mark(model.low, model.lowAt)),
        colors = DayCurveColors(
            line = energy.accent,
            fill = lerp(energy.block.container, energy.accent, CURVE_STRENGTH),
            ink = energy.block.content,
        ),
        modifier = Modifier
            .padding(top = SaltboardSpacing.xxs)
            .height((height * currentFontScale()).coerceIn(height, height + 30.dp)),
    )
}

@Composable
private fun TileRowScope.IntensityTile(
    model: IntensityModel,
    isToday: Boolean,
    missing: MissingReason,
    onClick: (() -> Unit)?,
) {
    val label = stringResource(R.string.today_intensity_title)
    val period = stringResource(
        when {
            !model.isWeekly -> R.string.today_intensity_day
            isToday -> R.string.today_intensity_this_week
            else -> R.string.today_intensity_that_week
        },
    )
    val met = if (model.goalMet) stringResource(R.string.today_goal_met_short) else null
    val minutes = model.minutes?.let { Format.integer(it) }
    val goal = Format.integer(model.goal)
    val reason = reasonText(missing)
    val card = SaltboardTheme.topics.neutral.container
    val accent = SaltboardTheme.topics.of(Topic.Fitness).accent
    MetricTile(
        topic = Topic.Fitness,
        glyph = MetricGlyph.Intensity,
        label = label,
        value = minutes ?: stringResource(R.string.today_value_missing),
        unit = minutes?.let { stringResource(R.string.today_intensity_of_goal, goal) },
        spoken = if (minutes == null) {
            spokenParts(label, spokenReasonText(missing))
        } else {
            val ofGoal = stringResource(R.string.today_a11y_of_goal, minutes, goal)
            spokenParts(label, ofGoal, period, met)
        },
        onClick = onClick,
        muted = minutes == null,
        footer = if (model.minutes != null) {
            {
                WavyGoalBar(
                    progress = (model.minutes.toFloat() / model.goal).coerceIn(0f, 1f),
                    color = accent,
                    trackColor = lerp(card, accent, TRACK_STRENGTH),
                    modifier = Modifier.padding(
                        start = sidePadding,
                        end = sidePadding,
                        bottom = SaltboardSpacing.m,
                    ),
                )
            }
        } else {
            null
        },
    ) {
        if (minutes == null) {
            StatusLine(reason)
        } else {
            StatusLine(period)
            if (met != null) StatusLine(met)
        }
    }
}

/**
 * What Body Battery gained and lost over the day with its highest and lowest value, and the day's
 * stress in shares. A device that measures only one of the two gives that one the whole width.
 */
@Composable
internal fun ChangeAndStressRow(
    model: BodyBatteryStressModel,
    isToday: Boolean,
    onOpen: ((DetailMetric) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val energy = stringResource(R.string.today_body_battery_title)
    val stress = stringResource(R.string.today_vitals_stress)
    val split = model.stress?.split
    val labels = listOfNotNull(
        energy.takeIf { model.bodyBattery != null },
        stress.takeIf { split != null },
    )
    MetricTilePair(labels, modifier) {
        model.bodyBattery?.let { change ->
            ChangeTile(change, isToday, onOpen?.let { open -> { open(DetailMetric.BodyBattery) } })
        }
        if (split != null) {
            StressSplitTile(split, isToday, onOpen?.let { open -> { open(DetailMetric.Stress) } })
        }
    }
}

/** The row while its parts load, in its size. */
@Composable
internal fun ChangeAndStressSkeleton(isToday: Boolean, modifier: Modifier = Modifier) {
    val energy = stringResource(R.string.today_body_battery_title)
    val stress = stringResource(R.string.today_vitals_stress)
    val tone = SaltboardTheme.topics.neutral
    MetricTilePair(listOf(energy, stress), modifier) {
        CardSkeleton(loadingText(energy), tone, lines = 3) {
            ChangeTile(UsualBodyBattery, isToday, onClick = null)
        }
        CardSkeleton(loadingText(stress), tone, lines = 3) {
            StressSplitTile(UsualSplit, isToday, onClick = null)
        }
    }
}

@Composable
private fun TileRowScope.ChangeTile(
    model: BodyBatteryModel,
    isToday: Boolean,
    onClick: (() -> Unit)?,
) {
    val label = stringResource(R.string.today_body_battery_title)
    val period = stringResource(
        if (isToday) R.string.today_bb_change_today else R.string.today_bb_change_day,
    )
    val charged = stringResource(R.string.today_bb_charged)
    val drained = stringResource(R.string.today_bb_drained)
    val range = rangeLines(model)
    val largest = maxOf(model.charged ?: 0, model.drained ?: 0, 1)
    TopicTile(
        topic = Topic.Energy,
        glyph = MetricGlyph.BodyBattery,
        label = label,
        spoken = spokenList(
            listOfNotNull(
                label,
                period,
                model.charged?.let { "$charged ${Format.integer(it)}" },
                model.drained?.let { "$drained ${Format.integer(it)}" },
            ) + range,
        ),
        onClick = onClick,
    ) {
        StatusLine(period)
        model.charged?.let {
            val color = SaltboardTheme.topics.of(Topic.Energy).accent
            ChangeBar("+${Format.integer(it)}", charged, it.toFloat() / largest, color)
        }
        model.drained?.let {
            val color = SaltboardTheme.topics.data.stressRest
            ChangeBar("−${Format.integer(it)}", drained, it.toFloat() / largest, color)
        }
        range.forEach { StatusLine(it, Modifier.padding(top = SaltboardSpacing.xxs)) }
    }
}

/** `+60 Charged` over its bar; the longer of the two bars is full. */
@Composable
private fun ChangeBar(number: String, word: String, share: Float, color: Color) {
    val tone = SaltboardTheme.topics.neutral
    val style = MaterialTheme.typography.headlineMedium.metricNumber()
    Column(Modifier.padding(top = SaltboardSpacing.xxs)) {
        AutoSizeNumber(
            numberWithUnit(
                number,
                word,
                style,
                unitStyle = MaterialTheme.typography.bodyMedium,
                unitColor = tone.secondaryContent,
            ),
            style = style,
        )
        GoalBar(
            progress = { share },
            color = color,
            trackColor = lerp(tone.container, color, TRACK_STRENGTH / 2),
            height = 8.dp,
        )
    }
}

/** "High 80 at 6:06 AM" and "Low 20 at 11:36 AM"; without the times both on one line. */
@Composable
private fun rangeLines(model: BodyBatteryModel): List<String> {
    val high = model.high?.let { Format.integer(it) } ?: return emptyList()
    val low = model.low?.let { Format.integer(it) } ?: return emptyList()
    if (model.highAt == null || model.lowAt == null) {
        return listOf(stringResource(R.string.today_bb_high_low, high, low))
    }
    val is24Hour = is24HourClock()
    val highTime = Format.hourOfDay(model.highAt, is24Hour)
    val lowTime = Format.hourOfDay(model.lowAt, is24Hour)
    return listOf(
        stringResource(R.string.today_bb_high_at, high, highTime),
        stringResource(R.string.today_bb_low_at, low, lowTime),
    )
}

/** The day's Body Battery range for screen readers, "highest 88, lowest 31"; null without both. */
@Composable
private fun spokenHighLow(high: Int?, low: Int?): String? = if (high != null && low != null) {
    stringResource(R.string.today_bb_high_low_spoken, Format.integer(high), Format.integer(low))
} else {
    null
}

/** One share of the day's stress: its name, colour and pattern. */
private class StressShare(val name: String, val color: Color, val fill: SegmentFill)

/** The five parts in the order of [StressTile.split], told apart by pattern as well as colour. */
@Composable
private fun stressShares(): List<StressShare> {
    val topics = SaltboardTheme.topics
    val solid = SegmentFill.Solid
    val quiet = topics.neutral.secondaryContent
    return listOf(
        StressShare(stringResource(R.string.today_stress_rest), topics.data.stressRest, solid),
        StressShare(
            stringResource(R.string.today_stress_low),
            topics.of(Topic.Energy).accent,
            solid,
        ),
        StressShare(
            stringResource(R.string.today_stress_medium),
            topics.of(Topic.Activity).accent,
            SegmentFill.Striped,
        ),
        StressShare(
            stringResource(R.string.today_stress_high),
            topics.of(Topic.Heart).accent,
            solid,
        ),
        StressShare(
            stringResource(R.string.today_stress_not_measured),
            quiet,
            SegmentFill.Outlined,
        ),
    )
}

@Composable
private fun TileRowScope.StressSplitTile(
    split: List<Int>,
    isToday: Boolean,
    onClick: (() -> Unit)?,
) {
    val label = stringResource(R.string.today_vitals_stress)
    val period = stringResource(
        if (isToday) R.string.today_stress_so_far else R.string.today_stress_day,
    )
    val shares = stressShares().zip(split).filter { (_, percent) -> percent > 0 }
    val lines = shares.map { (share, percent) ->
        share.name to stringResource(R.string.composition_percent_value, Format.integer(percent))
    }
    TopicTile(
        topic = Topic.Energy,
        glyph = MetricGlyph.Stress,
        label = label,
        spoken = spokenList(
            listOf(label, period) + lines.map { (name, percent) -> "$name $percent" },
        ),
        onClick = onClick,
    ) {
        StatusLine(period)
        SaltboardStackedBar(
            shares.map { (share, percent) ->
                SaltboardStackSegment(percent.toDouble(), share.color, fill = share.fill)
            },
            Modifier.padding(vertical = SaltboardSpacing.xs),
            height = 16.dp,
        )
        shares.zip(lines).forEach { (share, line) ->
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
            ) {
                SegmentSwatch(share.first.color, fill = share.first.fill)
                StatusLine(line.first, Modifier.weight(1f))
                Text(line.second, style = MaterialTheme.typography.bodyMedium.tabularNumbers())
            }
        }
    }
}

/** Usual values, for the size of the loading tiles. */
private val UsualBodyBattery = BodyBatteryModel(
    level = 50,
    levelAt = 12.0,
    high = 80,
    highAt = 6.0,
    low = 20,
    lowAt = 0.0,
    charged = 60,
    drained = 50,
    curve = listOf(DayPoint(0.0, 20.0), DayPoint(6.0, 80.0), DayPoint(12.0, 50.0)),
)
private val UsualIntensity = IntensityModel(minutes = 100, goal = 150, isWeekly = true)
private val UsualSplit = listOf(45, 30, 15, 5, 5)

/** Top of Garmin's Body Battery scale. */
private const val SCALE_MAX = 100

/** A last reading after this hour is the level at the end of the day. */
private const val DAY_END_HOURS = 23.5
private const val SECONDS_PER_HOUR = 3_600.0
private const val MINUTES_PER_HOUR = 60

/** The height of the day's curve in half of the width, and in a card as wide as the page. */
private val CURVE_HEIGHT = 42.dp
private val WIDE_CURVE_HEIGHT = 64.dp

/** How far the curve's fill goes from the card's colour to the accent. */
private const val CURVE_STRENGTH = 0.36f

/** How far the empty part of a bar goes from the card's colour to the accent. */
private const val TRACK_STRENGTH = 0.34f
