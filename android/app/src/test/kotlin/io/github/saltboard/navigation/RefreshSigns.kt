// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import io.github.saltboard.testing.settle
import io.github.saltboard.testing.settleUntil
import org.junit.Assert.assertEquals

/** What shows that a page refreshes: the indicator of pull-to-refresh, or the wavy bar. */
internal enum class RefreshSign { Pull, Bar }

/** Pulls the page on screen of [compose] and tells which [RefreshSign] it shows. */
internal class RefreshSigns(private val compose: AndroidComposeTestRule<*, ComponentActivity>) {
    /** The line under the title asks for the same refresh as the gesture. */
    fun pull() {
        compose.onNode(hasText("Data from Garmin", substring = true)).performClick()
    }

    /** Waits until exactly [expected] shows, and stays. */
    fun waitFor(vararg expected: RefreshSign) {
        val wanted = expected.toList()
        compose.settleUntil(SETTLE_STEPS, "$wanted, not ${shown()}") { shown() == wanted }
        compose.settle(SETTLE_STEPS)
        assertEquals(wanted, shown())
    }

    /** What moves without an end: the bar is as wide as the window, the indicator is not. */
    private fun shown(): List<RefreshSign> {
        val window = compose.onRoot().fetchSemanticsNode().size.width
        return compose.onAllNodes(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate))
            .fetchSemanticsNodes()
            .map { if (it.size.width == window) RefreshSign.Bar else RefreshSign.Pull }
    }

    private companion object {
        const val SETTLE_STEPS = 20
    }
}
