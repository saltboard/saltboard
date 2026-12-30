// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import android.content.Context
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performSemanticsAction
import io.github.saltboard.R
import io.github.saltboard.core.metric.CompositionMetric

/**
 * Chooses what the History card of the Weight detail shows before the capture, the way a finger
 * does: it taps the choice of the switch by its label in the language of [context]. [settle] lets
 * the screen settle for a number of its steps (the test's clock). A page without the choice fails
 * the run with a [QaInputException].
 */
class QaCompositionChoice(
    private val compose: ComposeTestRule,
    private val context: Context,
    private val settle: (Int) -> Unit,
) {
    fun choose(metric: CompositionMetric) {
        val label = context.getString(
            when (metric) {
                CompositionMetric.Weight -> R.string.trends_weight_title
                CompositionMetric.BodyFat -> R.string.composition_body_fat
                CompositionMetric.Muscle -> R.string.composition_muscle
                CompositionMetric.BodyWater -> R.string.composition_body_water
            },
        )
        // The pages of the days beside the shown one can have the switch too, with the same choice.
        val choice = compose.onAllNodes(hasText(label) and hasClickAction())
        if (choice.fetchSemanticsNodes().isEmpty()) {
            throw QaInputException(
                "The Weight detail offers no \"$label\". Choose a data set and a state with " +
                    "weigh-ins and a window that is tall enough to reach the History card.",
            )
        }
        choice.onFirst().performSemanticsAction(SemanticsActions.OnClick)
        settle(CHOICE_SETTLE)
    }

    private companion object {
        /** Settle steps after the tap: the button changes its shape. */
        const val CHOICE_SETTLE = 20
    }
}
