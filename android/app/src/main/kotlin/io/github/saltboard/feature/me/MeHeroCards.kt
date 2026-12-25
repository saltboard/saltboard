// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.me

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.metric.Vo2Estimate
import io.github.saltboard.core.metric.Vo2Medians
import io.github.saltboard.core.metric.Vo2Sport
import io.github.saltboard.core.metric.Vo2Trend
import io.github.saltboard.core.metric.Vo2Year
import io.github.saltboard.core.stats.Change
import io.github.saltboard.core.stats.Direction
import io.github.saltboard.core.stats.Tone
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.Bidi
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalAppClock
import io.github.saltboard.core.ui.art.MetricGlyph
import io.github.saltboard.core.ui.chart.ChartInk
import io.github.saltboard.core.ui.chart.SaltboardLineChart
import io.github.saltboard.core.ui.chart.SmallBars
import io.github.saltboard.core.ui.chart.dayX
import io.github.saltboard.core.ui.chart.levelTicks
import io.github.saltboard.core.ui.chart.monthStartLabels
import io.github.saltboard.core.ui.chart.yearLabels
import io.github.saltboard.core.ui.chart.yearLevels
import io.github.saltboard.core.ui.components.AutoSizeNumber
import io.github.saltboard.core.ui.components.CardSkeleton
import io.github.saltboard.core.ui.components.ChangeLine
import io.github.saltboard.core.ui.components.FitnessChange
import io.github.saltboard.core.ui.components.HeaderDetail
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.components.Vo2YearList
import io.github.saltboard.core.ui.components.WideCardHeader
import io.github.saltboard.core.ui.components.numberWithUnit
import io.github.saltboard.core.ui.components.saltboardButtonShapes
import io.github.saltboard.core.ui.components.viewTrendClickable
import io.github.saltboard.core.ui.components.vo2RecentChange
import io.github.saltboard.core.ui.components.vo2YearsChange
import io.github.saltboard.core.ui.components.vo2YearsText
import io.github.saltboard.core.ui.loadingText
import io.github.saltboard.core.ui.spokenList
import io.github.saltboard.core.ui.spokenVo2max
import io.github.saltboard.core.ui.theme.CardTone
import io.github.saltboard.core.ui.theme.SaltboardSizes
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.Topic
import io.github.saltboard.core.ui.theme.metricNumber
import java.time.LocalDate

/*
 * The strong card of Me (docs/ux-me.md section 3): VO2max, or the steps of the last full days while
 * there is no estimate.
 */

/**
 * VO2max: the number the watch shows, with its sport and day, what changed, and one dot per estimate
 * over the years with the typical value of each. The words are Garmin's or neutral: a change is a
 * number with an arrow, never good or bad. A tap opens the detail, over all years where the card
 * draws them; "Show earlier" goes there too, to load the years that are missing here.
 *
 * @param onOpen null = not tappable (the shape of the loading card).
 */
