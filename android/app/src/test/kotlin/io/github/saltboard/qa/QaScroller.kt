// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction

/**
 * Scrolls a rendered screen to a [QaScroll] position before the capture, through the
 * accessibility scroll actions, as TalkBack would: the end a window's height at a time (a lazy
 * list learns its length as it goes), an offset by its dp, a card by its key. The list is the
 * vertical scroller that covers most of the window (the shown page of a pager, not its
 * neighbours). [settle] lets the screen settle for a number of its steps (the test's clock).
 */
class QaScroller(private val compose: ComposeTestRule, private val settle: (Int) -> Unit) {
    /** Scrolls to [scroll] and lets the screen settle; a key the list does not have fails. */
    fun scrollTo(scroll: QaScroll) {
        if (scroll == QaScroll.Top) return
        val list = mainList(scroll)
        when (scroll) {
            QaScroll.Top -> Unit

            QaScroll.End -> scrollToEnd(list)

            is QaScroll.Offset -> {
                val pixels = scroll.dp * compose.density.density
                list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, pixels) }
            }

            is QaScroll.Item -> {
                val indexForKey = list.fetchSemanticsNode().config
                    .getOrNull(SemanticsProperties.IndexForKey)
                    ?: throw QaInputException(
                        "scroll_to=${scroll.key}: this screen's list has no card keys; use end " +
                            "or an offset in dp.",
                    )
                val index = QaScroll.candidateKeys(scroll.key).map(indexForKey)
                    .firstOrNull { it >= 0 }
                    ?: throw QaInputException(
                        "scroll_to=${scroll.key}: no card with this key on this screen in this " +
                            "state. Keys: android/docs/qa-screenshots.md.",
                    )
                list.performSemanticsAction(SemanticsActions.ScrollToIndex) { it(index) }
            }
        }
        settle(SETTLE_STEPS)
    }

    /** Scrolls [list] a window's height at a time until it reaches its end. */
    private fun scrollToEnd(list: SemanticsNodeInteraction) {
        repeat(MAX_PAGES) {
            val node = list.fetchSemanticsNode()
            val range = node.config[SemanticsProperties.VerticalScrollAxisRange]
            if (range.value() >= range.maxValue()) return
            val page = node.size.height.toFloat()
            list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, page) }
            settle(PAGE_STEPS)
        }
        throw QaInputException(
            "scroll_to=end: this list is longer than $MAX_PAGES windows; choose a shorter data set " +
                "(five-months).",
        )
    }

    /** The vertical scroller that covers most of the window. */
    private fun mainList(scroll: QaScroll): SemanticsNodeInteraction {
        val nodes = compose.onAllNodes(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange),
        ).fetchSemanticsNodes()
        val window = compose.onRoot().fetchSemanticsNode().boundsInWindow
        val areas = nodes.map { node ->
            val shown = node.boundsInWindow.intersect(window)
            if (shown.isEmpty) 0f else shown.width * shown.height
        }
        val best = areas.indices.maxByOrNull { areas[it] }?.takeIf { areas[it] > 0f }
            ?: throw QaInputException(
                "scroll_to=${scroll.name}: this screen has nothing to scroll; leave it empty.",
            )
        val id = nodes[best].id
        return compose.onNode(SemanticsMatcher("semantics id $id") { it.id == id })
    }

    private companion object {
        /** Steps of settling after the last scroll: the screen loads what came into view. */
        const val SETTLE_STEPS = 60

        /** Steps of settling after each page on the way to the end: the scroll animation. */
        const val PAGE_STEPS = 20

        /** At most this many pages to the end of a list. */
        const val MAX_PAGES = 60
    }
}
