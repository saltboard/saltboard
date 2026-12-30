// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import io.github.saltboard.core.metric.averageSpeedMps
import io.github.saltboard.core.metric.movingSeconds
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.fit.FitParser
import io.github.saltboard.data.fit.FitRuns
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The numbers in the README's pictures are those of an ordinary active amateur, and one day says
 * the same everywhere: its totals hold what its activities bring.
 */
class SyntheticTrainingTest {
    private val zone = ZoneId.of("UTC")
    private val firstOfYear = LocalDate.of(2031, 1, 1)
    private val year = DateRange(firstOfYear, firstOfYear.plusDays(364)).days()

    private fun account(set: QaDataSet, date: LocalDate, seed: Long = 0) =
        SyntheticAccount(set, date.atTime(PICTURE), zone, seed)

    /** What a reader who trains takes for true: speed (m/s), distance (km), heart and calories. */
    private class Believable(
        val speed: ClosedFloatingPointRange<Double>?,
        val km: ClosedFloatingPointRange<Double>?,
        val heartRate: IntRange,
        val kcalPerHour: IntRange,
        val climbPerKm: ClosedFloatingPointRange<Double>? = null,
    )

    private val believable = mapOf(
        SyntheticActivityKind.Running to
            Believable(1_000 / 380.0..1_000 / 320.0, 4.0..12.0, 140..162, 690..860, 2.0..12.0),
        SyntheticActivityKind.Walking to
            Believable(1_000 / 800.0..1_000 / 600.0, 2.0..7.0, 85..115, 200..350, 1.0..10.0),
        SyntheticActivityKind.Hiking to
            Believable(1_000 / 1_080.0..1_000 / 780.0, 3.0..13.0, 105..145, 300..500, 10.0..40.0),
        SyntheticActivityKind.Cycling to
            Believable(24 / 3.6..29 / 3.6, 25.0..60.0, 120..150, 450..700, 3.0..12.0),
        SyntheticActivityKind.LapSwimming to
            Believable(100 / 140.0..100 / 110.0, 1.0..2.5, 115..145, 400..650),
        SyntheticActivityKind.OpenWater to
            Believable(100 / 140.0..100 / 110.0, 1.0..2.5, 115..145, 400..650),
        SyntheticActivityKind.IndoorRowing to
            Believable(500 / 140.0..500 / 120.0, 2.0..10.0, 135..160, 500..750),
        SyntheticActivityKind.Wakesurfing to
            Believable(2.4..3.0, 5.0..12.0, 95..120, 250..450),
        SyntheticActivityKind.Skiing to Believable(2.5..3.5, 14.0..36.0, 100..130, 250..450),
        SyntheticActivityKind.Strength to Believable(null, null, 100..125, 250..420),
    )

    /** The week of the list's picture on every day of a year, and three years of everyday sport. */
    private fun shown(): List<SyntheticActivity> =
        year.flatMap { account(QaDataSet.EverySport, it).activities.take(7) } +
            listOf(QaDataSet.RoadRide, QaDataSet.OpenWaterSwim, QaDataSet.PastSports).flatMap {
                account(it, year.last()).activities
            }

    @Test
    fun everySportIsThatOfAnAmateur() {
        val shown = shown()
        assertEquals(SyntheticActivityKind.entries.toSet(), shown.map { it.type }.toSet())
        shown.forEach { activity ->
            val range = believable.getValue(activity.type)
            val item = activity.listItem(zone)
            val what = "$activity"
            assertWithin(what, range.speed, item.averageSpeedMps)
            assertWithin(what, range.km, item.distance?.div(1_000))
            // Some files lend a sport another one's heart rate; the test below is about them.
            if (activity.fileHeartRate == null || activity.type in OWN_FILE) {
                assertTrue(what, item.averageHR!!.toInt() in range.heartRate)
                assertTrue(what, item.maxHR!! - item.averageHR in 5.0..20.0)
            }
            val hours = item.movingSeconds?.div(3_600) ?: (activity.durationSeconds / 4_000)
            assertTrue(what, (item.calories!! / hours).toInt() in range.kcalPerHour)
            val climb = item.elevationGain?.let { it * 1_000 / item.distance!! }
            assertWithin(what, range.climbPerKm, climb)
        }
    }

