// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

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
    fun fourTabs() {
        assertEquals(
            listOf("Today", "Week", "Month", "Activities"),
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
        assertEquals(TopLevelDestination.Today, LaunchPolicy.startTab("Trends"))
        assertEquals(TopLevelDestination.Today, LaunchPolicy.startTab("month"))
    }

    @Test
    fun anExplicitRequestWinsOverTheStoredTab() {
        assertEquals(
            TopLevelDestination.Today,
            LaunchPolicy.startTab("Activities", requested = TopLevelDestination.Today),
        )
        assertEquals(
            TopLevelDestination.Week,
            LaunchPolicy.startTab(null, requested = TopLevelDestination.Week),
        )
    }

    @Test
    fun onlyTabRootsChangeTheStoredTab() {
        assertEquals("Activities", LaunchPolicy.tabToStore(TopLevelDestination.Activities))
        // Login, a metric detail, Settings: keep what is stored.
        assertNull(LaunchPolicy.tabToStore(null))
    }
}