@Composable
internal fun Vo2Card(
    hero: Vo2Hero,
    today: LocalDate,
    onOpen: ((DetailMetric, DetailRange) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val tone = SaltboardTheme.topics.fitnessHero
    val title = stringResource(
        when (hero.latest.sport) {
            Vo2Sport.Running -> R.string.me_vo2_running
            Vo2Sport.Cycling -> R.string.me_vo2_cycling
        },
    )
    val number = Format.integer(hero.latest.rounded)
    val history = hero.history
    val changes = listOfNotNull(
        hero.recent?.let { vo2RecentChange(it) },
        history?.change?.let { vo2YearsChange(it) },
    )
    val years = history?.years?.takeIf { it.isNotEmpty() }?.let { vo2YearsText(it) }
    val spoken = spokenList(
        listOf(title, spokenVo2max(number), estimateLine(hero, today, long = true)) +
            changes.flatMap { listOfNotNull(it.spoken, it.detail) } + listOfNotNull(years),
    )
    val range = if (history == null) DetailRange.D90 else DetailRange.All
    val open = onOpen?.let { show -> { show(DetailMetric.Vo2Max, range) } }
    HeroCard(tone, spoken, open, modifier) {
        Column(Modifier.clearAndSetSemantics {}) {
            WideCardHeader(
                topic = Topic.Fitness,
                glyph = MetricGlyph.Vo2Max,
                title = title,
                tone = tone,
                detail = { HeaderDetail(estimateLine(hero, today)) },
                hero = true,
            )
            HeroNumber(number, stringResource(R.string.unit_vo2max), tone, muted = hero.stale)
            changes.forEach { ChangeText(it, tone) }
            history?.let { Vo2Chart(it, tone) }
        }
        if (history?.hasEarlier == true) {
            TextButton(
                onClick = { open?.invoke() },
                shapes = saltboardButtonShapes(),
                contentPadding = PaddingValues(horizontal = TEXT_BUTTON_PADDING),
                colors = ButtonDefaults.textButtonColors(contentColor = tone.content),
                // Its text starts where the texts above it do; the touch area reaches further out.
                modifier = Modifier.offset(x = -TEXT_BUTTON_PADDING)
                    .heightIn(min = SaltboardSizes.minTouchTarget),
            ) {
                Text(stringResource(R.string.fitness_vo2_show_earlier))
            }
        }
    }
}

/** "fitness estimate, Dec 21", or since when there has been none. [long] is TalkBack's form. */
@Composable
private fun estimateLine(hero: Vo2Hero, today: LocalDate, long: Boolean = false): String {
    val day = Format.shortDate(hero.latest.date, today, long = long)
    return stringResource(
        if (hero.stale) R.string.fitness_vo2_stale else R.string.me_vo2_estimate,
        if (long) day else Bidi.inSentence(day),
    )
}

/** A change with its arrow, and the values behind it. */
@Composable
private fun ChangeText(change: FitnessChange, tone: CardTone) {
    Column(Modifier.padding(top = SaltboardSpacing.xxs)) {
        ChangeLine(change.change, change.shown, color = tone.content)
        change.detail?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodyMedium,
                color = tone.secondaryContent,
            )
        }
    }
}

/**
 * The estimates of [history] as dots, the typical values of its years as lines, what is what, and the
 * values of the years. The lines are what counts, so they have the text colour and the many dots
 * the quieter one.
 */
@Composable
private fun Vo2Chart(history: Vo2Years, tone: CardTone) {
    val window = history.window
    val labels = remember(window, Format.locale()) {
        if (window.dayCount > MONTHS_UP_TO_DAYS) yearLabels(window) else monthStartLabels(window)
    }
    val ticks = remember(history) {
        val values = history.estimates.map { it.precise } + history.years.map { it.median }
        levelTicks(values, Vo2Trend.AXIS_SPAN)
    }
    SaltboardLineChart(
        x = history.estimates.map { dayX(window, it.date) },
        y = history.estimates.map { it.precise },
        modifier = Modifier.padding(top = SaltboardSpacing.s),
        height = VO2_CHART_HEIGHT,
        color = tone.quietMark,
        xRange = 0.0..dayX(window, window.endInclusive),
        xLabels = labels,
        // Any distance between two dots breaks the line: dots only.
        gapThreshold = 0.0,
        showPoints = true,
        yTicks = ticks,
        levels = yearLevels(history.years, window),
        ink = ChartInk.on(tone),
        scrub = false,
    )
    Text(
        stringResource(
            if (history.years.isEmpty()) R.string.me_vo2_dots else R.string.me_vo2_dots_and_lines,
        ),
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(top = SaltboardSpacing.xxs),
    )
    if (history.years.isNotEmpty()) {
        Vo2YearList(
            history.years,
            Modifier.padding(top = SaltboardSpacing.xs),
            quiet = tone.secondaryContent,
        )
    }
}

