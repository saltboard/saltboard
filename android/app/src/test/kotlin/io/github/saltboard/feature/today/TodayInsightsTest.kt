// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import io.github.saltboard.core.ui.theme.ActivityGroup
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TodayInsightsTest {
    // 2026-12-03 is a Thursday.
    private val thursday = LocalDate.parse("2026-12-03")

    private fun input(
        date: LocalDate = thursday,
        rhr: List<Int?> = listOf(55, 55, 55),
        rhrBase: Double? = 55.0,
        hrvStatus: String? = "BALANCED",
        hrvLastNight: Int? = 60,
        hrvLow: Int? = 50,
        sleep: Int? = 8 * 3600,
        sleep7: List<Int> = List(7) { 8 * 3600 },
        week: Int? = 100,
        stress: List<Int?> = listOf(30, 30, 30),
        stressBase: Double? = 30.0,
        activities: List<InsightActivity> = emptyList(),
    ) =
        InsightInput(date, rhr, rhrBase, hrvStatus, hrvLastNight, hrvLow, sleep, sleep7, week, stress, stressBase, activities)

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
        assertFalse(InsightRule.R3 in rules(input(sleep = null)))
        val short = 6 * 3600 + 30 * 60
        assertTrue(InsightRule.R4 in rules(input(sleep7 = listOf(short, short, short, 8 * 3600))))
        assertFalse(InsightRule.R4 in rules(input(sleep7 = listOf(short, short, 8 * 3600))))
    }

    @Test
    fun intensityMinuteRules() {
        assertTrue(InsightRule.R5 in rules(input(week = 150)))
        val r6 = TodayInsights.allFiring(input(week = 60)).first { it.rule == InsightRule.R6 }
        assertEquals(90, r6.minutesToGo)
        // Wednesday: too early for R6.
        assertFalse(InsightRule.R6 in rules(input(date = thursday.minusDays(1), week = 10)))
        // 75 or more: no nudge.
        assertFalse(InsightRule.R6 in rules(input(week = 75)))
        // Sunday with 0: 150 is not reachable in one day.
        assertFalse(InsightRule.R6 in rules(input(date = thursday.plusDays(3), week = 0)))
        assertTrue(rules(input(week = null)).none { it == InsightRule.R5 || it == InsightRule.R6 })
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

    @Test
    fun atMostTwoAttentionFirst() {
        val shown = TodayInsights.evaluate(
            input(
                rhr = listOf(62, 62, 62),
                hrvStatus = "LOW",
                sleep = 5 * 3600,
                week = 160,
                stress = listOf(45, 45, 45),
            ),
        )
        assertEquals(2, shown.size)
        assertTrue(shown.all { it.severity == InsightSeverity.Attention })
    }

    @Test
    fun baselineNeedsFourteenValidDays() {
        assertNull(Baselines.mean(List(13) { 50.0 } + List(15) { null }))
        assertEquals(50.0, Baselines.mean(List(14) { 50.0 } + List(14) { null })!!, 1e-9)
    }

    @Test
    fun trendThresholdsAndDirection() {
        val rhrUp = Trends.compare(58.0, 54.0, 3.0, higherIsBetter = false)!!
        assertEquals(TrendDirection.Up, rhrUp.direction)
        assertEquals(false, rhrUp.favorable)
        val same = Trends.compare(56.0, 54.0, 3.0, higherIsBetter = false)!!
        assertEquals(TrendDirection.Same, same.direction)
        assertNull(same.favorable)
        val steps = Trends.comparePercent(11_500.0, 10_000.0, 10.0, higherIsBetter = true)!!
        assertEquals(TrendDirection.Up, steps.direction)
        assertEquals(15.0, steps.delta, 1e-9)
        assertEquals(true, steps.favorable)
        assertNull(Trends.compare(null, 54.0, 3.0, false))
    }
}
