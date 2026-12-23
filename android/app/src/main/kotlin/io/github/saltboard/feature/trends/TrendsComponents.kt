// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.stats.Change
import io.github.saltboard.core.stats.Direction
import io.github.saltboard.core.stats.Tone
import io.github.saltboard.core.ui.DateSkeleton
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.PeriodTitles
import io.github.saltboard.core.ui.components.AutoSizeNumber
import io.github.saltboard.core.ui.components.ChangeDirection
import io.github.saltboard.core.ui.components.ChangeIndicator
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.components.SkeletonText
import io.github.saltboard.core.ui.components.TrendChevron
import io.github.saltboard.core.ui.components.numberWithUnit
import io.github.saltboard.core.ui.components.viewTrendClickable
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.metricNumber
import io.github.saltboard.core.ui.theme.tabularNumbers
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

// ---------------------------------------------------------------- text helpers

@Composable
@ReadOnlyComposable
internal fun pluralText(@PluralsRes id: Int, count: Int, vararg args: Any): String =
    LocalContext.current.resources.getQuantityString(id, count, *args)

/** U+2212 minus for negative numbers, "+" for positive (health.md: signed numbers). */
internal fun signed(delta: Double, magnitude: String): String = when {
    delta > 0 -> "+$magnitude"
    delta < 0 -> "−$magnitude"
    else -> magnitude
}

internal fun signedInt(delta: Double, unit: String = ""): String = signed(
    delta,
    Format.integer(abs(delta)) + unit,
)
internal fun signedDecimal(delta: Double, unit: String = ""): String = signed(
    delta,
    Format.decimal(abs(delta)) + unit,
)
internal fun signedPercent(delta: Double): String = signedInt(delta, "%")
internal fun signedDuration(deltaSeconds: Double): String =
    signed(deltaSeconds, Format.duration(abs(deltaSeconds)))

private fun locale(): Locale = Format.locale()

/** Header label of the period: "1 – 7 Dec 2026" or "December 2026". */
internal fun periodLabel(period: TrendsPeriod, start: LocalDate, end: LocalDate): String =
    when (period) {
        TrendsPeriod.Month -> Format.date(start, DateSkeleton.MONTH_YEAR)
        TrendsPeriod.Week -> Format.dateRange(start, end, DateSkeleton.DAY_MONTH_YEAR)
    }

/** Short day label for tooltips: "Mon 3". */
internal fun dayLabel(date: LocalDate): String = Format.date(date, DateSkeleton.WEEKDAY_DAY)

/** Full day name for TalkBack: "Monday 3 December". */
internal fun dayLabelLong(date: LocalDate): String =
    Format.date(date, DateSkeleton.WEEKDAY_DAY_MONTH_LONG)

/** X-axis labels: day initials for a week, 1/8/15/22/29 for a month (design.md section 5). */
internal fun xLabels(period: TrendsPeriod, days: List<LocalDate>): List<String?> = days.map { d ->
    when (period) {
        TrendsPeriod.Week -> d.dayOfWeek.getDisplayName(TextStyle.NARROW, locale())

        TrendsPeriod.Month -> if ((d.dayOfMonth - 1) % 7 ==
            0
        ) {
            Format.digits(d.dayOfMonth.toLong())
        } else {
            null
        }
    }
}

/** Monday-first narrow weekday names for the heat-grid header. */
internal fun weekdayInitials(): List<String> =
    java.time.DayOfWeek.values().map { it.getDisplayName(TextStyle.NARROW, locale()) }

/** Index of today within the period, for the highlighted bar. */
internal fun TrendsSummary.todayIndex(): Int? = days.indexOf(today).takeIf { it >= 0 }

/** Compact axis label: 12000 -> "12k". */
internal fun compactTick(value: Double): String = if (abs(value) >= 1000) {
    Format.thousands(Format.decimal(value / 1000, if (value % 1000 == 0.0) 0 else 1))
} else {
    Format.integer(value)
}

/**
 * The period as TalkBack says it after a metric: "this week" / "this month" for the current
 * period, else "in 2 – 8 Nov" / "in October 2025".
 */