    private fun assertWithin(
        what: String,
        range: ClosedFloatingPointRange<Double>?,
        value: Double?,
    ) {
        assertEquals(what, range == null, value == null)
        if (range == null || value == null) return
        assertTrue("$value: $what", value in range.start - EPS..range.endInclusive + EPS)
    }

    /** Neither every run nor every day is the same. */
    @Test
    fun theSessionsOfASportDiffer() {
        val shown = account(QaDataSet.TypicalDay, year.last()).activities
        shown.groupBy { it.type }.forEach { (kind, all) ->
            assertTrue("$kind", all.map { it.durationSeconds.toInt() }.toSet().size > 10)
            assertTrue("$kind", all.map { it.averageHr }.toSet().size > 5)
        }
        assertTrue(shown.map { it.start.toLocalTime() }.toSet().size > 100)
    }

    /**
     * A person starts after the night, in the morning or evening of a weekday and by day at the
     * weekend, and the name says so.
     */
    @Test
    fun theStartFitsTheDayAndTheName() {
        val account = account(QaDataSet.TypicalDay, year.last())
        val nights = account.sleepSummaries(DateRange(account.firstDay, account.today))
            .associate { it.calendarDate to it.sleepEndTimestampLocal!! }
        val parts = account.activities.mapNotNull { activity ->
            val start = activity.start
            val awake = nights.getValue("${start.toLocalDate()}")
            assertTrue("$activity", start.toInstant(ZoneOffset.UTC).toEpochMilli() > awake)
            assertTrue("$activity", start.hour in 7..19)
            val weekend = start.dayOfWeek.value >= 6
            assertTrue("$activity", !weekend || start.hour < 16)
            val part = when (start.hour) {
                in 0..11 -> "Morning"
                in 12..16 -> "Afternoon"
                else -> "Evening"
            }
            val named = when (activity.type) {
                SyntheticActivityKind.Running -> "$part run"
                SyntheticActivityKind.Walking -> "$part walk"
                else -> return@mapNotNull null
            }
            assertEquals(named, activity.name)
            part
        }
        assertEquals(setOf("Morning", "Afternoon", "Evening"), parts.toSet())
    }

    /** Whatever the sport, today has an activity when the pictures are taken, and it is over. */
    @Test
    fun todaysActivityIsOverInThePictures() {
        QaDataSet.entries.filter { it !in setOf(QaDataSet.EmptyAccount, QaDataSet.LongActivity) }
            .forEach { set ->
                year.filter { it.dayOfMonth % 3 == 0 }.forEach { date ->
                    val newest = account(set, date).activities.first()
                    assertEquals("$set", date, newest.start.toLocalDate())
                    val end = newest.start.plusSeconds(newest.durationSeconds.toLong())
                    assertTrue("$set, $newest", end < date.atTime(PICTURE))
                }
            }
    }

    @Test
    fun aDayHoldsItsActivities() {
        val sets = listOf(
            QaDataSet.TypicalDay,
            QaDataSet.EverySport,
            QaDataSet.ChangingMonths,
            QaDataSet.ThreeWakesurfSessions,
        )
        for (set in sets) {
            for (seed in listOf(0L, 7L, 1_234L)) {
                val account = account(set, year.last(), seed = seed)
                val days = account.activities.groupBy { it.start.toLocalDate() }
                assertTrue(account.today in days)
                days.forEach { (date, all) -> assertHolds(account, date, all) }
            }
        }
    }

    private fun assertHolds(
        account: SyntheticAccount,
        date: LocalDate,
        activities: List<SyntheticActivity>,
    ) {
        val day = checkNotNull(account.dailySummary(date))
        val range = account.dailySummaries(DateRange.day(date)).single()
        val what = "$date, $activities"
        val onFoot = activities.filter { it.type in ON_FOOT }
        val meters = onFoot.sumOf { it.distanceMeters!! }
        assertTrue(what, day.totalDistanceMeters!! >= meters)
        // A step is at most 1.05 m, also in a run.
        assertTrue(what, day.totalSteps!! >= meters / 1.05)
        assertTrue(what, day.floorsAscended!! >= onFoot.sumOf { it.climbMeters!! } / 3 - 1)
        assertTrue(what, day.activeKilocalories!! >= activities.sumOf { it.kcal })
        assertTrue(what, day.moderateIntensityMinutes!! >= activities.sumOf { it.moderateMinutes })
        assertTrue(what, day.vigorousIntensityMinutes!! >= activities.sumOf { it.vigorousMinutes })
        assertTrue(what, day.maxHeartRate!! >= activities.last().maxHr)
        assertEquals(what, day.totalSteps.toDouble(), range.movement?.steps?.value)
        assertEquals(what, day.floorsAscended, range.movement?.floorsAscended?.value)
        assertEquals(what, day.activeKilocalories, range.calories?.burnedActive)
    }

