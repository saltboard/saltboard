// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performSemanticsAction
import io.github.saltboard.core.ui.map.TRACK_MAP_STAND_IN_TAG
import io.github.saltboard.testing.turnMap

/**
 * Opens the full-screen map of the activity detail and turns it before the capture, the way fingers
 * do, so that the compass shows. [openLabel] is what TalkBack says of the tap on the map card.
 * [settle] lets the screen settle for a number of its steps (the test's clock). An activity without
 * a track fails the run with a [QaInputException].
 */
class QaFullScreenMap(
    private val compose: ComposeTestRule,
    private val openLabel: String,
    private val settle: (Int) -> Unit,
) {
    fun openTurned() {
        val card = SemanticsMatcher("opens the full-screen map") {
            it.config.getOrNull(SemanticsActions.OnClick)?.label == openLabel
        }
        if (compose.onAllNodes(card).fetchSemanticsNodes().isEmpty()) {
            throw QaInputException(
                "The newest activity has no track, so no full-screen map. Choose a data set " +
                    "whose newest activity has one (run-with-laps, wakesurf-session).",
            )
        }
        compose.onNode(card).performSemanticsAction(SemanticsActions.OnClick)
        settle(STEPS)
        // The map card is still there under the full-screen map.
        compose.onAllNodesWithTag(TRACK_MAP_STAND_IN_TAG).onLast().turnMap(DEGREES)
        settle(STEPS)
    }

    private companion object {
        /** Settle steps after the tap and after the turn: the compass fades in. */
        const val STEPS = 20

        /** Far enough that the track and the needle are clearly turned. */
        const val DEGREES = 40
    }
}
