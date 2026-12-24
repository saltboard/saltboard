// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.me

import androidx.compose.runtime.Immutable
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.metric.WornDays
import io.github.saltboard.core.stats.TrendMath
import io.github.saltboard.core.ui.Section
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.activities.ActivityIndex
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.repository.Part
import java.time.LocalDate
import kotlin.math.floor

/*
 * "You among your own months" (docs/ux-me.md section 6, rules: docs/health.md section 2.4). Pure
 * Kotlin; unit-tested in OwnMonthsTest.
 */

/** What the months are compared by, in the order of the switch. */
enum class MonthMetric { Steps, Floors, Running, Intensity }

/**
 * A completed month with enough worn days; [month] is its first day. [steps] and [floors] a day and
 * [intensity] minutes a week are means of the worn days; null with too few that have the value.
 */
data class WornMonth(
    val month: LocalDate,
    val steps: Double,
    val floors: Double?,
    val intensity: Double?,
)

/** The [months] read up to the end of the last completed one, [upTo]. */
data class MonthsRead(val upTo: LocalDate, val months: List<WornMonth>)

/**
 * One dot: the [value] of [month], rounded as it is shown; the running distance in metres, which
 * [OwnMonths.shownIn] rounds in the person's unit.
 */
@Immutable
data class MonthDot(val month: LocalDate, val value: Double)

/** The months of one [metric], oldest first; the last one is [marked] and named. */
@Immutable
data class MonthSeries(val metric: MonthMetric, val dots: List<MonthDot>) {
    val marked: MonthDot get() = dots.last()

    /** Where the marked month stands among those before it. */
    val rank: MonthRank = MonthRank.of(marked.value, dots.dropLast(1).map { it.value })
}

/** [count] of the [of] months before are lower ([Kind.Higher]) or higher ([Kind.Lower]). */
@Immutable
data class MonthRank(val kind: Kind, val count: Int, val of: Int) {
    enum class Kind {
        /** Above every month before. */
        Highest,

        /** Below every month before. */
        Lowest,

        /** Above [count] of them. */
        Higher,

        /** Above none and below [count] of them: it shares the lowest value. */
        Lower,

        /** The same as every month before. */
        Equal,
    }

    companion object {
        fun of(value: Double, before: List<Double>): MonthRank {
            val lower = before.count { it < value }
            val higher = before.count { it > value }
            val all = before.size
            return when {
                lower == all -> MonthRank(Kind.Highest, all, all)
                higher == all -> MonthRank(Kind.Lowest, all, all)
                lower > 0 -> MonthRank(Kind.Higher, lower, all)
                higher > 0 -> MonthRank(Kind.Lower, higher, all)
                else -> MonthRank(Kind.Equal, all, all)
            }
        }
    }
}

/** The card: the [series] that exist, in the order of [MonthMetric]. */
@Immutable
data class OwnMonths(val series: List<MonthSeries>) {
    /**
     * With the running distances rounded to the tenth of a kilometre or mile that [units] show, so
     * that months with the same number on screen are equal.
     */
    fun shownIn(units: UnitSystem): OwnMonths = OwnMonths(
        series.map { one ->
            if (one.metric != MonthMetric.Running) return@map one
            val step = units.metersPerDistanceUnit / 10
            one.copy(dots = one.dots.map { it.copy(value = rounded(it.value, step)) })
        },
    )
}

private fun rounded(value: Double, step: Double): Double = floor(value / step + 0.5) * step

object OwnMonthsBuilder {
    /** Worn days that make a month valid. */
    const val MIN_WORN_DAYS = 20

    /** Fewer valid months than this are no group to stand in. */
    const val MIN_MONTHS = 12

    /** The newest valid month must be one of so many last ones: an older one is no news. */
    const val NEWEST_WITHIN_MONTHS = 3L

    /** The oldest month that the card names when [upTo] ends the last completed one. */
    fun oldestNamed(upTo: LocalDate): LocalDate =
        upTo.withDayOfMonth(1).minusMonths(NEWEST_WITHIN_MONTHS - 1)