@Composable
internal fun periodPhrase(summary: TrendsSummary): String {
    val isCurrent = summary.today in summary.range
    return when {
        isCurrent && summary.period == TrendsPeriod.Week ->
            stringResource(R.string.trends_a11y_this_week)

        isCurrent -> stringResource(R.string.trends_a11y_this_month)

        else -> stringResource(
            R.string.trends_a11y_in_period,
            when (summary.period) {
                TrendsPeriod.Week -> PeriodTitles.week(
                    summary.range.start,
                    summary.range.endInclusive,
                    summary.today,
                )

                TrendsPeriod.Month ->
                    PeriodTitles.month(YearMonth.from(summary.range.start), summary.today)
            },
        )
    }
}

/**
 * TalkBack summary of a period chart (design.md 8, docs/ux-empty-states.md section 7): "Steps
 * this week, 3 of 7 days with data, total 24,310. Average 8,103, highest 11,020 on Monday 23
 * November, lowest …", or "Steps this week. No days with data yet." [values] has one entry per
 * day of [summary] (null = no value); [nights] counts nights instead of days (sleep, HRV);
 * [total] adds the period's total (counters only).
 */
@Composable
internal fun seriesDescription(
    metric: String,
    summary: TrendsSummary,
    values: List<Double?>,
    nights: Boolean = false,
    total: String? = null,
    format: (Double) -> String,
): String {
    val period = periodPhrase(summary)
    val coverage = summary.coverage(values)
    val stats = SeriesSummary.of(summary.days, values)
    if (coverage.isEmpty || stats == null) {
        val isCurrent = summary.today in summary.range
        return stringResource(
            if (isCurrent) R.string.trends_chart_a11y_empty_yet else R.string.trends_chart_a11y_empty,
            metric,
            period,
        )
    }
    val counted = pluralText(
        if (nights) R.plurals.trends_chart_a11y_nights else R.plurals.trends_chart_a11y_days,
        coverage.elapsed,
        coverage.withData,
        coverage.elapsed,
    )
    val head = if (total != null) {
        stringResource(R.string.trends_chart_a11y_head_total, metric, period, counted, total)
    } else {
        stringResource(R.string.trends_chart_a11y_head, metric, period, counted)
    }
    val details = stringResource(
        R.string.trends_chart_a11y_stats,
        format(stats.average),
        format(stats.highest.first),
        dayLabelLong(stats.highest.second),
        format(stats.lowest.first),
        dayLabelLong(stats.lowest.second),
    )
    return "$head $details"
}

/**
 * "Daily average · 3 of 7 days" when only part of the period has a value (docs/ux-empty-states.md
 * section 5), else [label] alone. [nights] counts nights (sleep, HRV).
 */
@Composable
internal fun withCoverage(
    label: String,
    coverage: PeriodCoverage,
    nights: Boolean = false,
): String {
    if (!coverage.isPartial) return label
    val counted = pluralText(
        if (nights) R.plurals.trends_coverage_nights else R.plurals.trends_coverage_days,
        coverage.elapsed,
        coverage.withData,
        coverage.elapsed,
    )
    return stringResource(R.string.trends_label_with_coverage, label, counted)
}

// ---------------------------------------------------------------- tone + change

@Composable
internal fun toneColor(tone: Tone): Color = when (tone) {
    Tone.Good -> SaltboardTheme.colors.trendGood
    Tone.Attention -> SaltboardTheme.colors.trendWarn
    Tone.Neutral -> MaterialTheme.colorScheme.onSurfaceVariant
}

/**
 * What the change is measured against. "Last week" and "last month" are seen from today, so only
 * the running period is compared with them; a past one is compared with the week or month before
 * it.
 */
enum class Reference { LastWeek, LastMonth, WeekBefore, MonthBefore, Usual, PeriodStart }

/** How the change lines of this page name the period before it. */
internal fun TrendsSummary.previousReference(): Reference = when (period) {
    TrendsPeriod.Week -> if (isComplete) Reference.WeekBefore else Reference.LastWeek
    TrendsPeriod.Month -> if (isComplete) Reference.MonthBefore else Reference.LastMonth
}

