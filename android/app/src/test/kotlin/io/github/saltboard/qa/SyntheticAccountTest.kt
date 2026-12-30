// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import androidx.compose.ui.input.key.type
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.metric.BodyCompositionMath
import io.github.saltboard.core.metric.averageSpeedMps
import io.github.saltboard.core.metric.outingOf
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.activities.IndexedActivity
import io.github.saltboard.data.activities.SportsInUse
import io.github.saltboard.data.fit.FitRuns
import io.github.saltboard.feature.activitydetail.ChartMetric
import io.github.saltboard.feature.activitydetail.buildActivityDetailUi
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The synthetic data sets of the QA screenshots: each one loads and has its defining trait. */
class SyntheticAccountTest {
    private val noon = LocalDateTime.parse("2031-03-11T12:00:00")
    private val zone = ZoneId.of("Europe/Warsaw")

    private fun account(set: QaDataSet, now: LocalDateTime = noon) =
        SyntheticAccount(set, now, zone)

    private val year = DateRange(noon.toLocalDate().minusDays(364), noon.toLocalDate())

    @Test
    fun everyDataSetLoadsEveryKindOfData() {
        val young = setOf(
            QaDataSet.EmptyAccount,
            QaDataSet.NineDays,
            QaDataSet.ThreeWeeks,
            QaDataSet.FiveMonths,
        )
        // Two days a week without the watch have a test of their own.
        val gaps = QaDataSet.DaysWithoutWatch
        QaDataSet.entries.filter { it !in young && it != gaps }.forEach { set ->
            val account = account(set)
            val today = account.today
            assertNotNull(set.key, account.dailySummary(today))
            assertNotNull(set.key, account.heartRate(today))
            assertEquals(set.key, 365, account.dailySummaries(year).size)
            assertEquals(set.key, 365, account.bodyBattery(year).size)
            assertEquals(set.key, set.hasVo2Max, account.maxMetrics(year).isNotEmpty())
            assertTrue(set.key, account.activities.isNotEmpty())
            account.activities.forEach { assertNotNull(set.key, account.activity(it.id)) }
        }
    }

    @Test
    fun daysWithoutTheWatchHaveNoDataButToday() {
        val account = account(QaDataSet.DaysWithoutWatch)
        assertNotNull(account.dailySummary(account.today))
        val weeks = DateRange(account.today.minusDays(28), account.today.minusDays(1))
        assertEquals(20, account.dailySummaries(weeks).size)
        assertEquals(20, account.sleepSummaries(weeks).size)
    }

    @Test
    fun aPersonWithoutAStepGoalHasNoneAnywhere() {
        val account = account(QaDataSet.NoStepGoal)
        assertNull(account.dailySummary(account.today)!!.dailyStepGoal)
        assertTrue(account.dailySummaries(year).all { it.movement?.steps?.goal == null })
    }

    /** Garmin's automatic goal: another one every day, some of them reached and some not. */
    @Test
    fun changingGoalsAreMetOnSomeDaysOfAWeek() {
        val account = account(QaDataSet.ChangingStepGoals)
        val days = account.dailySummaries(DateRange.lastDays(account.today.minusDays(1), 28))
            .mapNotNull { it.movement?.steps }
        assertTrue(days.zipWithNext().all { (a, b) -> a.goal != b.goal })
        val met = days.chunked(14).map { half -> half.count { it.value!! >= it.goal!! } }
        assertTrue("$met", met.all { it in 1..13 })
        val today = account.dailySummary(account.today)!!
        val last = account.dailySummaries(DateRange.day(account.today)).single()
        assertEquals(today.dailyStepGoal!!.toDouble(), last.movement!!.steps!!.goal!!, 0.0)
    }

    @Test
    fun sameDayGivesTheSameNumbers() {
        val a = account(QaDataSet.TypicalDay).dailySummaries(year)
        val b = account(QaDataSet.TypicalDay).dailySummaries(year)
        assertEquals(a, b)
        assertTrue("values vary", a.map { it.movement?.steps?.value }.toSet().size > 100)
    }

    @Test
    fun todayIsPartOfADay() {
        val morning = account(QaDataSet.TypicalDay, noon.withHour(6))
        val evening = account(QaDataSet.TypicalDay, noon.withHour(21))
        val date = noon.toLocalDate()
        assertTrue(morning.steps(date) < evening.steps(date))
        assertEquals(6 * 30, morning.heartRate(date)?.heartRateValues?.size)
        // No activity today before the morning's session is over.
        assertTrue(morning.activities.first().start.toLocalDate().isBefore(date))
        assertEquals(date, evening.activities.first().start.toLocalDate())
    }

