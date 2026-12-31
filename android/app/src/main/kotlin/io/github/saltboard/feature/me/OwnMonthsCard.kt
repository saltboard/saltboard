// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.me

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import io.github.saltboard.R
import io.github.saltboard.core.ui.Bidi
import io.github.saltboard.core.ui.CompactLayout
import io.github.saltboard.core.ui.DateSkeleton
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalAppClock
import io.github.saltboard.core.ui.LocalUnitSystem
import io.github.saltboard.core.ui.art.MetricGlyph
import io.github.saltboard.core.ui.chart.DotPlot
import io.github.saltboard.core.ui.chart.DotPlotColors
import io.github.saltboard.core.ui.chart.DotPlotData
import io.github.saltboard.core.ui.chart.niceTicks
import io.github.saltboard.core.ui.components.CardHeader
import io.github.saltboard.core.ui.components.CardSkeleton
import io.github.saltboard.core.ui.components.ConnectedChoiceRow
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.components.TopicBadgeLargeSize
import io.github.saltboard.core.ui.components.WholeWordsText
import io.github.saltboard.core.ui.currentFontScale
import io.github.saltboard.core.ui.loadingText
import io.github.saltboard.core.ui.spokenList
import io.github.saltboard.core.ui.spokenMeasure
import io.github.saltboard.core.ui.startCased
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.Topic
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.core.ui.windowWidthDp
import java.time.LocalDate
import java.time.format.TextStyle
import kotlin.math.ceil
import kotlin.math.floor

/*
 * "You among your own months" (docs/ux-me.md section 6): one dot per completed month, the last one
 * named, and a switch of what is compared.
 */

/**
 * What the card says and draws of one series: the sentence, a label per dot, shown and [spoken],
 * and the dots of [data], counted in [unit].
 */
private class MonthTexts(
    val sentence: String,
    val labels: List<String>,
    val spoken: List<String>,
    val unit: String,
    val data: DotPlotData,
)

/**
 * Always in the colour of activity, whichever metric is chosen: the card is about moving, and one
 * that changed its colour would look like another card. What is chosen lasts while the screen does.
 *
 * Every text that changes with the choice keeps the room of the longest one, so the card has one
 * height. TalkBack stops on the sentence with the dots, where two actions step through the months,
 * then on each choice.
 */
@Composable
internal fun OwnMonthsCard(ownMonths: OwnMonths, modifier: Modifier = Modifier) {
    val units = LocalUnitSystem.current
    val months = remember(ownMonths, units) { ownMonths.shownIn(units) }
    val activity = SaltboardTheme.topics.of(Topic.Activity)
    val tone = activity.block
    var choice by rememberSaveable { mutableStateOf(MonthMetric.Steps) }
    val series = months.series.firstOrNull { it.metric == choice } ?: months.series.first()
    val metric = series.metric
    val texts = months.series.associate { it.metric to monthTexts(it) }
    SaltboardCard(modifier, tone = tone) {
        Column(Modifier.padding(horizontal = SaltboardSpacing.m, vertical = SaltboardSpacing.s)) {
            MonthDots(series, texts, DotPlotColors(activity.accent, tone.content))
            if (months.series.size > 1) {
                Box(Modifier.padding(top = SaltboardSpacing.s)) {
                    ConnectedChoiceRow(
                        options = months.series.map { it.metric },
                        selected = metric,
                        label = { stringResource(it.nameRes) },
                        onSelect = { choice = it },
                        maxLines = 1,
                        wraps = true,
                        colors = ToggleButtonDefaults.colors(
                            containerColor = lerp(tone.container, tone.content, CHOICE_STRENGTH),
                            contentColor = tone.content,
                            checkedContainerColor = activity.accent,
                            checkedContentColor = activity.onAccent,
                        ),
                    )
                }
            }
        }
    }
}