/** The words of a change in [direction]: "Higher than last week", "Lower than the week before". */
@Composable
private fun Reference.changeWords(direction: Direction): String = when (this) {
    Reference.LastWeek -> changeWords(direction, R.string.trends_ref_last_week)

    Reference.LastMonth -> changeWords(direction, R.string.trends_ref_last_month)

    Reference.Usual -> changeWords(direction, R.string.trends_ref_usual)

    Reference.PeriodStart -> changeWords(direction, R.string.trends_ref_before)

    Reference.WeekBefore -> stringResource(
        when (direction) {
            Direction.Up -> R.string.trends_change_higher_week_before
            Direction.Down -> R.string.trends_change_lower_week_before
            Direction.Same -> R.string.trends_change_same_week_before
        },
    )

    Reference.MonthBefore -> stringResource(
        when (direction) {
            Direction.Up -> R.string.trends_change_higher_month_before
            Direction.Down -> R.string.trends_change_lower_month_before
            Direction.Same -> R.string.trends_change_same_month_before
        },
    )
}

@Composable
private fun changeWords(direction: Direction, @StringRes noun: Int): String = stringResource(
    when (direction) {
        Direction.Up -> R.string.trends_change_higher
        Direction.Down -> R.string.trends_change_lower
        Direction.Same -> R.string.trends_change_same
    },
    stringResource(noun),
)

/**
 * Arrow + signed number + word, colored by tone (health.md 6: never color alone).
 * [formatDelta] formats the signed delta (e.g. "+3 bpm"); percentages are formatted automatically.
 * With [onDate] the line names the day it compares with ("Lower than on 2 Dec"), not [reference].
 * [pending]: what it compares with is still loading, so a placeholder keeps the line's place.
 */
@Composable
internal fun ChangeLine(
    change: Change?,
    reference: Reference,
    modifier: Modifier = Modifier,
    onDate: LocalDate? = null,
    pending: Boolean = false,
    formatDelta: (Double) -> String = { signedInt(it) },
) {
    when {
        change != null -> ChangeText(change, reference, modifier, onDate, formatDelta)
        pending -> ChangeLinePlaceholder(reference, modifier)
    }
}

/** The [ChangeLine] of a known [change]. */
@Composable
private fun ChangeText(
    change: Change,
    reference: Reference,
    modifier: Modifier,
    onDate: LocalDate?,
    formatDelta: (Double) -> String,
) {
    val color = toneColor(change.tone)
    val word = if (onDate != null) {
        val day = Format.date(onDate, DateSkeleton.DAY_MONTH)
        when (change.direction) {
            Direction.Up -> stringResource(R.string.trends_change_higher_on, day)
            Direction.Down -> stringResource(R.string.trends_change_lower_on, day)
            Direction.Same -> stringResource(R.string.trends_change_same_on, day)
        }
    } else {
        reference.changeWords(change.direction)
    }
    val direction = when (change.direction) {
        Direction.Up -> ChangeDirection.Up
        Direction.Down -> ChangeDirection.Down
        Direction.Same -> ChangeDirection.Same
    }
    val number = if (change.isPercent) signedPercent(change.delta) else formatDelta(change.delta)
    ChangeIndicator(
        direction,
        if (change.direction ==
            Direction.Same
        ) {
            word
        } else {
            "$number · $word"
        },
        color,
        modifier,
    )
}

/**
 * A change line against [reference] still waiting for the comparison period or the baseline: as
 * tall as a typical change line laid out (invisibly) at this width, which wraps in a narrow totals
 * tile, so the line fills in without moving the card (docs/ux-empty-states.md section 2). Typical is
 * a changed value ("+10% · Higher than last week"), or with [unchanged] "About the same as last
 * week", for a metric whose mean seldom moves by its threshold.
 */