    @Test
    fun emptyAccountHasNothing() {
        val account = account(QaDataSet.EmptyAccount)
        assertNull(account.dailySummary(account.today))
        assertNull(account.sleep(account.today))
        assertTrue(account.dailySummaries(year).isEmpty())
        assertTrue(account.weighIns(year).isEmpty())
        assertTrue(account.activities.isEmpty())
    }

    /** What Garmin cannot say in the first weeks, and what a watch without VO2max never says. */
    @Test
    fun aYoungAccountHasOnlyItsFirstDays() {
        fun statuses(account: SyntheticAccount) =
            account.hrvSummaries(year).mapNotNull { it.status }.toSet()

        val nineDays = account(QaDataSet.NineDays)
        // Nine full days and today.
        assertEquals(10, nineDays.dailySummaries(year).size)
        assertTrue(nineDays.maxMetrics(year).isEmpty())
        assertNull(nineDays.fitnessAge(nineDays.today))
        assertEquals(setOf("NONE"), statuses(nineDays))

        val threeWeeks = account(QaDataSet.ThreeWeeks)
        assertEquals(20, threeWeeks.dailySummaries(year).size)
        assertTrue(threeWeeks.maxMetrics(year).isNotEmpty())
        assertNull(threeWeeks.fitnessAge(threeWeeks.today))
        assertEquals(setOf("NONE"), statuses(threeWeeks))

        val oneYear = account(QaDataSet.OneYear)
        assertEquals(oneYear.today.minusYears(1), oneYear.firstDay)
        // Only its first weeks were without a status.
        val whole = DateRange(oneYear.firstDay, oneYear.today)
        assertEquals(20, oneYear.hrvSummaries(whole).count { it.status == "NONE" })

        val noVo2Max = account(QaDataSet.NoVo2Max)
        val all = DateRange(noVo2Max.firstDay, noVo2Max.today)
        assertTrue(noVo2Max.maxMetrics(all).isEmpty())
        assertNotNull(noVo2Max.fitnessAge(noVo2Max.today))
    }

    @Test
    fun partlyLoadedPeriodHasNoSleepOrHrv() {
        val account = account(QaDataSet.PartlyLoadedPeriod)
        assertNull(account.sleep(account.today))
        assertNull(account.hrv(account.today))
        assertTrue(account.sleepSummaries(year).isEmpty())
        assertTrue(account.hrvSummaries(year).isEmpty())
        assertNotNull(account(QaDataSet.TypicalDay).sleep(account.today))
    }

    @Test
    fun vo2MaxIsOlderThanSixtyDays() {
        val account = account(QaDataSet.Vo2MaxOlderThan60Days)
        val latest = account.maxMetrics(year).mapNotNull { it.generic?.calendarDate }.max()
        assertTrue(latest < "${account.today.minusDays(60)}")
        val typical = account(QaDataSet.TypicalDay).maxMetrics(year)
        assertTrue(
            typical.mapNotNull {
                it.generic?.calendarDate
            }.max() >= "${account.today.minusDays(3)}",
        )
    }

    @Test
    fun vo2MaxRisesOverSixCalendarYearsWithRidesLongAgo() {
        val account = account(QaDataSet.Vo2MaxSixYears)
        val all = account.maxMetrics(DateRange(account.today.minusYears(8), account.today))
        val runs = all.mapNotNull { it.generic }
        assertEquals("${account.today.year - 5}", runs.first().calendarDate!!.take(4))
        val rise = runs.takeLast(10).map { it.vo2MaxPreciseValue!! }.average() -
            runs.take(10).map { it.vo2MaxPreciseValue!! }.average()
        assertTrue("$rise", rise in 5.0..7.0)
        // At uneven distances, as estimates follow the runs.
        val years = runs.groupingBy { it.calendarDate!!.take(4).toInt() }.eachCount()
        (1..4).forEach {
            val count = years.getValue(account.today.year - it)
            assertTrue("$count", count in 30..60)
        }
        val days = runs.map { LocalDate.parse(it.calendarDate) }
        assertTrue(days.zipWithNext { a, b -> ChronoUnit.DAYS.between(a, b) }.toSet().size > 5)
        val rides = all.mapNotNull { it.cycling?.calendarDate }
        assertEquals(4, rides.size)
        assertTrue(rides.max() < "${account.today.minusYears(2)}")
    }

    /** A first year of three weeks and a second one with a long break. */
    @Test
    fun vo2MaxYearsAreUneven() {
        val account = account(QaDataSet.Vo2MaxUnevenYears)
        val all = account.maxMetrics(DateRange(account.today.minusYears(8), account.today))
        val months = all.map { LocalDate.parse(it.generic!!.calendarDate) }
            .groupBy({ account.today.year - it.year }, { it.monthValue })
            .mapValues { (_, months) -> months.toSet() }
        assertEquals(setOf(0, 1, 2, 3), months.keys)
        assertEquals(setOf(12), months[3])
        assertEquals(setOf(1, 2, 3, 11, 12), months[2])
        assertEquals(12, months.getValue(1).size)
    }

