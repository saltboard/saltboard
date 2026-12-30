// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import io.github.saltboard.feature.activitydetail.SCOPE_CHIPS_TAG

/**
 * Selects a lap on the activity detail before the capture, the way a finger does: it brings the chip
 * of the n-th lap, split, interval or wave into view ([SCOPE_CHIPS_TAG]) and taps it. [settle] lets the
 * screen settle for a number of its steps (the test's clock). An activity without such an entry
 * fails the run with a [QaInputException].
 */
class QaLapSelector(private val compose: ComposeTestRule, private val settle: (Int) -> Unit) {
    /** Shows entry [lap] (1 = the first); the chip before it is the whole activity's. */
    fun select(lap: Int) {
        val row = compose.onAllNodesWithTag(SCOPE_CHIPS_TAG).fetchSemanticsNodes().firstOrNull()
            ?: throw QaInputException(
                "Lap $lap: the activity has no laps, splits or waves to select. Choose a data set " +
                    "whose newest activity has laps (walk-with-indoor-laps, run-with-laps).",
            )
        // The key of a chip is the number of its lap.
        val place = row.config[SemanticsProperties.IndexForKey]
        if (place(lap) < 0) {
            val laps = generateSequence(1) { it + 1 }.takeWhile { place(it) >= 0 }.count()
            throw QaInputException("Lap $lap: the activity has only $laps laps.")
        }
        compose.onNodeWithTag(SCOPE_CHIPS_TAG)
            .performSemanticsAction(SemanticsActions.ScrollToIndex) { val _ = it(place(lap)) }
        settle(STEP_SETTLE)
        compose.onNodeWithTag("$SCOPE_CHIPS_TAG$lap")
            .performSemanticsAction(SemanticsActions.OnClick)
        settle(STEP_SETTLE)
    }

    private companion object {
        /** Settle steps after a scroll and after a tap: the charts cross-fade to the lap. */
        const val STEP_SETTLE = 20
    }
}
