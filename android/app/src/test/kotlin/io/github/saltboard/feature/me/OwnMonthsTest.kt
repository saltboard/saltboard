// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.me

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.Section
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.activities.ActivityIndex
import io.github.saltboard.data.activities.IndexedActivity
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.repository.Part
import io.github.saltboard.feature.me.MeFixtures.activeDay
import io.github.saltboard.feature.me.MeFixtures.daysUpTo
import io.github.saltboard.feature.me.MeFixtures.drawerDay
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The rules of "You among your own months" (docs/health.md section 2.4) on synthetic months. */
class OwnMonthsTest {
    private val today = LocalDate.parse("2027-01-09")
    private val lastMonth = LocalDate.parse("2026-12-01")

    /** [count] whole months up to December, oldest first; [day] by how many months ago it was. */
    private fun months(
        count: Int,
        day: (LocalDate, Int) -> DailySummaryV2? = { date, _ -> activeDay(date) },
    ): List<WornMonth> = OwnMonthsBuilder.months(
        (count - 1 downTo 0).flatMap { ago ->
            DateRange.month(lastMonth.minusMonths(ago.toLong())).days().mapNotNull { day(it, ago) }
        },
    )

    private fun card(months: List<WornMonth>, index: ActivityIndex? = null): Section<OwnMonths> =
        OwnMonthsBuilder.build(
            MeParts(
                today = today,
                months = Part.Loaded(MonthsRead(LocalDate.parse("2026-12-31"), months)),
                activities = index,
            ),
        )

    private fun Section<OwnMonths>.series(metric: MonthMetric): MonthSeries? =
        valueOrNull?.series?.firstOrNull { it.metric == metric }

    // ------------------------------------------------------------------ valid months

    @Test
    fun aMonthNeedsTwentyWornDays() {
        fun worn(days: Int) = months(1) { date, _ ->
            if (date.dayOfMonth <= days) activeDay(date) else drawerDay(date)
        }
        assertEquals(emptyList<WornMonth>(), worn(19))
        val month = worn(20).single()
        assertEquals(lastMonth, month.month)
        assertEquals("the drawer is no quiet time", 6_000.0, month.steps, 0.0)
        assertEquals(140.0, month.intensity!!, 1e-9)
    }

    @Test
    fun theCardNeedsTwelveMonthsAndARecentOne() {
        assertEquals(Section.Hidden, card(months(11)))
        assertEquals(12, card(months(12)).series(MonthMetric.Steps)!!.dots.size)
        // The last month in a drawer: the one before is the newest that can be named.
        val without = months(14) { date, ago -> if (ago == 0) null else activeDay(date) }
        assertEquals(
            LocalDate.parse("2026-11-01"),
            card(without).series(MonthMetric.Steps)!!.marked.month,
        )
        val old = months(18) { date, ago -> if (ago < 3) null else activeDay(date) }
        assertEquals(Section.Hidden, card(old))
    }

    @Test
    fun aGapInTheMiddleIsNoMonth() {
        val months = months(15) { date, ago -> if (ago in 4..5) null else activeDay(date) }
        assertEquals(13, card(months).series(MonthMetric.Steps)!!.dots.size)
    }

    @Test
    fun aWatchWithoutABarometerHasNoFloors() {
        val none = months(12) { date, _ -> activeDay(date, floors = null) }
        assertNull(card(none).series(MonthMetric.Floors))
        val zero = months(12) { date, _ -> activeDay(date, floors = 0.0) }
        assertNull(card(zero).series(MonthMetric.Floors))
        assertEquals(8.0, card(months(12)).series(MonthMetric.Floors)!!.marked.value, 1e-9)
    }

    // ------------------------------------------------------------------ running

    private fun index(readOn: String?, complete: Boolean = true) = ActivityIndex(
        complete = complete,
        entries = listOf(
            IndexedActivity(1, "running", "2026-12-03", distanceM = 5_040.0),
            IndexedActivity(2, "treadmill_running", "2026-12-20", distanceM = 3_000.0),
            IndexedActivity(3, "cycling", "2026-12-21", distanceM = 30_000.0),
            IndexedActivity(4, "running", "2026-10-31", distanceM = 10_000.0),
        ),
        readOn = readOn,
    )