    @Test
    fun restingHeartRateRisesForThreeDays() {
        val account = account(QaDataSet.RestingHrInsight)
        val typical = account(QaDataSet.TypicalDay)
        (0L..2L).forEach {
            val day = account.today.minusDays(it)
            assertEquals(typical.restingHr(day) + 8, account.restingHr(day))
        }
        val before = account.today.minusDays(3)
        assertEquals(typical.restingHr(before), account.restingHr(before))
    }

    @Test
    fun weighInIsYearsBack() {
        val account = account(QaDataSet.WeighInYearsBack)
        val all = DateRange(account.firstDay, account.today)
        val weighIns = account.weighIns(all)
        assertEquals(1, weighIns.size)
        assertTrue(weighIns.single().calendarDate!! < "${account.today.minusYears(2)}")
        assertTrue(account(QaDataSet.TypicalDay).weighIns(year).size > 50)
    }

    @Test
    fun threeWeighInsAreOneAverageAndNoLine() {
        val account = account(QaDataSet.ThreeWeighIns)
        val weighIns = account.weighIns(DateRange(account.firstDay, account.today))
        val fat = BodyCompositionMath.readings(weighIns).associate { it.date to it.fatPercent!! }
        assertEquals(3, fat.size)
        val week = DateRange.lastDays(account.today, 7)
        assertEquals(2, fat.keys.count { it in week })
        assertEquals(1, BodyCompositionMath.trend(fat).keys.count { it in week })
        assertTrue(BodyCompositionMath.trendLine(fat, year).isEmpty())
    }

    @Test
    fun newestActivityIsTheDataSetsSport() {
        assertEquals(
            SyntheticActivityKind.Running,
            account(QaDataSet.RunWithLaps).activities.first().type,
        )
        assertEquals(
            SyntheticActivityKind.Wakesurfing,
            account(QaDataSet.WakesurfSession).activities.first().type,
        )
        // The rowing session has a distance, so its detail shows the split per 500 m (#260).
        val rowing = account(QaDataSet.RowingWithLaps).activities.first()
        assertEquals(SyntheticActivityKind.IndoorRowing, rowing.type)
        assertEquals(2_300 / 565.0, rowing.listItem(ZoneOffset.UTC).averageSpeedMps!!, 1e-9)
        assertEquals("fit_rowing_laps_synthetic.zip", rowing.type.fitFixture)
        // The walk that went indoors has a FIT file of its own; older walks keep their sport's.
        val walks = account(QaDataSet.WalkWithIndoorLaps).activities
            .filter { it.type == SyntheticActivityKind.Walking }
        assertEquals("fit_walk_indoor_synthetic.zip", walks.first().fitFixture)
        assertEquals(walks.first(), account(QaDataSet.WalkWithIndoorLaps).activities.first())
        assertTrue(walks.drop(1).all { it.fitFixture == it.type.fitFixture })
        // The yard pool is the newest swim's alone; older swims stay in a 25 m pool.
        val swims = account(QaDataSet.YardPoolSwim).activities
            .filter { it.type == SyntheticActivityKind.LapSwimming }
        assertEquals("fit_pool_yards_synthetic.zip", swims.first().fitFixture)
        assertEquals(1_371.6, swims.first().distanceMeters!!, 1e-9)
        assertEquals(swims.first(), account(QaDataSet.YardPoolSwim).activities.first())
        assertTrue(swims.drop(1).all { it.fitFixture == it.type.fitFixture })
    }

    /** The boat is faster than every wave, as Garmin's top speed is the whole recording's. */
    @Test
    fun aSessionIsAtLeastAsFastAsItsWaves() {
        account(QaDataSet.ThreeWakesurfSessions).activities.take(3).forEach { session ->
            val file = checkNotNull(javaClass.classLoader)
                .getResource("fixtures/${session.fitFixture}").readBytes()
            val waves = FitRuns.fromFit(checkNotNull(FitRuns.fitBytes(file.inputStream())))
            val top = checkNotNull(session.listItem(zone).maxSpeed)
            assertTrue("$top, ${waves.maxSpeed}", top >= checkNotNull(waves.maxSpeed))
        }
    }

