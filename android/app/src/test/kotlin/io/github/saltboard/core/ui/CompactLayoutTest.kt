// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Small-screen rules (android/docs/design.md §4.1): 320 dp phones and fonts up to 200 %. */
class CompactLayoutTest {
    @Test
    fun narrowStartsBelow360dp() {
        assertTrue(CompactLayout.isNarrow(320f))
        assertTrue(CompactLayout.isNarrow(359.9f))
        assertFalse(CompactLayout.isNarrow(360f))
        assertFalse(CompactLayout.isNarrow(412f))
    }

    @Test
    fun navLabelsAllShownOnRegularPhonesAtNormalFont() {
        assertTrue(CompactLayout.showAllNavLabels(360f, 1f, TABS))
        assertTrue(CompactLayout.showAllNavLabels(412f, 1.1f, TABS))
    }

    @Test
    fun navLabelsOnlySelectedOnNarrowPhones() {
        assertFalse(CompactLayout.showAllNavLabels(320f, 1f, TABS))
        assertTrue(CompactLayout.showNavLabel(selected = true, 320f, 1f, TABS))
        assertFalse(CompactLayout.showNavLabel(selected = false, 320f, 1f, TABS))
    }

    @Test
    fun navLabelsOnlySelectedAtLargeFont() {
        assertFalse(CompactLayout.showAllNavLabels(412f, 2f, TABS))
        assertFalse(CompactLayout.showAllNavLabels(360f, 1.3f, TABS))
        assertTrue(CompactLayout.showNavLabel(selected = true, 412f, 2f, TABS))
    }

    @Test
    fun fewerTabsKeepLabelsLonger() {
        assertTrue(CompactLayout.showAllNavLabels(412f, 2f, 2))
        assertTrue(CompactLayout.showAllNavLabels(412f, 1f, 0))
    }

    @Test
    fun fiveFloatingTabsKeepTouchTargetsAt320dp() {
        val inset = CompactLayout.floatingBarSideInsetDp(320f)
        assertEquals(CompactLayout.FLOATING_BAR_SIDE_INSET_NARROW_DP, inset)
        // Bar = width − 2 × inset − 2 × 4 dp inner padding, shared by five tabs.
        val perTab = (320f - 2 * inset - 2 * 4f) / TABS
        assertTrue("$perTab dp per tab", perTab >= 48f)
        assertEquals(
            CompactLayout.FLOATING_BAR_SIDE_INSET_DP,
            CompactLayout.floatingBarSideInsetDp(360f),
        )
    }

    @Test
    fun gridColumnsDropForNarrowAndLargeFont() {
        assertEquals(4, CompactLayout.gridColumns(4, 412f, 1f))
        assertEquals(2, CompactLayout.gridColumns(4, 320f, 1f))
        assertEquals(2, CompactLayout.gridColumns(4, 412f, 1.3f))
        assertEquals(3, CompactLayout.gridColumns(3, 320f, 1f))
        assertEquals(2, CompactLayout.gridColumns(3, 320f, 2f))
        assertEquals(1, CompactLayout.gridColumns(1, 320f, 2f))
        assertEquals(1, CompactLayout.gridColumns(0, 412f, 1f))
    }

    @Test
    fun tilePairsStackEarlierOnNarrowPhones() {
        assertFalse(CompactLayout.stackTilePair(412f, 1.3f, STACK))
        assertTrue(CompactLayout.stackTilePair(412f, 1.5f, STACK))
        assertTrue(CompactLayout.stackTilePair(320f, 1.3f, STACK))
        assertFalse(CompactLayout.stackTilePair(320f, 1f, STACK))
    }

    private companion object {
        const val TABS = 5
        const val STACK = 1.5f
    }
}