/** The steps a day of the last full days, while there is no VO2max yet. */
@Composable
internal fun StepsHeroCard(
    steps: DailyAverage,
    onOpen: ((DetailMetric, DetailRange) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val tone = SaltboardTheme.topics.hero
    val title = stringResource(R.string.today_steps_title)
    val number = Format.integer(steps.mean)
    val days = averageOfFullDays(steps.count)
    val open = onOpen?.let { show -> { show(DetailMetric.Steps, DetailRange.D30) } }
    val spokenNumber = stringResource(R.string.trends_per_day_value, number)
    HeroCard(tone, spokenList(listOf(title, spokenNumber, days)), open, modifier) {
        Column(Modifier.clearAndSetSemantics {}) {
            WideCardHeader(
                topic = Topic.Activity,
                glyph = MetricGlyph.Steps,
                title = title,
                tone = tone,
                detail = { HeaderDetail(days) },
                hero = true,
            )
            HeroNumber(number, stringResource(R.string.me_a_day), tone)
            SmallBars(
                steps.values,
                tone.content,
                Modifier
                    .padding(top = SaltboardSpacing.xs, bottom = SaltboardSpacing.xxs)
                    .height(BARS_HEIGHT),
            )
        }
    }
}

/** The surface of the strong card; [spoken] is what TalkBack reads for it. */
@Composable
private fun HeroCard(
    tone: CardTone,
    spoken: String,
    onOpen: (() -> Unit)?,
    modifier: Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = MaterialTheme.shapes.extraLarge
    SaltboardCard(
        modifier
            .viewTrendClickable(shape, onOpen)
            // The card's own texts are cleared below; a button keeps its place in the tree.
            .semantics { contentDescription = spoken },
        tone = tone,
        shape = shape,
    ) {
        Column(
            Modifier.padding(horizontal = SaltboardSpacing.m, vertical = SaltboardSpacing.s),
            content = content,
        )
    }
}

@Composable
private fun HeroNumber(number: String, unit: String, tone: CardTone, muted: Boolean = false) {
    val style = MaterialTheme.typography.displayLarge.metricNumber()
    AutoSizeNumber(
        numberWithUnit(
            number,
            unit,
            style,
            unitStyle = MaterialTheme.typography.bodyLarge,
            unitColor = if (muted) tone.secondaryContent else tone.content,
        ),
        style = style.copy(color = if (muted) tone.secondaryContent else tone.content),
        minFontSize = 24.sp,
    )
}

/** The strong card while it is not known what it will be: in the size of [Vo2Card]. */
@Composable
internal fun HeroSkeleton(modifier: Modifier = Modifier) {
    val today = LocalAppClock.current.today()
    CardSkeleton(
        label = loadingText(stringResource(R.string.fitness_vo2max)),
        tone = SaltboardTheme.topics.fitnessHero,
        modifier = modifier,
        shape = MaterialTheme.shapes.extraLarge,
        lines = 4,
    ) {
        Vo2Card(usualHero(today), today, onOpen = null)
    }
}

/**
 * A usual hero, for its size alone: both changes, and the three years that are read by themselves
 * ([DetailRange.All]).
 */
private fun usualHero(today: LocalDate): Vo2Hero {
    val window = DateRange.lastDays(today, DetailRange.All.days)
    val latest = Vo2Estimate(today, precise = 45.0, rounded = 45, sport = Vo2Sport.Running)
    val estimates = listOf(latest.copy(date = window.start), latest)
    val years = (0..2).map { Vo2Year(today.year - 2 + it, 43.0 + it) }
    return Vo2Hero(
        latest = latest,
        stale = false,
        recent = Vo2Medians(45.0, 44.0, Change(1.0, Direction.Up, Tone.Good)),
        history = Vo2Years(
            window,
            estimates,
            years,
            Vo2Trend.yearsChange(years),
            hasEarlier = true,
        ),
    )
}

/** Up to so many days (13 months) the axis names months, above that years. */
private const val MONTHS_UP_TO_DAYS = 396

/** Beside the text of "Show earlier"; less than the padding of the card. */
private val TEXT_BUTTON_PADDING = 12.dp

/**
 * Lower than the chart of the detail: the tiles under the card are whole on the first screen of a
 * phone, below its status bar and above the tab bar.
 */
private val VO2_CHART_HEIGHT = 100.dp

/** The height of the bars of the steps. */
private val BARS_HEIGHT = 72.dp