/** The title, the sentence, the dots and their axis: one stop of TalkBack. */
@Composable
private fun MonthDots(
    series: MonthSeries,
    texts: Map<MonthMetric, MonthTexts>,
    colors: DotPlotColors,
) {
    val metric = series.metric
    val shown = texts.getValue(metric)
    val marked = series.dots.lastIndex
    var selected by rememberSaveable(metric, series.dots.size) { mutableIntStateOf(marked) }
    val title = stringResource(R.string.me_months_title)
    val secondary = SaltboardTheme.topics.of(Topic.Activity).block.secondaryContent
    val description = spokenList(listOf(title, shown.sentence))
    val previous = stringResource(R.string.me_months_previous)
    val next = stringResource(R.string.me_months_next)
    fun step(delta: Int): Boolean {
        val to = selected + delta
        if (to !in series.dots.indices) return false
        selected = to
        return true
    }
    Column(
        Modifier.clearAndSetSemantics {
            heading()
            contentDescription = description
            stateDescription = shown.spoken[selected]
            customActions = listOf(
                CustomAccessibilityAction(previous) { step(-1) },
                CustomAccessibilityAction(next) { step(1) },
            )
        },
    ) {
        CardHeader(
            topic = Topic.Activity,
            glyph = MetricGlyph.Steps,
            title = title,
            titleBelow = CompactLayout.oneItemPerLine(windowWidthDp(), currentFontScale()),
            chevron = false,
            chevronTint = secondary,
            badgeSize = TopicBadgeLargeSize,
            titleStyle = MaterialTheme.typography.titleMedium,
        )
        OneRoomForAll(texts, metric, Modifier.padding(vertical = SaltboardSpacing.xs)) {
            WholeWordsText(it.sentence, MaterialTheme.typography.titleLarge)
        }
        DotPlot(
            data = shown.data,
            selected = selected,
            labels = shown.labels,
            colors = colors,
            onSelect = { selected = it },
        )
        OneRoomForAll(texts, metric) { Axis(it) }
        WholeWordsText(
            stringResource(R.string.me_months_dots),
            MaterialTheme.typography.bodyMedium,
            Modifier.padding(top = SaltboardSpacing.xs),
            color = secondary,
        )
    }
}

/** The two ends of the axis and what it counts, between them or, with large text, under them. */
@Composable
private fun Axis(texts: MonthTexts) {
    val style = MaterialTheme.typography.labelMedium.tabularNumbers()
    val below = CompactLayout.tileForm(windowWidthDp(), currentFontScale()).ownRow
    Column(Modifier.fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(Format.integer(texts.data.range.start), style = style)
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                if (!below) WholeWordsText(texts.unit, style.copy(textAlign = TextAlign.Center))
            }
            Text(Format.integer(texts.data.range.endInclusive), style = style)
        }
        if (below) {
            WholeWordsText(
                texts.unit,
                style.copy(textAlign = TextAlign.Center),
                Modifier.fillMaxWidth(),
            )
        }
    }
}

/** [content] of the [shown] one of [texts], in the room that the largest of them needs. */
@Composable
private fun OneRoomForAll(
    texts: Map<MonthMetric, MonthTexts>,
    shown: MonthMetric,
    modifier: Modifier = Modifier,
    content: @Composable (MonthTexts) -> Unit,
) = Box(modifier.fillMaxWidth()) {
    texts.forEach { (metric, text) ->
        Box(if (metric == shown) Modifier else Modifier.drawWithContent {}) { content(text) }
    }
}

private val MonthMetric.nameRes: Int
    @StringRes get() = when (this) {
        MonthMetric.Steps -> R.string.metric_steps
        MonthMetric.Floors -> R.string.me_months_floors
        MonthMetric.Running -> R.string.fitness_running
        MonthMetric.Intensity -> R.string.today_intensity_title
    }

/** The sentence of each case, whole in every language: never put together from pieces. */
private val MonthSeries.sentenceRes: Int
    @PluralsRes get() = when (rank.kind) {
        MonthRank.Kind.Highest -> when (metric) {
            MonthMetric.Steps -> R.plurals.me_months_steps_highest
            MonthMetric.Floors -> R.plurals.me_months_floors_highest
            MonthMetric.Running -> R.plurals.me_months_running_highest
            MonthMetric.Intensity -> R.plurals.me_months_intensity_highest
        }

        MonthRank.Kind.Lowest -> when (metric) {
            MonthMetric.Steps -> R.plurals.me_months_steps_lowest
            MonthMetric.Floors -> R.plurals.me_months_floors_lowest
            MonthMetric.Running -> R.plurals.me_months_running_lowest
            MonthMetric.Intensity -> R.plurals.me_months_intensity_lowest
        }

        MonthRank.Kind.Higher -> when (metric) {
            MonthMetric.Steps -> R.plurals.me_months_steps_higher
            MonthMetric.Floors -> R.plurals.me_months_floors_higher
            MonthMetric.Running -> R.plurals.me_months_running_higher
            MonthMetric.Intensity -> R.plurals.me_months_intensity_higher
        }

        MonthRank.Kind.Lower -> when (metric) {
            MonthMetric.Steps -> R.plurals.me_months_steps_lower
            MonthMetric.Floors -> R.plurals.me_months_floors_lower
            MonthMetric.Running -> R.plurals.me_months_running_lower
            MonthMetric.Intensity -> R.plurals.me_months_intensity_lower
        }

        MonthRank.Kind.Equal -> R.plurals.me_months_equal
    }