    /** The valid months among [days], which hold whole completed months; oldest first. */
    fun months(days: List<DailySummaryV2>): List<WornMonth> = WornDays.of(days)
        .mapNotNull { day -> TrendMath.parseDate(day.calendarDate)?.let { it to day } }
        .groupBy({ (date, _) -> date.withDayOfMonth(1) }) { (_, day) -> day }
        .toSortedMap()
        .mapNotNull { (month, inMonth) ->
            fun aDay(value: (DailySummaryV2) -> Double?) =
                TrendMath.baseline(inMonth.map(value), MIN_WORN_DAYS)
            WornMonth(
                month = month,
                steps = aDay { it.movement?.steps?.value } ?: return@mapNotNull null,
                floors = aDay { it.movement?.floorsAscended?.value },
                intensity = aDay { it.intensityMinutes?.total?.toDouble() }
                    ?.let { it * ChangeRules.DAYS_A_WEEK },
            )
        }

    /**
     * The card from [parts]: hidden with fewer than [MIN_MONTHS] valid months. A person whose watch
     * has only just started has none, so nothing is read and nothing waits.
     */
    fun build(parts: MeParts): Section<OwnMonths> = when (val part = parts.months) {
        null -> if (mayExist(parts)) Section.Loading else Section.Hidden

        is Part.Failed -> Section.Failed(part.error)

        is Part.Loaded -> {
            val series = MonthMetric.entries.mapNotNull { metric ->
                dots(metric, part.value, parts.activities)
                    ?.takeIf { it.isEnough(part.value.upTo) }
                    ?.let { MonthSeries(metric, it) }
            }
            if (series.isEmpty()) Section.Hidden else Section.Shown(OwnMonths(series))
        }
    }

    /**
     * False once it is known that the watch was first worn, or worn again, in the last four months:
     * the first weeks of the days before are empty.
     */
    fun mayExist(parts: MeParts): Boolean {
        if (parts.isNew) return false
        val before = parts.daysBefore?.valueOrNull ?: return true
        val firstWeeks = parts.today.minusDays(ChangeRules.BEFORE_DAYS.toLong())
        return before.any { day ->
            day.hasWellnessData &&
                TrendMath.parseDate(day.calendarDate)?.isBefore(firstWeeks) == true
        }
    }

    private fun List<MonthDot>.isEnough(upTo: LocalDate): Boolean = size >= MIN_MONTHS &&
        any { it.value > 0 } &&
        !last().month.isBefore(oldestNamed(upTo))

    private fun dots(
        metric: MonthMetric,
        read: MonthsRead,
        activities: ActivityIndex?,
    ): List<MonthDot>? = when (metric) {
        MonthMetric.Steps -> read.months.map { MonthDot(it.month, rounded(it.steps, 1.0)) }

        MonthMetric.Floors -> read.months.mapNotNull { month ->
            month.floors?.let { MonthDot(month.month, rounded(it, ONE_DECIMAL)) }
        }

        MonthMetric.Running -> running(read, activities)

        MonthMetric.Intensity -> read.months.mapNotNull { month ->
            month.intensity?.let { MonthDot(month.month, rounded(it, 1.0)) }
        }
    }

    /**
     * The recorded running distance of each valid month, 0 without a run. Null unless the activity
     * index on the phone reaches past the last of them: a month it does not know would pass for one
     * without a run.
     */
    private fun running(read: MonthsRead, activities: ActivityIndex?): List<MonthDot>? {
        val index = activities?.takeIf { it.covers(read.upTo) } ?: return null
        val metres = index.entries
            .filter { ActivityGroup.fromTypeKey(it.type) == ActivityGroup.Run }
            .mapNotNull { run -> run.localDate?.let { it.withDayOfMonth(1) to run.distanceM } }
            .groupBy({ it.first }) { it.second ?: 0.0 }
        return read.months.map { month ->
            MonthDot(month.month, metres[month.month].orEmpty().sum())
        }
    }

    private const val ONE_DECIMAL = 0.1
}
