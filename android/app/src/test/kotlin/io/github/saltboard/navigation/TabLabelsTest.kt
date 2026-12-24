// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

/** The one size of all tab labels (android/docs/design.md §4.1), in px of a 100 % size of 12. */
class TabLabelsTest {
    @Test
    fun labelsThatFitKeepTheirSize() {
        assertEquals(1f, TabLabels.scale(room = 80f, widest = 80f, size = 24f, smallest = 11f), 0f)
    }

    @Test
    fun theWidestLabelDecidesTheSizeOfAll() {
        assertEquals(0.75f, TabLabels.scale(room = 90f, widest = 120f, size = 24f, 11f), 0.001f)
    }

    @Test
    fun aLabelNeverGetsSmallerThanTheSmallestSize() {
        assertEquals(11f / 24f, TabLabels.scale(room = 10f, widest = 120f, size = 24f, 11f), 0.001f)
        // A font size below 100 % is the person's choice: it is kept, never made larger.
        assertEquals(1f, TabLabels.scale(room = 10f, widest = 60f, size = 10f, smallest = 11f), 0f)
    }

    @Test
    fun theRoomIsTheTabsShareOfTheWindow() {
        val compact = NavigationSuiteType.ShortNavigationBarCompact
        val medium = NavigationSuiteType.ShortNavigationBarMedium
        // 4 dp free on each side.
        assertEquals(82.dp, TabLabels.room(compact, 360.dp, count = 4))
        // The icon stands beside the label.
        assertEquals(100.dp, TabLabels.room(medium, 640.dp, count = 4))
        // The rail does not grow with the window.
        val rail = NavigationSuiteType.WideNavigationRailCollapsed
        assertEquals(
            TabLabels.room(rail, 840.dp, count = 4),
            TabLabels.room(rail, 1200.dp, count = 4),
        )
    }
}
