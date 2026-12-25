// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.stats.Change
import io.github.saltboard.core.stats.Direction
import io.github.saltboard.core.stats.Tone
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.art.MetricGlyph
import io.github.saltboard.core.ui.chart.CalendarDay
import io.github.saltboard.core.ui.chart.MonthCalendar
import io.github.saltboard.core.ui.chart.PeriodBarColors
import io.github.saltboard.core.ui.chart.PeriodBarData
import io.github.saltboard.core.ui.chart.PeriodBarLine
import io.github.saltboard.core.ui.chart.PeriodBars
import io.github.saltboard.core.ui.chart.PeriodLegendItem
import io.github.saltboard.core.ui.chart.PeriodMark
import io.github.saltboard.core.ui.components.AutoSizeNumber
import io.github.saltboard.core.ui.components.CardSkeleton
import io.github.saltboard.core.ui.components.HeaderDetail
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.components.WholeWordsText
import io.github.saltboard.core.ui.components.WideCardHeader
import io.github.saltboard.core.ui.components.numberWithUnit
import io.github.saltboard.core.ui.components.viewTrendClickable
import io.github.saltboard.core.ui.loadingText
import io.github.saltboard.core.ui.spokenParts
import io.github.saltboard.core.ui.spokenSentences
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.Topic
import io.github.saltboard.core.ui.theme.metricNumber
import java.time.LocalDate

/**
 * The steps, the one strong card of Trends (docs/ux-trends.md section 2): the average of the
 * completed days, how many of them reached the goal, one sentence against the same days of the period
 * before, the total, and the days as bars (a week) or as a calendar (a month). On the first day the
 * number is today's own. The card opens the steps, each day opens the day ([onOpenDay]); TalkBack
 * reads the card and then day by day.
 */
@Composable
internal fun StepsHero(
    summary: TrendsSummary,
    onOpenDay: ((LocalDate) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val tone = SaltboardTheme.topics.hero
    val shape = MaterialTheme.shapes.extraLarge
    val open = LocalOpenMetric.current
    val title = stringResource(R.string.today_steps_title)
    val text = heroText(summary)
    val spoken = spokenSentences(
        spokenParts(title, text.spokenNumber),
        text.goal,
        text.sentence,
        text.total,
        activeDaysText(summary),
    )
    SaltboardCard(
        modifier
            .viewTrendClickable(shape, open?.let { { it(DetailMetric.Steps) } })
            // The card's own texts are cleared below; the days keep their places in the tree.
            .semantics { contentDescription = spoken },
        tone = tone,
        shape = shape,
    ) {
        Column(Modifier.padding(horizontal = SaltboardSpacing.m, vertical = SaltboardSpacing.s)) {
            Column(Modifier.clearAndSetSemantics {}) {
                WideCardHeader(
                    topic = Topic.Activity,
                    glyph = MetricGlyph.Steps,
                    title = title,
                    tone = tone,
                    detail = text.goal?.let { { HeaderDetail(it) } },
                    hero = true,
                )
                HeroNumber(text.number, text.unit)
                val line = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium)
                if (text.sentence != null) {
                    WholeWordsText(text.sentence, line)
                } else if (summary.steps.changePending) {
                    SentencePlaceholder(summary, line)
                }
                text.total?.let { WholeWordsText(it, MaterialTheme.typography.bodyMedium) }
            }
            if (summary.hasDaysToShow) {
                HeroDays(summary, onOpenDay)
            }
        }
    }
}

/** Without a step or an activity every day would be an empty mark, and the card says it in words. */
private val TrendsSummary.hasDaysToShow: Boolean
    get() = steps.headline != null || activities.activeDays.isNotEmpty()

/** The days as bars or as a calendar, and what their marks mean. */
@Composable
private fun HeroDays(summary: TrendsSummary, onOpenDay: ((LocalDate) -> Unit)?) {
    val days = Modifier.padding(top = SaltboardSpacing.s)
    when (summary.period) {
        TrendsPeriod.Week -> WeekBars(summary, onOpenDay, days)

        TrendsPeriod.Month -> MonthCalendar(
            days = calendarDays(summary),
            today = summary.today,
            tone = SaltboardTheme.topics.hero,
            onOpenDay = onOpenDay,
            modifier = days,
        )
    }
    DaysLegend(summary, Modifier.padding(top = SaltboardSpacing.xs))
}

/**
 * What the card says above its days.
 *
 * @property number null = no day has steps; [sentence] then says so.
 * @property unit "a day", or "today so far" for today's own number.
 * @property spokenNumber the number with its unit as a phrase, as the language says it.
 */