/** "November: more steps than in 26 of the 35 months before". */
@Composable
internal fun monthSentence(series: MonthSeries): String {
    val month = monthName(series.marked.month)
    val rank = series.rank
    val of = Format.integer(rank.of)
    val counted = rank.kind == MonthRank.Kind.Higher || rank.kind == MonthRank.Kind.Lower
    return if (counted) {
        val count = Format.integer(rank.count)
        pluralStringResource(series.sentenceRes, rank.of, month, count, of)
    } else {
        pluralStringResource(series.sentenceRes, rank.of, month, of)
    }
}

/**
 * "November": alone and at the start of a line, so in the form and with the letter it has there.
 */
private fun monthName(month: LocalDate): String =
    startCased(Format.monthName(month.month, TextStyle.FULL_STANDALONE))

@Composable
private fun monthTexts(series: MonthSeries): MonthTexts {
    val metric = series.metric
    val units = LocalUnitSystem.current
    val data = remember(series, units) {
        val values = series.dots.map {
            if (metric == MonthMetric.Running) units.distance(it.value) else it.value
        }
        DotPlotData(values, axisRange(values), marked = values.lastIndex)
    }
    val names = series.dots.map { dot ->
        if (dot == series.marked) {
            monthName(dot.month)
        } else {
            startCased(Format.date(dot.month, DateSkeleton.MONTH_YEAR))
        }
    }
    return MonthTexts(
        sentence = monthSentence(series),
        labels = series.dots.zip(names) { dot, name ->
            stringResource(R.string.label_value, name, monthNumber(metric, dot.value))
        },
        spoken = series.dots.zip(names) { dot, name ->
            spokenList(listOf(name, spokenMonthValue(metric, dot.value)))
        },
        unit = stringResource(metric.unitRes, units.distanceUnit.symbol),
        data = data,
    )
}

private val MonthMetric.unitRes: Int
    @StringRes get() = when (this) {
        MonthMetric.Steps -> R.string.me_months_unit_steps
        MonthMetric.Floors -> R.string.me_months_unit_floors
        MonthMetric.Running -> R.string.me_months_unit_distance
        MonthMetric.Intensity -> R.string.me_months_unit_intensity
    }

/** [value] as its dot's label writes it, the distance with its unit. */
@Composable
private fun monthNumber(metric: MonthMetric, value: Double): String = when (metric) {
    MonthMetric.Steps, MonthMetric.Intensity -> Format.integer(value)

    MonthMetric.Floors -> Format.decimal(value)

    MonthMetric.Running ->
        Bidi.inSentence(Format.longDistanceMeasure(value, LocalUnitSystem.current).text)
}

/**
 * "9,803 steps a day" for TalkBack, a phrase of the language; the distance with its unit in words.
 */
@Composable
private fun spokenMonthValue(metric: MonthMetric, value: Double): String = when (metric) {
    MonthMetric.Steps ->
        stringResource(R.string.me_months_spoken_steps, monthNumber(metric, value))

    MonthMetric.Floors ->
        stringResource(R.string.me_months_spoken_floors, monthNumber(metric, value))

    MonthMetric.Running -> stringResource(
        R.string.me_months_spoken_distance,
        spokenMeasure(Format.longDistanceMeasure(value, LocalUnitSystem.current)),
    )

    MonthMetric.Intensity ->
        stringResource(R.string.me_months_spoken_intensity, monthNumber(metric, value))
}

/** Whole, clean ends around [values], never below zero. */
internal fun axisRange(values: List<Double>): ClosedFloatingPointRange<Double> {
    val ends = niceTicks(values.min(), values.max(), count = 2)
    val low = floor(ends.first()).coerceAtLeast(0.0)
    val high = ceil(ends.last())
    return low..maxOf(high, low + 1)
}

/** [OwnMonthsCard] while the months load, in the size of a usual one. */
@Composable
internal fun OwnMonthsSkeleton(modifier: Modifier = Modifier) {
    val first = LocalAppClock.current.today().withDayOfMonth(1)
        .minusMonths(OwnMonthsBuilder.MIN_MONTHS.toLong())
    val usual = remember(first) {
        OwnMonths(
            MonthMetric.entries.map { metric ->
                val dots = List(OwnMonthsBuilder.MIN_MONTHS) { i ->
                    MonthDot(first.plusMonths(i.toLong()), 100.0 + i)
                }
                MonthSeries(metric, dots)
            },
        )
    }
    CardSkeleton(
        label = loadingText(stringResource(R.string.me_months_title)),
        tone = SaltboardTheme.topics.of(Topic.Activity).block,
        modifier = modifier,
        lines = 4,
    ) {
        OwnMonthsCard(usual)
    }
}

/** How far a choice that is not made goes from the card's colour to its text. */
private const val CHOICE_STRENGTH = 0.1f
