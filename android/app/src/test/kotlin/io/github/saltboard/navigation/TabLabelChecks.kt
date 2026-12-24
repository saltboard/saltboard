// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.text.TextLayoutResult
import io.github.saltboard.testing.wholeBounds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue

/** What both tab bars promise (android/docs/design.md §4.1), for the bar inside a tagged node. */
internal class TabLabelChecks(
    private val compose: ComposeTestRule,
    private val activity: ComponentActivity,
) {
    /** The tabs of the bar in the node tagged [tag], in the order of the screen reader. */
    fun tabs(tag: String): List<SemanticsNode> =
        compose.onAllNodes(IS_TAB and hasAnyAncestor(hasTestTag(tag))).fetchSemanticsNodes()

    /**
     * Four tabs of at least 48 × 48 dp that do not overlap; each shows its whole label on one line
     * inside itself and at least [gap] dp from its sides, all in one size of at least
     * [SMALLEST] dp, and is named by it.
     */
    fun check(where: String, tag: String, gap: Float) {
        val tabs = tabs(tag)
        assertEquals("$where: names", names(), tabs.map { it.name() })
        val sizes = tabs.map { tab ->
            val at = "$where, ${tab.name()}"
            assertNull("$at: named twice", tab.config.getOrNull(CONTENT_DESCRIPTION))
            val density = tab.layoutInfo.density.density
            val box = tab.wholeBounds
            assertTrue("$at: target $box", minOf(box.width, box.height) >= TARGET * density - 1f)
            val label = labelOf(tab)
            val layout = label.layout()
            assertWhole(at, layout, label.wholeBounds, box, gap * density)
            val size = with(layout.layoutInput.density) {
                layout.layoutInput.style.fontSize.toPx() / density
            }
            assertTrue("$at: only $size dp", size >= SMALLEST - TOLERANCE)
            size
        }
        assertEquals("$where: one size, $sizes", sizes.max(), sizes.min(), TOLERANCE)
        tabs.zipWithNext { a, b ->
            val overlap = a.wholeBounds.deflate(1f).overlaps(b.wholeBounds.deflate(1f))
            assertTrue("$where: ${a.wholeBounds} over ${b.wholeBounds}", !overlap)
        }
    }

    private fun assertWhole(
        at: String,
        layout: TextLayoutResult,
        label: Rect,
        tab: Rect,
        gap: Float,
    ) {
        val needed = layout.multiParagraph.intrinsics.maxIntrinsicWidth
        val what = "$at: needs $needed px, laid out ${layout.size}, $label in $tab"
        assertEquals("$what: lines", 1, layout.lineCount)
        assertTrue("$what: cut", !layout.isLineEllipsized(0) && !layout.didOverflowWidth)
        val inside = label.left >= tab.left + gap - 1f && label.right <= tab.right - gap + 1f &&
            label.top >= tab.top - 1f && label.bottom <= tab.bottom + 1f
        assertTrue("$what: outside", inside)
    }

    private fun names(): List<String> =
        TopLevelDestination.entries.map { activity.getString(it.label) }

    private fun SemanticsNode.name(): String =
        config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString { it.text }

    /** The unmerged text node inside [tab]. */
    private fun labelOf(tab: SemanticsNode): SemanticsNode = compose.onNode(
        SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult) and
            hasAnyAncestor(SemanticsMatcher("is tab ${tab.id}") { it.id == tab.id }),
        useUnmergedTree = true,
    ).fetchSemanticsNode()

    private fun SemanticsNode.layout(): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        return results.single()
    }

    companion object {
        val CONTENT_DESCRIPTION = SemanticsProperties.ContentDescription
        val IS_TAB = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
        const val TARGET = 48f

        /** `labelMedium` at 100 % font, dp: no label is ever smaller. */
        const val SMALLEST = 12f
        const val TOLERANCE = 0.05f
    }
}