private class HeroText(
    val number: String?,
    val unit: String?,
    val goal: String?,
    val sentence: String?,
    val total: String?,
    val spokenNumber: String?,
)

@Composable
private fun heroText(summary: TrendsSummary): HeroText {
    val steps = summary.steps
    val headline = steps.headline
        ?: return HeroText(null, null, null, emptyText(summary), total = null, spokenNumber = null)
    val number = Format.integer(headline.value)
    val unit = stringResource(
        if (headline.soFar) R.string.trends_today_so_far else R.string.me_a_day,
    )
    return HeroText(
        number = number,
        unit = unit,
        goal = daysAtGoalText(steps, summary.isComplete),
        sentence = if (steps.changeDays != null && steps.change != null) {
            comparisonSentence(steps.change.change, steps.changeDays, summary)
        } else {
            null
        },
        total = totalText(summary),
        spokenNumber = if (headline.soFar) {
            "$number $unit"
        } else {
            stringResource(R.string.trends_per_day_value, number)
        },
    )
}

/** The largest number of the screen with its unit, on one line at any size. */
@Composable
private fun HeroNumber(number: String?, unit: String?) {
    val tone = SaltboardTheme.topics.hero
    val style = MaterialTheme.typography.displayLarge.metricNumber()
    AutoSizeNumber(
        numberWithUnit(
            number ?: stringResource(R.string.today_value_missing),
            unit,
            style,
            unitStyle = MaterialTheme.typography.bodyLarge,
            unitColor = tone.content,
        ),
        style = style.copy(color = tone.content),
        minFontSize = 24.sp,
    )
}

/** Keeps the place of the comparison while the period before loads; TalkBack never reads it. */
@Composable
private fun SentencePlaceholder(summary: TrendsSummary, style: TextStyle) {
    val days = summary.comparedDays ?: return
    val sample = Change(SAMPLE_PERCENT, Direction.Up, Tone.Neutral, isPercent = true)
    val sentence = comparisonSentence(sample, ComparedDays(days), summary)
    WholeWordsText(sentence, style, color = Color.Transparent)
}

/**
 * "Total 21,269, today included so far"; null on the first day, when the total is the number above
 * it, and without steps.
 */
@Composable
private fun totalText(summary: TrendsSummary): String? {
    val steps = summary.steps
    if (steps.total == null || steps.headline?.soFar != false) return null
    val total = Format.integer(steps.total)
    return stringResource(
        if (steps.todayInTotal) R.string.trends_total_so_far else R.string.trends_total_value,
        total,
    )
}

/** Why there is no number: not a day has steps, yet or at all. */
@Composable
private fun emptyText(summary: TrendsSummary): String = if (summary.isComplete) {
    noReadingsText(summary.period)
} else {
    stringResource(R.string.trends_no_days_yet)
}

/**
 * The seven days as bars with their values, the goal of each as a dashed line, today as an outline.
 * Every day up to today is a button as wide as a seventh of the card.
 */
@Composable
private fun WeekBars(
    summary: TrendsSummary,
    onOpenDay: ((LocalDate) -> Unit)?,
    modifier: Modifier,
) {
    val steps = summary.steps
    val topics = SaltboardTheme.topics
    val data = remember(summary) {
        PeriodBarData(
            values = steps.perDay,
            labels = xLabels(summary.period, summary.days),
            texts = steps.perDay.map { value -> value?.let { Format.integer(it) } },
            today = summary.todayIndex(),
            zeroes = steps.zeroDays,
        )
    }
    val texts = dayTexts(summary)
    val openLabel = stringResource(R.string.period_open_day)
    Box(modifier) {
        PeriodBars(
            data,
            PeriodBarColors(
                bar = topics.data.heroBar,
                onBar = topics.data.onHeroBar,
                ink = topics.hero.content,
                quiet = topics.hero.secondaryContent,
            ),
            height = WEEK_BARS_HEIGHT,
            line = if (steps.hasGoal) PeriodBarLine(steps.goals) else null,
        )
        Row(Modifier.matchParentSize()) {
            summary.days.forEachIndexed { i, day ->
                val opens = onOpenDay?.takeIf { !day.isAfter(summary.today) }
                val button = if (opens != null) {
                    Modifier.clip(MaterialTheme.shapes.small)
                        .clickable(onClickLabel = openLabel, role = Role.Button) { opens(day) }
                } else {
                    Modifier
                }
                // A day to come has nothing to say, and would say it as a part of the card.
                val says = if (opens != null) {
                    Modifier.semantics { contentDescription = texts[i] }
                } else {
                    Modifier
                }
                Box(Modifier.weight(1f).fillMaxHeight().then(button).then(says))
            }
        }
    }
}