@Composable
internal fun ChangeLinePlaceholder(
    reference: Reference,
    modifier: Modifier = Modifier,
    unchanged: Boolean = false,
) {
    val style = MaterialTheme.typography.labelLarge.tabularNumbers()
    // The same row as ChangeIndicator: a 16 dp icon slot, then the text. The sample only sizes
    // the row: TalkBack never reads it.
    Row(
        modifier.clearAndSetSemantics {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
    ) {
        Spacer(Modifier.size(16.dp))
        val sample = if (unchanged) {
            reference.changeWords(Direction.Same)
        } else {
            "${signedPercent(SAMPLE_PERCENT)} · ${reference.changeWords(Direction.Up)}"
        }
        SkeletonText(sample, style)
    }
}

/** The change of a placeholder's invisible sample line. */
private const val SAMPLE_PERCENT = 10.0

// ---------------------------------------------------------------- layout pieces

/**
 * Opens a metric's detail screen for the shown period (7D ending on the week's last day or today; 30D for a
 * month). Provided by the Trends screen; null = cards are not tappable.
 */
internal val LocalOpenMetric = staticCompositionLocalOf<((DetailMetric) -> Unit)?> { null }

/** Opens the Activities list filtered to a type group and the shown period; null = rows are not tappable. */
internal val LocalOpenActivities = staticCompositionLocalOf<((ActivityGroup) -> Unit)?> { null }

/** Filled card with a title and an optional trailing summary (design.md: one idea per card). */
@Composable
internal fun TrendCard(
    title: String,
    modifier: Modifier = Modifier,
    trailing: String? = null,
    metric: DetailMetric? = null,
    content: @Composable () -> Unit,
) {
    // A card with a metric opens its trend (docs/ux-metric-detail.md): whole card clickable + chevron.
    val open = LocalOpenMetric.current
    val onClick = if (metric != null && open != null) ({ open(metric) }) else null
    SaltboardCard(modifier = modifier.viewTrendClickable(MaterialTheme.shapes.large, onClick)) {
        Column(
            Modifier.padding(SaltboardSpacing.cardPadding).then(
                if (onClick !=
                    null
                ) {
                    Modifier.semantics(mergeDescendants = true) {}
                } else {
                    Modifier
                },
            ),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                if (trailing != null) {
                    Text(
                        trailing,
                        style = MaterialTheme.typography.labelLarge.tabularNumbers(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (onClick != null) TrendChevron()
            }
            content()
        }
    }
}

@Composable
internal fun heroStyle(large: Boolean = true): androidx.compose.ui.text.TextStyle =
    (if (large) MaterialTheme.typography.displaySmall else MaterialTheme.typography.headlineMedium).metricNumber()

/**
 * Big number + small unit (design.md 2.2: unit two steps smaller, onSurfaceVariant), with a label
 * underneath. [muted] draws the number in `onSurfaceVariant`: a value that is not the period's
 * own (an earlier weigh-in), always with a line that says so.
 */
@Composable
internal fun HeroValue(
    value: String,
    unit: String?,
    label: String?,
    modifier: Modifier = Modifier,
    large: Boolean = true,
    muted: Boolean = false,
) {
    HeroValue(numberWithUnit(value, unit, heroStyle(large)), label, modifier, large, muted)
}

/** [HeroValue] for pre-styled text such as [durationText]; auto-sized so it never wraps mid-number. */
@Composable
internal fun HeroValue(
    value: AnnotatedString,
    label: String?,
    modifier: Modifier = Modifier,
    large: Boolean = true,
    muted: Boolean = false,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.numberToLabel)) {
        val style = heroStyle(large)
        AutoSizeNumber(
            value,
            style = if (muted) style.copy(color = MaterialTheme.colorScheme.onSurfaceVariant) else style,
        )
        if (label != null) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Secondary "label  value" line inside a card. */
@Composable
internal fun StatLine(label: String, value: String, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(value, style = MaterialTheme.typography.bodyMedium.tabularNumbers())
    }
}

/**
 * The hot-season note under a card's change lines ([TrendsSummary.hotSeasonNote],
 * docs/health.md §2): neutral context for the numbers, no colour and no direction.
 */
@Composable
internal fun HotSeasonNote(@StringRes text: Int, modifier: Modifier = Modifier) {
    Text(
        stringResource(text),
        modifier = modifier,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * A neutral summary of the period inside a card ("Balanced on 24 of 30 days", "Usually
 * 23:20–07:05 · varies by about 40 min"): no colour and no direction; wraps at large font sizes.
 * TalkBack reads [spoken] instead of [text] when given (times and durations as words).
 */
@Composable
internal fun SummaryLine(text: String, modifier: Modifier = Modifier, spoken: String? = null) {
    Text(
        text,
        modifier = if (spoken == null) {
            modifier
        } else {
            modifier.clearAndSetSemantics { contentDescription = spoken }
        },
        style = MaterialTheme.typography.labelMedium.tabularNumbers(),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Rounds to the nearest integer for display. */
internal fun Double.rounded(): Int = roundToInt()
