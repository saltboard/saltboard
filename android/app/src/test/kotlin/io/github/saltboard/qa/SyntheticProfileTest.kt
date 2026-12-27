// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import io.github.saltboard.core.time.DateRange
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The seed and explicit values of the synthetic data (#187): a seed gives the same numbers again,
 * another seed other plausible numbers within the panel's ranges and relations, and explicit
 * values replace the computed ones on every day.
 */
class SyntheticProfileTest {
    private val noon = LocalDateTime.parse("2031-03-11T12:00:00")
    private val zone = ZoneId.of("Europe/Warsaw")
    private val today = noon.toLocalDate()
    private val month = DateRange(today.minusDays(29), today)

    private fun account(seed: Long = 0, values: String = "") =
        SyntheticAccount(QaDataSet.TypicalDay, noon, zone, seed, QaValues.parse(values))

    @Test
    fun seedZeroIsTheAccountOfTheDate() {
        assertEquals(SyntheticProfile.DEFAULT, account(0).profile)
        assertEquals(
            SyntheticAccount(QaDataSet.TypicalDay, noon, zone).dailySummaries(month),
            account(0).dailySummaries(month),
        )
    }

    @Test
    fun theSameSeedGivesTheSameNumbers() {
        assertEquals(account(1234).dailySummaries(month), account(1234).dailySummaries(month))
        assertEquals(account(1234).sleepSummaries(month), account(1234).sleepSummaries(month))
        assertNotEquals(account(1234).dailySummaries(month), account(1235).dailySummaries(month))
        assertNotEquals(account(0).dailySummaries(month), account(1).dailySummaries(month))
    }

    @Test
    fun everySeedStaysInThePlausibleRanges() {
        val profiles = SEEDS.map { SyntheticProfile.of(it) }
        profiles.forEach {
            assertTrue("$it", it.baseSteps in SyntheticProfile.STEPS)
            assertTrue("$it", it.baseRestingHr in SyntheticProfile.RESTING_HR)
            assertTrue("$it", it.baseSleepSeconds in SyntheticProfile.SLEEP_SECONDS)
            assertTrue("$it", it.baseHrvMs in SyntheticProfile.HRV_MS)
            assertTrue("$it", it.vo2Max in SyntheticProfile.VO2_MAX)
            assertTrue("$it", it.weightGrams in SyntheticProfile.WEIGHT_GRAMS)
        }
        assertTrue("seeds vary the person", profiles.toSet().size > SEEDS.size / 2)
    }

    @Test
    fun everySeedKeepsTheRelations() {
        SEEDS.forEach { seed ->
            val account = account(seed)
            generateSequence(month.start) { it.plusDays(1) }
                .takeWhile { !it.isAfter(month.endInclusive) }
                .forEach { date -> assertRelations(account, date, "seed $seed, $date") }
        }
    }

    @Test
    fun everySeedKeepsTheBodyCompositionPlausible() {
        val default = account(0).weighIns(month)
        assertTrue(default.isNotEmpty())
        default.forEach { assertEquals(23.4, it.bmi!!, 0.0) }
        SEEDS.forEach { seed ->
            account(seed).weighIns(month).forEach {
                val what = "seed $seed, $it"
                val fat = checkNotNull(it.bodyFat)
                val lean = checkNotNull(it.weight) * (100 - fat) / 100
                assertTrue(what, checkNotNull(it.bmi) in 18.5..32.0)
                assertTrue(what, fat in 12.0..29.0)
                assertTrue(what, checkNotNull(it.bodyWater) in 47.0..62.0)
                // Muscle is part of the lean mass, about half to two thirds of it.
                assertTrue(what, checkNotNull(it.muscleMass) in lean * 0.5..lean * 0.66)
            }
        }
    }

    private fun assertRelations(account: SyntheticAccount, date: LocalDate, what: String) {
        val day = checkNotNull(account.dailySummary(date))
        val sleep = checkNotNull(account.sleep(date))
        val resting = checkNotNull(day.restingHeartRate)
        assertTrue(what, resting in 40..80)
        assertTrue(what, checkNotNull(day.minHeartRate) < resting)
        assertTrue(what, checkNotNull(sleep.avgHeartRate) > resting)
        assertTrue(what, checkNotNull(day.maxHeartRate) >= resting + 20)
        val asleep = checkNotNull(sleep.sleepTimeSeconds)
        assertTrue(what, asleep in 5 * HOUR + HOUR / 2..9 * HOUR)
        assertEquals(
            what,
            asleep,
            checkNotNull(sleep.deepSleepSeconds) + checkNotNull(sleep.lightSleepSeconds) +
                checkNotNull(sleep.remSleepSeconds),
        )
        assertTrue(what, checkNotNull(day.bodyBatteryLowestValue) <= day.bodyBatteryHighestValue!!)
        assertTrue(what, checkNotNull(day.maxStressLevel) in day.averageStressLevel!!..100)
        val hrv = checkNotNull(account.hrv(date)?.hrvSummary)
        assertTrue(what, checkNotNull(hrv.lastNightAvg) in 25..82)
        val baseline = checkNotNull(hrv.baseline)
        assertTrue(what, baseline.lowUpper!! < baseline.balancedLow!!)
        assertTrue(what, baseline.balancedLow!! < baseline.balancedUpper!!)
    }

    @Test
    fun explicitValuesKeepTheRelationsAtBothEndsOfTheirRanges() {
        val ends = QaValue.entries.flatMap { value ->
            listOf(value.range.start, value.range.endInclusive).map {
                "${value.key}=${it.toLong()}"
            }
        } + listOf(
            "body_battery_high=0, body_battery_low=0",
            "body_battery_high=100, body_battery_low=100",
            "resting_hr=200, hrv_ms=300, spo2=50, stress=100",
        )
        ends.forEach { values ->
            val account = account(values = values)
            assertConsistent(account, today, values)
            assertConsistent(account, today.minusDays(1), values)
        }
    }

    @Test
    fun theHrvStatusFollowsAGivenValue() {
        // The default band is 38 (low upper), 42 and 60 ms (balanced).
        mapOf(10 to "LOW", 40 to "UNBALANCED", 50 to "BALANCED", 120 to "UNBALANCED")
            .forEach { (ms, status) ->
                val hrv = checkNotNull(account(values = "hrv_ms=$ms").hrv(today)?.hrvSummary)
                assertEquals("hrv_ms=$ms", status, hrv.status)
                assertEquals(ms, hrv.weeklyAvg)
            }
        assertEquals("BALANCED", account().hrv(today)?.hrvSummary?.status)
    }

    @Test
    fun aGivenSpo2ReachesTheSleepCard() {
        val account = account(values = "spo2=80")
        val sleep = checkNotNull(account.sleep(today))
        val day = checkNotNull(account.dailySummary(today))
        assertEquals(79.0, sleep.averageSpO2Value!!, 0.0)
        assertTrue(checkNotNull(sleep.lowestSpO2Value) <= sleep.averageSpO2Value!!)
        assertTrue(checkNotNull(day.lowestSpo2) <= day.averageSpo2!!)
        val default = checkNotNull(account().sleep(today))
        assertEquals(95.0, default.averageSpO2Value!!, 0.0)
        assertEquals(90, default.lowestSpO2Value)
    }

    /** The relations that hold for any accepted value, however extreme. */
    private fun assertConsistent(account: SyntheticAccount, date: LocalDate, what: String) {
        val day = checkNotNull(account.dailySummary(date))
        val sleep = checkNotNull(account.sleep(date))
        val resting = checkNotNull(day.restingHeartRate)
        assertTrue(what, checkNotNull(day.minHeartRate) < resting)
        assertTrue(what, checkNotNull(sleep.avgHeartRate) > resting)
        val samples = checkNotNull(account.heartRate(date)?.heartRateValues)
            .map { it[1].toString().toInt() }
        assertTrue(what, samples.isNotEmpty())
        // The curve reaches the lowest and the highest value that every answer names.
        val extremes = samples.min() to samples.max()
        val curve = account.heartRate(date)
        assertEquals(what, extremes, curve?.minHeartRate to curve?.maxHeartRate)
        assertEquals(what, extremes, day.minHeartRate to day.maxHeartRate)
        val asleep = checkNotNull(sleep.sleepTimeSeconds)
        assertEquals(
            what,
            asleep,
            checkNotNull(sleep.deepSleepSeconds) + checkNotNull(sleep.lightSleepSeconds) +
                checkNotNull(sleep.remSleepSeconds),
        )
        val low = checkNotNull(day.bodyBatteryLowestValue)
        val high = checkNotNull(day.bodyBatteryHighestValue)
        assertTrue(what, low <= high)
        if (date ==
            today
        ) {
            assertTrue(what, checkNotNull(day.bodyBatteryMostRecentValue) in low..high)
        }
        assertTrue(what, checkNotNull(day.maxStressLevel) in day.averageStressLevel!!..100)
        assertTrue(what, checkNotNull(day.lowestSpo2) <= day.averageSpo2!!)
        assertTrue(what, checkNotNull(sleep.lowestSpO2Value) <= sleep.averageSpO2Value!!)
        val hrv = checkNotNull(account.hrv(date)?.hrvSummary)
        val band = checkNotNull(hrv.baseline)
        val weekly = checkNotNull(hrv.weeklyAvg)
        val expected = when {
            weekly < band.lowUpper!! -> "LOW"
            weekly in band.balancedLow!!..band.balancedUpper!! -> "BALANCED"
            else -> "UNBALANCED"
        }
        assertEquals(what, expected, hrv.status)
    }

    @Test
    fun explicitValuesReplaceEveryDay() {
        val account = account(
            values = "steps=123456, resting_hr=38, sleep_score=0, sleep_minutes=0, stress=100, " +
                "body_battery_high=5, spo2=80, weight_kg=150, vo2max=70.5",
        )
        val day = checkNotNull(account.dailySummary(today))
        assertEquals("today is not scaled by the time of day", 123_456, day.totalSteps)
        assertEquals(
            123_456.0,
            account.dailySummaries(month).first().movement?.steps?.value!!,
            0.0,
        )
        assertEquals(38, day.restingHeartRate)
        assertEquals(35, day.minHeartRate)
        assertTrue(checkNotNull(day.maxHeartRate) >= 58)
        assertEquals(100, day.averageStressLevel)
        assertEquals(100, day.maxStressLevel)
        assertEquals(5, day.bodyBatteryHighestValue)
        assertTrue(checkNotNull(day.bodyBatteryLowestValue) <= 5)
        assertTrue(checkNotNull(day.bodyBatteryMostRecentValue) <= 5)
        assertEquals(80.0, day.averageSpo2!!, 0.0)
        val sleep = checkNotNull(account.sleep(today))
        assertEquals(0, sleep.sleepTimeSeconds)
        assertEquals(0, sleep.sleepScores?.overall?.value)
        val all = DateRange(account.firstDay, today)
        account.weighIns(all).forEach { assertEquals(150_000.0, it.weight!!, 0.0) }
        account.maxMetrics(month).forEach {
            assertEquals(70.5, it.generic?.vo2MaxPreciseValue!!, 0.0)
        }
    }

    private companion object {
        val SEEDS = (1L..200L) + listOf(999_999_999L, 123_456_789L)
        const val HOUR = 3_600
    }
}