    @Test
    fun runningIsTheSumOfTheRecordedRuns() {
        val running = card(months(12), index("2027-01-02")).valueOrNull!!
            .shownIn(UnitSystem.Metric).series.single { it.metric == MonthMetric.Running }
        assertEquals(8_000.0, running.marked.value, 0.0)
        assertEquals(listOf(0.0, 10_000.0, 0.0, 8_000.0), running.dots.takeLast(4).map { it.value })
        assertEquals(MonthRank(MonthRank.Kind.Higher, 10, 11), running.rank)
    }

    /** An index read before the month was over would miss its runs. */
    @Test
    fun runningNeedsAnIndexThatReachesPastTheMonth() {
        listOf(null, index(null), index("2026-12-31"), index("2027-01-02", complete = false))
            .forEach { assertNull(card(months(12), it).series(MonthMetric.Running)) }
        assertEquals(3, card(months(12), index(null)).valueOrNull!!.series.size)
    }

    // ------------------------------------------------------------------ rank

    @Test
    fun theRankCountsOnlyTheMonthsBefore() {
        fun rank(value: Double, vararg before: Double) = MonthRank.of(value, before.toList())
        assertEquals(MonthRank(MonthRank.Kind.Highest, 3, 3), rank(9.0, 1.0, 2.0, 3.0))
        assertEquals(MonthRank(MonthRank.Kind.Lowest, 3, 3), rank(0.0, 1.0, 2.0, 3.0))
        assertEquals(MonthRank(MonthRank.Kind.Higher, 2, 3), rank(2.5, 1.0, 2.0, 3.0))
        // A tie is neither more nor fewer.
        assertEquals(MonthRank(MonthRank.Kind.Higher, 2, 3), rank(3.0, 1.0, 2.0, 3.0))
        assertEquals(MonthRank(MonthRank.Kind.Lower, 2, 3), rank(1.0, 1.0, 2.0, 3.0))
        assertEquals(MonthRank(MonthRank.Kind.Equal, 3, 3), rank(5.0, 5.0, 5.0, 5.0))
    }

    /** Months that show the same number are equal, whatever lies behind the rounding. */
    @Test
    fun monthsAreComparedAsTheyAreShown() {
        val months = months(12) { date, ago ->
            activeDay(date, steps = 6_000 + if (ago == 0 && date.dayOfMonth == 1) 5 else 0)
        }
        assertEquals(MonthRank.Kind.Equal, card(months).series(MonthMetric.Steps)!!.rank.kind)
    }

    /** 99.9 and 100.0 km are both 62.1 miles. */
    @Test
    fun runsAreComparedInTheUnitTheyAreShownIn() {
        fun rank(units: UnitSystem, before: Double, last: Double): MonthRank.Kind {
            val dots = listOf(before, last)
                .mapIndexed { i, metres -> MonthDot(lastMonth.plusMonths(i - 1L), metres) }
            val months = OwnMonths(listOf(MonthSeries(MonthMetric.Running, dots)))
            return months.shownIn(units).series.single().rank.kind
        }
        assertEquals(MonthRank.Kind.Highest, rank(UnitSystem.Metric, 99_900.0, 100_000.0))
        assertEquals(MonthRank.Kind.Equal, rank(UnitSystem.Imperial, 99_900.0, 100_000.0))
        assertEquals(MonthRank.Kind.Equal, rank(UnitSystem.Metric, 100_000.0, 100_040.0))
    }

    // ------------------------------------------------------------------ waiting

    @Test
    fun aFailureIsItsOwnAndAYoungAccountWaitsForNothing() {
        val error = GarminException.RateLimited(60)
        val parts = MeParts(today = today)
        assertEquals(Section.Loading, OwnMonthsBuilder.build(parts))
        assertEquals(
            Section.Failed(error),
            OwnMonthsBuilder.build(parts.copy(months = Part.Failed(error))),
        )
        val recent = Part.Loaded(daysUpTo(today, 29).map { activeDay(it) })
        fun before(count: Int) =
            Part.Loaded(daysUpTo(today.minusDays(29), count).map { activeDay(it) })
        // Worn for 119 days or more: there may be a year behind them; for 91 there is not.
        assertEquals(
            Section.Loading,
            OwnMonthsBuilder.build(parts.copy(days = recent, daysBefore = before(90))),
        )
        assertEquals(
            Section.Hidden,
            OwnMonthsBuilder.build(parts.copy(days = recent, daysBefore = before(62))),
        )
    }
}
