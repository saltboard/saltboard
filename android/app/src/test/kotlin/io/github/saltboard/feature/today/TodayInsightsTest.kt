// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import io.github.saltboard.core.metric.ActivityGroup
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TodayInsightsTest {
    private fun input(
        rhr: List<Int?> = listOf(55, 55, 55),
        rhrBase: Double? = 55.0,
        hrvStatus: String? = "BALANCED",
        hrvLastNight: Int? = 60,
        hrvLow: Int? = 50,
        sleep: Int? = 8 * 3600,
        sleep7: List<Int> = List(7) { 8 * 3600 },
        stress: List<Int?> = listOf(30, 30, 30),
        stressBase: Double? = 30.0,
        activities: List<InsightActivity> = emptyList(),
    ) = InsightInput(
        rhr, rhrBase, hrvStatus, hrvLastNight, hrvLow, sleep, sleep7, stress, stressBase,
        activities,
    )

    private fun rules(i: InsightInput) = TodayInsights.allFiring(i).map { it.rule }.toSet()

    @Test
    fun r1WhenRestingHrUpAndHrvLow() {
        assertTrue(
            InsightRule.R1 in rules(input(rhr = listOf(55, 55, 61), hrvStatus = "UNBALANCED")),
        )
        assertTrue(
            InsightRule.R1 in
                rules(input(rhr = listOf(55, 55, 60), hrvStatus = null, hrvLastNight = 40)),
        )
        assertFalse(InsightRule.R1 in rules(input(rhr = listOf(55, 55, 59), hrvStatus = "LOW")))
    }

    @Test
    fun r2NeedsThreeDaysAndHrvNotLow() {
        assertTrue(InsightRule.R2 in rules(input(rhr = listOf(60, 61, 62), hrvStatus = "BALANCED")))
        assertFalse(InsightRule.R2 in rules(input(rhr = listOf(null, 61, 62))))
        assertFalse(InsightRule.R2 in rules(input(rhr = listOf(60, 61, 62), hrvStatus = "POOR")))
    }

    @Test
    fun noBaselineNoRestingHrRules() {
        val r = rules(input(rhr = listOf(70, 70, 70), rhrBase = null, hrvStatus = "LOW"))
        assertFalse(InsightRule.R1 in r)
        assertFalse(InsightRule.R2 in r)
        assertFalse(InsightRule.R7 in r)
    }

    @Test
    fun sleepRules() {
        assertTrue(InsightRule.R3 in rules(input(sleep = 5 * 3600 + 59 * 60)))
        assertFalse(InsightRule.R3 in rules(input(sleep = 6 * 3600)))
        // 5:59:40 is shown as "6h 00m", 5:59:20 as "5h 59m".
        assertFalse(InsightRule.R3 in rules(input(sleep = 6 * 3600 - 20)))
        assertTrue(InsightRule.R3 in rules(input(sleep = 6 * 3600 - 40)))
        assertFalse(InsightRule.R3 in rules(input(sleep = null)))
        val short = 6 * 3600 + 30 * 60
        assertTrue(InsightRule.R4 in rules(input(sleep7 = listOf(short, short, short, 8 * 3600))))
        assertFalse(InsightRule.R4 in rules(input(sleep7 = listOf(short, short, 8 * 3600))))
    }

    @Test
    fun r7SteadyRecovery() {
        assertTrue(InsightRule.R7 in rules(input(rhr = listOf(54, 55, 53))))
        assertFalse(InsightRule.R7 in rules(input(rhr = listOf(54, 56, 53))))
        assertFalse(
            InsightRule.R7 in rules(input(rhr = listOf(54, 55, 53), hrvStatus = "UNBALANCED")),
        )
    }

    @Test
    fun r8HeatOnlyForLandActivitiesMidday() {
        val july = LocalDateTime.parse("2026-07-10T12:00")
        assertTrue(
            InsightRule.R8 in
                rules(input(activities = listOf(InsightActivity(ActivityGroup.Run, july)))),
        )
        assertFalse(
            InsightRule.R8 in
                rules(input(activities = listOf(InsightActivity(ActivityGroup.WaterSports, july)))),
        )
        assertFalse(
            InsightRule.R8 in
                rules(
                    input(
                        activities = listOf(InsightActivity(ActivityGroup.Run, july.withHour(7))),
                    ),
                ),
        )
        assertFalse(
            InsightRule.R8 in
                rules(
                    input(
                        activities = listOf(InsightActivity(ActivityGroup.Run, july.withMonth(12))),
                    ),
                ),
        )
    }

    @Test
    fun r10StressHigherThreeDays() {
        assertTrue(InsightRule.R10 in rules(input(stress = listOf(40, 41, 45))))
        assertFalse(InsightRule.R10 in rules(input(stress = listOf(40, 39, 45))))
    }

    /** Every rule has one card, and a card says only the most important of its rules. */
    @Test
    fun eachCardGetsOneLine() {
        val short = 5 * 3600
        val strained = TodayInsights.evaluate(
            input(
                rhr = listOf(62, 62, 62),
                hrvStatus = "LOW",
                sleep = short,
                sleep7 = List(4) { short },
                stress = listOf(45, 45, 45),
            ),
        )
        assertEquals(DayInsights(Insight(InsightRule.R3), Insight(InsightRule.R1)), strained)
        val steady = input(rhr = listOf(54, 55, 53))
        assertEquals(InsightRule.R7, TodayInsights.evaluate(steady).vitals?.rule)
        // "Steady" is not said over a stress that is higher than usual.
        val tense = input(rhr = listOf(54, 55, 53), stress = listOf(45, 45, 45))
        assertEquals(InsightRule.R10, TodayInsights.evaluate(tense).vitals?.rule)
        val usual = input(rhr = listOf(56, 56, 56))
        assertEquals(DayInsights(), TodayInsights.evaluate(usual))
    }

    @Test
    fun shortNightsAreCountedOverTheLastSeven() {
        val long = 8 * 3600
        val short = 6 * 3600 + 30 * 60
        val nights = listOf(short, short, short, long, long, short, long, short, long)
        val line = TodayInsights.evaluate(input(sleep7 = nights)).sleep
        // The first two of the nine nights are too old to count.
        assertEquals(Insight(InsightRule.R4, shortNights = 3), line)
    }

    @Test
    fun baselineNeedsFourteenValidDays() {
        assertNull(Baselines.mean(List(13) { 50.0 } + List(15) { null }))
        assertEquals(50.0, Baselines.mean(List(14) { 50.0 } + List(14) { null })!!, 1e-9)
    }

    @Test
    fun trendThresholdsAndDirection() {
        val rhrUp = Trends.compare(58.0, 54.0, 3.0)!!
        assertEquals(TrendDirection.Up, rhrUp.direction)
        val same = Trends.compare(56.0, 54.0, 3.0)!!
        assertEquals(TrendDirection.Same, same.direction)
        assertNull(Trends.compare(null, 54.0, 3.0))
    }
}