    /** The day's curve is as high in an activity as the activity says. */
    @Test
    fun theHeartRateOfTheDayRisesInItsActivity() {
        val account = account(QaDataSet.TypicalDay, year.last())
        account.activities.take(60).forEach { activity ->
            val end = activity.start.plusSeconds(activity.durationSeconds.toLong())
            val during = account.heartRate(activity.start.toLocalDate())!!.heartRateValues!!
                .map { it[0].toString().toLong() to it[1].toString().toInt() }
                .filter { (at, _) ->
                    at >= activity.start.toInstant(ZoneOffset.UTC).toEpochMilli() &&
                        at < end.toInstant(ZoneOffset.UTC).toEpochMilli()
                }
                .map { (_, bpm) -> bpm }
            val average = during.average()
            assertTrue("$activity: $average", abs(average - activity.averageHr) < 6)
        }
    }

    /** The Body Battery falls faster in the activity than in the hours after it. */
    @Test
    fun theBodyBatteryFallsInTheActivity() {
        year.take(60).forEach { date ->
            val account = account(QaDataSet.EverySport, date)
            val levels = account.bodyBattery(DateRange.day(date)).single()
                .bodyBatteryValuesArray!!.map { it[1].toString().toInt() }
            assertEquals("$date", account.bodyBatteryHigh(date), levels.max())
            val hour = account.activities.first().start.hour
            val during = levels[hour] - levels[hour + 1]
            val after = levels[13] - levels[14]
            assertTrue("$date: $levels", during > after)
            val now = account.dailySummary(date)!!.bodyBatteryMostRecentValue!!
            assertTrue("$date: $levels, $now", levels.last() >= now)
        }
    }

    /** Today is close to its goal, and a month has days at the goal and some below it. */
    @Test
    fun theGoalsOfThePicturesStayInReach() {
        year.forEach { date ->
            val steps = account(QaDataSet.EverySport, date).dailySummary(date)!!.totalSteps!!
            assertTrue("$date: $steps", steps in 6_000..9_500)
        }
        val account = account(QaDataSet.TypicalDay, year.last())
        year.dropLast(1).chunked(30).filter { it.size == 30 }.forEach { month ->
            val met = month.count { account.steps(it) >= 8_000 }
            assertTrue("${month.first()}: $met", met in 18..29)
        }
    }

    @Test
    fun theSameDayGivesTheSameActivities() {
        val date = year.last()
        assertEquals(
            account(QaDataSet.EverySport, date).activities,
            account(QaDataSet.EverySport, date).activities,
        )
        // Seen a day later, what is over stays as it was.
        val later = account(QaDataSet.TypicalDay, date.plusDays(1)).activities
            .associate { it.start.toLocalDate() to it.copy(id = 0) }
        account(QaDataSet.TypicalDay, date).activities.drop(1)
            .filter { it.start.toLocalDate() in later }
            .forEach { assertEquals(later[it.start.toLocalDate()], it.copy(id = 0)) }
    }

    /** The page of an activity shows its summary over the heart rate chart of its file. */
    @Test
    fun theHeartRateIsThatOfTheFile() {
        val shown = QaDataSet.entries.map { it to account(it, year.last()) } +
            (QaDataSet.WakesurfSession to townSession())
        val compared = shown.filter { (set, account) ->
            val newest = account.activities.take(newestSessions(set))
            newest.map { compareHeartRate("$set", it) }.any { it }
        }.map { (set, _) -> set }
        val expected = listOf(
            QaDataSet.RunWithLaps,
            QaDataSet.RoadRide,
            QaDataSet.HikeWithSplits,
            QaDataSet.WalkWithIndoorLaps,
            QaDataSet.StrengthWorkout,
            QaDataSet.SkiingDay,
            QaDataSet.OpenWaterSwim,
            QaDataSet.ThreeWakesurfSessions,
        )
        assertTrue("$compared", compared.containsAll(expected))
        val sessions = compared.count { it == QaDataSet.WakesurfSession }
        assertEquals("with and without the town", 2, sessions)
    }

