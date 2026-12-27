// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import io.github.saltboard.feature.trends.TrendsPeriod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The relaunch rules of docs/ux-period-navigation.md 6. */
class LaunchPolicyTest {
    @Test
    fun aColdStartOpensTheTabShownLast() {
        TopLevelDestination.entries.forEach { tab ->
            assertEquals(tab, LaunchPolicy.startTab(tab.name))
        }
    }

    @Test
    fun theStoredNamesOfTheTabs() {
        assertEquals(
            listOf("Today", "Trends", "Activities", "Me"),
            TopLevelDestination.entries.map { it.name },
        )
    }

    @Test
    fun aStoredSnapshotTabOpensToday() {
        // A build with the Snapshot tab may have stored it as the last tab (#108).
        assertEquals(TopLevelDestination.Today, LaunchPolicy.startTab("Snapshot"))
    }

    @Test
    fun theFirstLaunchAndAnUnknownTabOpenToday() {
        assertEquals(TopLevelDestination.Today, LaunchPolicy.startTab(null))
        assertEquals(TopLevelDestination.Today, LaunchPolicy.startTab(""))
        // A tab renamed or removed in a later build.
        assertEquals(TopLevelDestination.Today, LaunchPolicy.startTab("month"))
    }

    /** A build with a tab for weeks and one for months stores their names. */
    @Test
    fun aStoredWeekOrMonthTabOpensTrendsWithThatLength() {
        TrendsPeriod.entries.forEach { length ->
            assertEquals(TopLevelDestination.Trends, LaunchPolicy.startTab(length.name))
            assertEquals(length, LaunchPolicy.trendsLength(stored = null, lastTab = length.name))
            // The tab was written by the build that ran last, so it is newer than a stored length.
            val stored = TrendsPeriod.entries.first { it != length }.name
            assertEquals(length, LaunchPolicy.trendsLength(stored, lastTab = length.name))
        }
        assertEquals(listOf("Week", "Month"), TrendsPeriod.entries.map { it.name })
    }

    @Test
    fun trendsOpensWithTheLengthShownLastWhicheverTabWas() {
        listOf("Trends", "Today", "Activities", null).forEach { lastTab ->
            assertEquals(TrendsPeriod.Month, LaunchPolicy.trendsLength("Month", lastTab))
            assertEquals(TrendsPeriod.Week, LaunchPolicy.trendsLength("Week", lastTab))
            assertEquals(TrendsPeriod.Week, LaunchPolicy.trendsLength(null, lastTab))
            assertEquals(TrendsPeriod.Week, LaunchPolicy.trendsLength("Year", lastTab))
        }
    }

    @Test
    fun anExplicitRequestWinsOverTheStoredTab() {
        assertEquals(
            TopLevelDestination.Today,
            LaunchPolicy.startTab("Activities", requested = TopLevelDestination.Today),
        )
        assertEquals(
            TopLevelDestination.Trends,
            LaunchPolicy.startTab(null, requested = TopLevelDestination.Trends),
        )
    }

    @Test
    fun onlyTabRootsChangeTheStoredTab() {
        assertEquals("Activities", LaunchPolicy.tabToStore(TopLevelDestination.Activities))
        // Login, a metric detail, Settings: keep what is stored.
        assertNull(LaunchPolicy.tabToStore(null))
    }
}
