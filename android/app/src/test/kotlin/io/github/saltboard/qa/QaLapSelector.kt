// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import io.github.saltboard.feature.activitydetail.SCOPE_NEXT_TAG

/**
 * Selects a lap on the activity detail before the capture, the way a finger does: from the whole
 * activity it taps the scope stepper's "next" button ([SCOPE_NEXT_TAG]) once per lap, so lap n
 * is the n-th entry of the scope bar (a lap, split, interval or wakesurf run). [settle] lets the
 * screen settle for a number of its steps (the test's clock). An activity without such an entry
 * fails the run with a [QaInputException].
 */
class QaLapSelector(private val compose: ComposeTestRule, private val settle: (Int) -> Unit) {
    /** Steps from the whole activity to entry [lap] (1 = the first). */
    fun select(lap: Int) {
        repeat(lap) { stepped -> next(stepped, lap) }
    }

    /** One step forward; [stepped] entries are behind, [lap] is the one asked for. */
    private fun next(stepped: Int, lap: Int) {
        val button = compose.onAllNodesWithTag(SCOPE_NEXT_TAG).fetchSemanticsNodes().firstOrNull()
            ?: throw QaInputException(
                "Lap $lap: the activity has no laps, splits or runs to select. Choose a data set " +
                    "whose newest activity has laps (walk-with-indoor-laps, run-with-laps).",
            )
        if (SemanticsProperties.Disabled in button.config) {
            throw QaInputException("Lap $lap: the activity has only $stepped laps.")
        }
        compose.onNodeWithTag(SCOPE_NEXT_TAG).performSemanticsAction(SemanticsActions.OnClick)
        settle(STEP_SETTLE)
    }

    private companion object {
        /** Settle steps after a tap: the map, stats and charts cross-fade to the lap. */
        const val STEP_SETTLE = 20
    }
}