    private fun townSession() = SyntheticAccount(
        QaDataSet.WakesurfSession,
        year.last().atTime(PICTURE),
        zone,
        inTown = true,
    )

    /** Compares [activity] with the records of its file; false without a heart rate in them. */
    private fun compareHeartRate(what: String, activity: SyntheticActivity): Boolean {
        val beats = records(activity).mapNotNull { it[RECORD_HEART_RATE]?.toDouble() }
        if (beats.isEmpty()) return false
        val item = activity.listItem(zone)
        assertEquals(what, beats.average(), item.averageHR!!, 0.6)
        assertEquals(what, beats.max(), item.maxHR!!, 0.0)
        return true
    }

    private fun fitBytes(activity: SyntheticActivity): ByteArray? =
        javaClass.classLoader?.getResource("fixtures/${activity.fitFixture}")
            ?.openStream()?.use { FitRuns.fitBytes(it) }

    private fun records(activity: SyntheticActivity): List<FitParser.Message> =
        fitBytes(activity)?.let { FitParser(setOf(RECORD)).parse(it) }.orEmpty()

    @Test
    fun theTopSpeedOfTheRideIsThatOfItsFile() {
        val ride = account(QaDataSet.RoadRide, year.last()).activities.first()
        val top = records(ride).mapNotNull { it[RECORD_SPEED] }.max() / 1_000.0
        assertEquals(top, ride.listItem(zone).maxSpeed!!, 0.001)
    }

    /** The longer a lap of the run, the more it burns, and all laps burn what the run does. */
    @Test
    fun theLapsOfTheRunShareItsCalories() {
        val run = account(QaDataSet.RunWithLaps, year.last()).activities.first()
        val laps = FitRuns.fromFit(checkNotNull(fitBytes(run))).laps
        assertEquals(run.kcal, laps.sumOf { it.calories!! }.toDouble(), 0.01)
        laps.forEach {
            val share = run.kcal * it.distanceMeters!! / run.distanceMeters!!
            assertEquals("lap ${it.number}", share, it.calories!!.toDouble(), 1.0)
        }
    }

    /** The laps in the file of a newest activity add up to its distance and time in motion. */
    @Test
    fun theLapsOfTheFileAddUpToTheActivity() {
        val sets = listOf(
            QaDataSet.RunWithLaps,
            QaDataSet.RoadRide,
            QaDataSet.PoolSwim,
            QaDataSet.RowingWithLaps,
            QaDataSet.WalkWithIndoorLaps,
        )
        for (set in sets) {
            val newest = account(set, year.last()).activities.first()
            val laps = FitRuns.fromFit(checkNotNull(fitBytes(newest))).laps
                .filter { (it.distanceMeters ?: 0.0) > 0 }
            val item = newest.listItem(zone)
            assertEquals("$set", item.distance!!, laps.sumOf { it.distanceMeters!! }, 2.0)
            assertEquals("$set", item.movingSeconds!!, laps.sumOf { it.timerSeconds!! }, 2.0)
        }
    }

    private companion object {
        /** When the pictures of the README are taken. */
        val PICTURE: LocalTime = LocalTime.of(15, 30)
        const val EPS = 1e-6

        /** The FIT message of a record and two of its fields. */
        const val RECORD = 20
        const val RECORD_HEART_RATE = 3
        const val RECORD_SPEED = 73

        /** The sports whose file is made for them, with a believable heart rate. */
        val OWN_FILE = setOf(SyntheticActivityKind.Running, SyntheticActivityKind.Cycling)
        val ON_FOOT = setOf(
            SyntheticActivityKind.Running,
            SyntheticActivityKind.Walking,
            SyntheticActivityKind.Hiking,
        )
    }
}