/** The goal in the legend: [named] with its number while all days share one, else [plain]. */
@Composable
private fun goalText(steps: StepsStats, @StringRes named: Int, @StringRes plain: Int): String =
    steps.sharedGoal?.let { stringResource(named, Format.integer(it)) }
        ?: stringResource(plain)

/** What the shapes and the line of the days mean; the days themselves say it to TalkBack. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DaysLegend(summary: TrendsSummary, modifier: Modifier) {
    val tone = SaltboardTheme.topics.hero
    val steps = summary.steps
    val month = summary.period == TrendsPeriod.Month
    // No dot is unknown here, not "no activity".
    val noDots = month && summary.failed.any(TrendsInput.Activities)
    val marks = buildList {
        if (steps.hasGoal && !month) {
            val text = goalText(steps, R.string.trends_of_goal, R.string.trends_goal)
            add(PeriodMark.GoalLine to text)
        }
        if (steps.hasGoal && month) {
            val text = goalText(steps, R.string.today_goal_met, R.string.today_goal_met_short)
            add(PeriodMark.Goal to text)
            add(PeriodMark.Share to stringResource(R.string.trends_legend_share))
        }
        if (month && !noDots) {
            add(PeriodMark.Activity to stringResource(R.string.trends_legend_activity))
        }
    }
    Column(modifier.clearAndSetSemantics {}) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.s)) {
            marks.forEach { (mark, text) -> PeriodLegendItem(mark, text, tone) }
        }
        if (noDots) {
            WholeWordsText(
                stringResource(R.string.trends_legend_no_dots),
                MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

/**
 * What the dots of the calendar say together, for TalkBack; null in a week, which has none, and
 * while the activities load: no dot is not known to be no activity then.
 */
@Composable
private fun activeDaysText(summary: TrendsSummary): String? = when {
    summary.period == TrendsPeriod.Week || TrendsInput.Activities in summary.pending -> null

    summary.failed.any(TrendsInput.Activities) -> stringResource(R.string.trends_legend_no_dots)

    else -> summary.activities.activeDays.size.let { days ->
        pluralStringResource(R.plurals.trends_calendar_desc_activity, days, days)
    }
}

/** One TalkBack text per day: "Wednesday 3 December, 8,412 steps, 84 percent of goal, activity". */
@Composable
private fun dayTexts(summary: TrendsSummary): List<String> {
    val activity = stringResource(R.string.period_cell_activity)
    return summary.days.mapIndexed { i, date ->
        val day = dayLabelLong(date)
        val steps = summary.steps.perDay[i]
        val share = summary.steps.shareOfGoal(i)
        val text = when {
            steps == null -> stringResource(R.string.period_cell_no_data, day)

            share == null ->
                stringResource(R.string.period_cell_steps_no_goal, day, Format.integer(steps))

            else -> stringResource(
                R.string.period_cell_steps,
                day,
                Format.integer(steps),
                (share * PERCENT).toInt(),
            )
        }
        if (date in summary.activities.activeDays) text + activity else text
    }
}

@Composable
private fun calendarDays(summary: TrendsSummary): List<CalendarDay> {
    val texts = dayTexts(summary)
    return remember(summary, texts) {
        summary.days.mapIndexed { i, date ->
            CalendarDay(
                date = date,
                share = summary.steps.shareOfGoal(i)?.toFloat(),
                recorded = summary.steps.perDay[i] != null,
                dot = date in summary.activities.activeDays,
                description = texts[i],
            )
        }
    }
}

/** The hero while the daily summaries load, in its size: the calendar with the month's rows. */
@Composable
internal fun StepsHeroSkeleton(summary: TrendsSummary, modifier: Modifier = Modifier) {
    CardSkeleton(
        label = loadingText(stringResource(R.string.today_steps_title)),
        tone = SaltboardTheme.topics.hero,
        modifier = modifier,
        shape = MaterialTheme.shapes.extraLarge,
        lines = 3,
    ) {
        CompositionLocalProvider(LocalOpenMetric provides null) {
            StepsHero(remember(summary) { TrendsUsual.steps(summary) }, onOpenDay = null)
        }
    }
}

private val WEEK_BARS_HEIGHT = 116.dp
private const val SAMPLE_PERCENT = 34.0
private const val PERCENT = 100
