// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activities

import io.github.saltboard.R
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.activityTypeNameRes
import io.github.saltboard.core.ui.humanizedTypeKey
import io.github.saltboard.data.activities.IndexedActivity
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivityFacetsTest {
    private val today = LocalDate.parse("2026-12-03")
    private var nextId = 1L

    private fun entries(
        type: String,
        dates: List<String>,
        durationS: Double = 3600.0,
        distanceM: Double? = 1000.0,
    ) = dates.map { IndexedActivity(nextId++, type, it, durationS, distanceM) }

    // His history: lots of walks, summer wakesurf, a few runs, one pool swim, one hike; nothing
    // else.
    private val history =
        entries("walking", List(6) { "2026-11-0${it + 1}" } + List(4) { "2025-03-1$it" }) +
            entries(
                "wakesurfing",
                listOf("2025-07-01", "2025-07-05", "2025-08-01", "2024-07-20"),
                distanceM = null,
            ) +
            entries("running", listOf("2026-10-01", "2024-05-05", "2024-05-06")) +
            entries("lap_swimming", listOf("2026-11-20"), distanceM = 1500.0) +
            entries("hiking", listOf("2023-09-09"))

    @Test
    fun typesComeFromHistoryOnlySortedByCountWithRareUnderMore() {
        val facets = buildFacets(history, complete = true, filter = ActivityFilter(), today = today)
        assertEquals(
            listOf("walking" to 10, "wakesurfing" to 4, "running" to 3),
            facets.types.map {
                it.type to
                    it.count
            },
        )
        assertEquals(setOf("lap_swimming", "hiking"), facets.moreTypes.map { it.type }.toSet())
        assertTrue(facets.moreTypes.all { it.count < RARE_BELOW })
    }

    @Test
    fun groupsOnlyWhenTheyBundleSeveralOfHisTypes() {
        val facets = buildFacets(history, complete = true, filter = ActivityFilter(), today = today)
        // Walk and hike holds walking + hiking; Run, Swim and Water sports hold one type each.
        assertEquals(listOf(GroupOption(ActivityGroup.Walk, 11)), facets.groups)
        // A group from Trends stays offered even if it holds one type.
        val fromWeek =
            buildFacets(history, true, ActivityFilter(groups = setOf(ActivityGroup.Run)), today)
        assertEquals(
            listOf(ActivityGroup.Walk, ActivityGroup.Run),
            fromWeek.groups.map {
                it.group
            },
        )
    }

    @Test
    fun indoorRowingAndEllipticalCountInStrengthAndCardioNotWaterSports() {
        // #170: a rowing machine and an elliptical are indoor cardio; rowing on water is not.
        val gym = entries("indoor_rowing", listOf("2026-11-10", "2026-11-12")) +
            entries("elliptical", listOf("2026-11-11")) +
            entries("strength_training", listOf("2026-11-13")) +
            entries("rowing", listOf("2026-08-01")) +
            entries("wakesurfing", listOf("2026-08-02"))
        val facets = buildFacets(gym, complete = true, filter = ActivityFilter(), today = today)
        val groups = (facets.groups + facets.past).associate { it.group to it.count }
        assertEquals(4, groups[ActivityGroup.StrengthCardio])
        assertEquals(2, groups[ActivityGroup.WaterSports])
        assertNull(groups[ActivityGroup.Other])

        val strength = ActivityFilter(groups = setOf(ActivityGroup.StrengthCardio))
        assertTrue(strength.matchesType("indoor_rowing"))
        assertTrue(strength.matchesType("elliptical"))
        assertFalse(strength.matchesType("rowing"))
    }

    @Test
    fun periodCountsHideTypesWithNoActivityInIt() {
        val filter = ActivityFilter(period = ActivityPeriod.ThisYear)
        val facets = buildFacets(history, complete = true, filter = filter, today = today)
        assertEquals(listOf("walking" to 6), facets.types.map { it.type to it.count })
        assertEquals(setOf("running", "lap_swimming"), facets.moreTypes.map { it.type }.toSet())
        // A selected type stays visible (to deselect it), even with nothing in the period.
        val selected = buildFacets(history, true, filter.toggleType("wakesurfing"), today)
        assertTrue(selected.types.any { it.type == "wakesurfing" && it.count == 0 })
    }

    @Test
    fun yearsAreHisYearsWithCountsForTheSelectedTypes() {
        val all = buildFacets(history, complete = true, filter = ActivityFilter(), today = today)
        assertEquals(
            listOf(2026 to 8, 2025 to 7, 2024 to 3, 2023 to 1),
            all.years.map {
                it.year to
                    it.count
            },
        )
        val surf = buildFacets(history, true, ActivityFilter(types = setOf("wakesurfing")), today)
        assertEquals(listOf(2025 to 3, 2024 to 1), surf.years.map { it.year to it.count })
    }

    @Test
    fun summaryOfTheFilteredSet() {
        val filter =
            ActivityFilter(groups = setOf(ActivityGroup.Walk), period = ActivityPeriod.Year(2025))
        val summary = buildFacets(
            history,
            complete = true,
            filter = filter,
            today = today,
        ).summary!!
        assertEquals(4, summary.count)
        assertEquals(4 * 3600.0, summary.durationS, 0.0)
        assertEquals(4000.0, summary.distanceM!!, 0.0)
        // No distance at all (wakesurf without GPS distance) -> no distance part.
        val surf = buildFacets(
            history,
            true,
            ActivityFilter(types = setOf("wakesurfing")),
            today,
        ).summary!!
        assertNull(surf.distanceM)
        assertTrue(surf.allInWater)
        // Wakesurf GPS distance is noise: left out even when the index has one
        // (ux-activities.md 5).
        val surfWithGps = listOf(
            IndexedActivity(100, "wakesurfing", "2026-11-02", 600.0, 1500.0, activeKcal = 80.0),
            IndexedActivity(101, "running", "2026-11-02", 1800.0, 5000.0, activeKcal = 300.0),
        )
        val mixed = buildFacets(surfWithGps, true, ActivityFilter(), today).summary!!
        assertEquals(5000.0, mixed.distanceM!!, 0.0)
        assertEquals(600.0, mixed.waterS, 0.0)
        assertEquals(380.0, mixed.activeKcal!!, 0.0)
    }

    /** The index is read newest first, so a period is whole long before the history is (#350). */
    @Test
    fun aPeriodHasItsTotalsOnceTheIndexReachesBackToIt() {
        fun summary(entries: List<IndexedActivity>, period: ActivityPeriod?) =
            buildFacets(entries, complete = false, ActivityFilter(period = period), today).summary
        val november = ActivityPeriod.Custom(
            DateRange(LocalDate.parse("2026-11-01"), LocalDate.parse("2026-11-30")),
        )
        assertEquals(7, summary(history, november)!!.count)
        // October has not been read: the first days of November may be missing.
        assertNull(summary(history.filter { it.date!! >= "2026-11-01" }, november))
        // One day before the period is not enough: an activity abroad can start on that day.
        val dayBefore = entries("running", listOf("2026-10-31"))
        assertNull(summary(history.filter { it.date!! >= "2026-11-01" } + dayBefore, november))
        // The whole history is never known before it was read to its end.
        assertNull(summary(history, period = null))
    }

    /** Those of the last 90 days by their time in them; the wakesurf of last summer waits. */
    @Test
    fun theChipsAreTheSportsOfTheLastWeeks() {
        val facets = buildFacets(history, complete = true, filter = ActivityFilter(), today = today)
        assertEquals(
            listOf(
                SportOption(ActivityGroup.Walk, 11 * 3600.0),
                SportOption(ActivityGroup.Run, 3 * 3600.0),
                SportOption(ActivityGroup.Swim, 3600.0),
            ),
            facets.sports,
        )
        assertEquals(19 * 3600.0, facets.allSeconds!!, 0.0)
        assertEquals(listOf(GroupOption(ActivityGroup.WaterSports, 4)), facets.past)
    }

    @Test
    fun aChosenSportKeepsItsChipWithoutAnActivityInThePeriod() {
        val filter = ActivityFilter(
            groups = setOf(ActivityGroup.Swim, ActivityGroup.WaterSports),
            period = ActivityPeriod.ThisWeek,
        )
        val facets = buildFacets(history, complete = true, filter = filter, today = today)
        assertEquals(listOf(SportOption(ActivityGroup.Swim, 0.0)), facets.sports)
        assertEquals(listOf(GroupOption(ActivityGroup.WaterSports, 0)), facets.past)
    }

    /** In a period that was over before the last weeks, "over by now" says nothing. */
    @Test
    fun aPastPeriodHasAChipForEverySport() {
        val filter = ActivityFilter(period = ActivityPeriod.Year(2025))
        val facets = buildFacets(history, complete = true, filter = filter, today = today)
        assertEquals(
            setOf(ActivityGroup.Walk, ActivityGroup.WaterSports),
            facets.sports.map { it.group }.toSet(),
        )
        assertTrue(facets.past.isEmpty())
    }

    @Test
    fun aMonthHasTheTotalsOfWhatTheListShowsInIt() {
        fun months(filter: ActivityFilter) = buildFacets(history, true, filter, today).months
        val november = months(ActivityFilter()).getValue(YearMonth.of(2026, 11))
        assertEquals(7, november.count)
        assertEquals(7 * 3600.0, november.durationS, 0.0)
        val walks = months(ActivityFilter(groups = setOf(ActivityGroup.Walk)))
        assertEquals(6, walks.getValue(YearMonth.of(2026, 11)).count)
        assertNull(walks[YearMonth.of(2026, 10)])
    }

    /** A month whose first days were not read yet has no totals, and no chip a time. */
    @Test
    fun anUnfinishedIndexNamesNoWrongTotal() {
        val read = history.filter { it.date!! >= "2026-10-01" }
        val facets = buildFacets(read, complete = false, filter = ActivityFilter(), today = today)
        assertEquals(setOf(YearMonth.of(2026, 11)), facets.months.keys)
        assertNull(facets.allSeconds)
        assertTrue(facets.sports.isNotEmpty() && facets.sports.all { it.seconds == null })
    }

    @Test
    fun requestRangeNarrowsToTheMatchingActivities() {
        // Still done: the end stays open for the next one.
        val swim = ActivityFilter(types = setOf("lap_swimming"))
        assertEquals(
            RequestRange.Range(DateRange(LocalDate.parse("2026-11-20"), today.plusDays(1))),
            requestRange(swim, history, complete = true, today = today),
        )
        // Over: nothing after the last one is read.
        val surf = ActivityFilter(types = setOf("wakesurfing"))
        val lastSurf = LocalDate.parse("2025-08-01")
        assertEquals(
            RequestRange.Range(DateRange(LocalDate.parse("2024-07-20"), lastSurf)),
            requestRange(surf, history, complete = true, today = today),
        )
        val surf2025 = surf.withPeriod(ActivityPeriod.Year(2025))
        assertEquals(
            RequestRange.Range(DateRange(LocalDate.parse("2025-07-01"), lastSurf)),
            requestRange(surf2025, history, complete = true, today = today),
        )
        // Also the oldest activity of all.
        val hike = LocalDate.parse("2023-09-09")
        assertEquals(
            RequestRange.Range(DateRange(hike, hike)),
            requestRange(ActivityFilter(types = setOf("hiking")), history, true, today),
        )
        // Nothing matches: no request at all.
        assertEquals(
            RequestRange.None,
            requestRange(surf.withPeriod(ActivityPeriod.ThisYear), history, true, today),
        )
        // No types, or an incomplete index: the period range as it is.
        assertEquals(RequestRange.Range(null), requestRange(ActivityFilter(), history, true, today))
        assertEquals(
            RequestRange.Range(null),
            requestRange(surf, history, complete = false, today = today),
        )
        // The oldest walk is the oldest activity of all: no narrowing needed.
        assertEquals(
            RequestRange.Range(null),
            requestRange(ActivityFilter(types = setOf("hiking", "walking")), history, true, today),
        )
    }

    @Test
    fun typeNamesComeFromStringResourcesWithAnEnglishFallback() {
        assertEquals(R.string.act_type_wakesurfing, activityTypeNameRes("wakesurfing"))
        assertEquals(R.string.act_type_lap_swimming, activityTypeNameRes("LAP_SWIMMING"))
        // Garmin's version suffixes do not hide a known type.
        assertEquals(R.string.act_type_wakeboarding, activityTypeNameRes("wakeboarding_v2"))
        assertEquals(
            R.string.act_type_resort_skiing_snowboarding,
            activityTypeNameRes("resort_skiing_snowboarding_ws"),
        )
        assertEquals(R.string.act_type_padel, activityTypeNameRes("paddelball"))
        // An unknown code is written as English words, never shown raw.
        assertNull(activityTypeNameRes("ice_skating"))
        assertEquals("Ice skating", humanizedTypeKey("ice_skating"))
        assertEquals("Ice skating", humanizedTypeKey("ice_skating_v2"))
        assertNull(humanizedTypeKey(""))
    }
}
