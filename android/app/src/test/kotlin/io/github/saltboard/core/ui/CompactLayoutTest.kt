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
    fun fourFloatingTabsKeepTouchTargetsAt320dp() {
        val inset = CompactLayout.floatingTabBarSideInsetDp(320f)
        assertEquals(CompactLayout.FLOATING_TAB_BAR_SIDE_INSET_NARROW_DP, inset)
        // Bar = width − 2 × inset − 2 × 4 dp inner padding, shared by four tabs.
        val perTab = (320f - 2 * inset - 2 * 4f) / TABS
        assertTrue("$perTab dp per tab", perTab >= 48f)
        assertEquals(
            CompactLayout.FLOATING_TAB_BAR_SIDE_INSET_DP,
            CompactLayout.floatingTabBarSideInsetDp(360f),
        )
    }

    @Test
    fun effectiveWidthJoinsTheWindowAndTheTextSize() {
        assertEquals(360f, CompactLayout.effectiveWidthDp(360f, 1f))
        assertEquals(180f, CompactLayout.effectiveWidthDp(360f, 2f))
    }

    @Test
    fun tilesLeaveTheSharedRowByEffectiveWidth() {
        assertEquals(TileForm.SharedWithChevron, CompactLayout.tileForm(411f, 1f))
        assertEquals(TileForm.SharedWithChevron, CompactLayout.tileForm(400f, 1f))
        assertEquals(TileForm.Shared, CompactLayout.tileForm(399f, 1f))
        assertEquals(TileForm.Shared, CompactLayout.tileForm(340f, 1f))
        assertEquals(TileForm.OwnRow, CompactLayout.tileForm(339f, 1f))
        assertEquals(TileForm.OwnRow, CompactLayout.tileForm(411f, 1.3f))
        assertEquals(TileForm.OwnRow, CompactLayout.tileForm(240f, 1f))
        assertEquals(TileForm.OwnRowOnePerLine, CompactLayout.tileForm(411f, 2f))
        assertEquals(TileForm.OwnRowOnePerLine, CompactLayout.tileForm(239f, 1f))
    }

    /** Labels of 81 dp ("Body Battery"), 88 dp (Polish) and 102 dp (Russian) in a pair of tiles. */
    @Test
    fun aPairKeepsItsLabelsBesideTheBadgeWhileTheyFit() {
        assertEquals(TileForm.SharedBeside, CompactLayout.pairForm(360f, 1f, labelDp = 81f))
        assertEquals(TileForm.SharedWithChevron, CompactLayout.pairForm(360f, 1f, labelDp = 88f))
        assertEquals(TileForm.SharedBeside, CompactLayout.pairForm(411f, 1f, labelDp = 88f))
        assertEquals(
            TileForm.SharedBesideWithChevron,
            CompactLayout.pairForm(411f, 1f, labelDp = 81f),
        )
        assertEquals(TileForm.SharedBesideWithChevron, CompactLayout.pairForm(600f, 1f, 102f))
        // The same widths as a row of three give each tile its own row.
        assertEquals(TileForm.OwnRow, CompactLayout.pairForm(339f, 1f, labelDp = 40f))
        assertEquals(TileForm.OwnRowOnePerLine, CompactLayout.pairForm(411f, 2f, labelDp = 160f))
    }

    @Test
    fun theSceneLeavesBeforeAnyTextShrinks() {
        assertTrue(CompactLayout.heroHasScene(360f, 1f))
        assertTrue(CompactLayout.heroHasScene(411f, 1.15f))
        assertFalse(CompactLayout.heroHasScene(320f, 1f))
        assertFalse(CompactLayout.heroHasScene(411f, 1.3f))
        assertFalse(CompactLayout.heroHasScene(411f, 2f))
    }

    @Test
    fun theTopBarFollowsTheEffectiveWidth() {
        assertEquals(TopBarForm.OneRow, CompactLayout.topBarForm(360f, 1f))
        assertEquals(TopBarForm.OneRow, CompactLayout.topBarForm(340f, 1f))
        assertEquals(TopBarForm.DateBelow, CompactLayout.topBarForm(339f, 1f))
        assertEquals(TopBarForm.DateBelow, CompactLayout.topBarForm(411f, 1.3f))
        assertEquals(TopBarForm.DateBelow, CompactLayout.topBarForm(240f, 1f))
        assertEquals(TopBarForm.ScrollsAway, CompactLayout.topBarForm(411f, 2f))
        // A tablet or a phone on its side keeps one row at every font size.
        assertEquals(TopBarForm.OneRow, CompactLayout.topBarForm(800f, 2f))
        assertFalse(CompactLayout.topBarHasSpareRoom(399f, 1f))
        assertTrue(CompactLayout.topBarHasSpareRoom(411f, 1f))
    }

    private companion object {
        const val TABS = 4
    }
}