    /** The average in the header of a pace or speed chart lies between its lowest and highest. */
    @Test
    fun theAverageOfANewestActivityLiesInTheRangeOfItsFile() {
        val shown = QaDataSet.entries.filter { set ->
            val account = account(set)
            val newest = account.activities.firstOrNull() ?: return@filter false
            val file = javaClass.classLoader?.getResource("fixtures/${newest.fitFixture}")
                ?: return@filter false
            val runs = FitRuns.fromFit(
                checkNotNull(FitRuns.fitBytes(file.readBytes().inputStream())),
            )
            val ui = buildActivityDetailUi(account.activityModel(newest), null, null, runs)
            val chart = ui.charts?.session?.charts
                ?.find { it.metric == ChartMetric.Pace || it.metric == ChartMetric.Speed }
                ?: return@filter false
            // As written: a pace in seconds, a speed with one decimal.
            val scale = if (chart.metric == ChartMetric.Pace) 60 else 10
            val (low, average, high) =
                listOf(chart.min, chart.avg, chart.max).map { (it * scale).roundToInt() }
            assertTrue("${set.key}: $low, $average, $high", average in low..high)
            true
        }
        assertTrue(
            "$shown",
            shown.containsAll(
                listOf(
                    QaDataSet.RunWithLaps,
                    QaDataSet.RoadRide,
                    QaDataSet.HikeWithSplits,
                    QaDataSet.WalkWithIndoorLaps,
                    QaDataSet.LongActivity,
                ),
            ),
        )
    }

    /** Two or three wakesurf sessions in a row on the newest day, which the Share screen joins. */
    @Test
    fun theNewestDayCanHoldAnOuting() {
        mapOf(
            QaDataSet.TwoWakesurfSessions to 2,
            QaDataSet.ThreeWakesurfSessions to 3,
        ).forEach { (set, count) ->
            // Before the last session is over the newest outing is yesterday's.
            listOf(noon, noon.withHour(9)).forEach { now ->
                val account = account(set, now)
                val newest = account.activities.first()
                assertTrue(newest.start.plusSeconds(newest.durationSeconds.toLong()) < now)
                val items = account.activities.take(5).map(account::listItem)
                val outing = account.activities.take(count).map { it.id }.reversed()
                assertEquals(set.key, outing, outingOf(newest.id, items))
                assertEquals(
                    count,
                    account.activities.take(count).map {
                        it.fitFixture
                    }.toSet().size,
                )
            }
        }
        assertEquals(1, newestSessions(QaDataSet.WakesurfSession))
    }

    @Test
    fun activitiesAreMadeUp() {
        val account = account(QaDataSet.TypicalDay)
        account.activities.forEach {
            assertTrue(
                it.id in
                    SyntheticAccount.FIRST_ACTIVITY_ID..SyntheticAccount.FIRST_ACTIVITY_ID + 2_000,
            )
            val model = account.activityModel(it)
            assertNull("no start position, so no track", model.summaryDTO?.startLatitude)
            assertNull(model.locationName)
        }
        assertEquals(
            SyntheticActivityKind.ROTATION.toSet(),
            account.activities.map {
                it.type
            }.toSet(),
        )
    }

    /** What the list and Me show of these data sets follows from the sports of the last weeks. */
    @Test
    fun theSportsOfTheDataSetsAreCurrentOrOver() {
        fun sports(dataSet: QaDataSet) = account(dataSet).let { account ->
            val index = account.activities.map { IndexedActivity.from(account.listItem(it)) }
            SportsInUse.of(index, account.today)
        }
        assertEquals(ActivityGroup.entries.toSet(), sports(QaDataSet.EverySport).now.toSet())
        assertEquals(
            listOf(ActivityGroup.StrengthCardio, ActivityGroup.Bike),
            sports(QaDataSet.PastSports).past.map { it.group },
        )
        assertTrue(sports(QaDataSet.TypicalDay).past.isEmpty())
        assertEquals(listOf(ActivityGroup.WaterSports), sports(QaDataSet.OneSport).now)
    }

    @Test
    fun theUnusualActivitiesAreBareShortAndLong() {
        val account = account(QaDataSet.UnusualActivities)
        val (bare, short, long) = account.activities.take(3).map(account::listItem)
        assertNull(bare.activityName)
        assertNull(bare.duration)
        assertEquals(25.0, short.duration!!, 0.0)
        assertTrue(long.duration!! > 24 * 3_600)
    }

    @Test
    fun everySportHasItsSyntheticFitFixture() {
        SyntheticActivityKind.entries.forEach {
            assertNotNull(
                it.fitFixture,
                javaClass.classLoader?.getResource("fixtures/${it.fitFixture}"),
            )
        }
        QaDataSet.entries.mapNotNull(::newestFitFixture).forEach {
            assertNotNull(it, javaClass.classLoader?.getResource("fixtures/$it"))
        }
    }
}
