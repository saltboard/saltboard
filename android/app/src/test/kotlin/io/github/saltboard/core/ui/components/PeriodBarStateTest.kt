// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The period top bar's state: values compare by content, freshness is hidden by default. */
class PeriodBarStateTest {
    @Test
    fun stateAndLabelsAreValues() {
        val state = PeriodBarState(
            title = "1 – 7 Dec",
            subtitle = "Week",
            order = 20_428L,
            isCurrent = true,
            canGoBack = true,
            canGoForward = false,
        )
        assertNull(state.freshness)
        assertEquals(state, state.copy())
        assertNotEquals(state, state.copy(freshness = "Updated 3 min ago"))

        val labels = PeriodBarLabels(
            openPicker = "Pick a week",
            previous = "Previous week",
            next = "Next week",
            goToCurrent = "This week",
        )
        assertEquals("Next week", labels.next)
        assertEquals(labels, labels.copy())
    }
}
