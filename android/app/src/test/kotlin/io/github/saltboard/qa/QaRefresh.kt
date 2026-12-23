// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import io.github.saltboard.R

/**
 * Refreshes the page on screen as a pull does, through the attribution line's click action, which
 * TalkBack uses too ([QaState.refreshes]). The pager's neighbouring pages have a line of their own
 * outside the window.
 */
internal fun refreshShownPage(compose: AndroidComposeTestRule<*, ComponentActivity>) {
    val label = compose.activity.getString(R.string.freshness_refresh)
    val refreshes = SemanticsMatcher("refreshes the page") { node ->
        node.config.getOrNull(SemanticsActions.OnClick)?.label == label
    }
    val window = compose.onRoot().fetchSemanticsNode().boundsInRoot
    fun SemanticsNode.isShown() = !boundsInRoot.intersect(window).isEmpty
    val shown = compose.onAllNodes(refreshes).fetchSemanticsNodes().indexOfFirst { it.isShown() }
    if (shown < 0) throw QaInputException("state: this screen has nothing to refresh.")
    compose.onAllNodes(refreshes)[shown].performSemanticsAction(SemanticsActions.OnClick)
}
