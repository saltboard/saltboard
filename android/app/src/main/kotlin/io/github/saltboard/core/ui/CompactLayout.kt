// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo

/**
 * Small-screen rules in one place (android/docs/design.md §4.1): phones down to 320 dp wide
 * (display size "Largest" on a small phone) and font sizes up to 200 %. Pure functions of the
 * window width in dp and the font scale, so CompactLayoutTest covers them without a device.
 */
object CompactLayout {
    /** Below this window width (dp) a phone counts as narrow: Material's smallest typical phone. */
    const val NARROW_WIDTH_DP = 360f

    /** Font scale from which grids drop to two columns (the Today rings' large-font layout). */
    const val LARGE_FONT_SCALE = 1.3f

    /**
     * Room (dp at 100 % font) a navigation tab needs to show its label without cutting it: 360 dp
     * shared by five tabs.
     */
    const val NAV_LABEL_ROOM_DP = 72f

    /** Side inset (dp) of the floating tab bar from the screen edges; less on narrow phones. */
    const val FLOATING_BAR_SIDE_INSET_DP = 20f

    /** [FLOATING_BAR_SIDE_INSET_DP] on narrow phones, so five tabs keep 48 dp touch targets. */
    const val FLOATING_BAR_SIDE_INSET_NARROW_DP = 12f

    /** True below [NARROW_WIDTH_DP]. */
    fun isNarrow(widthDp: Float): Boolean = widthDp < NARROW_WIDTH_DP

    /**
     * Whether every navigation tab shows its label. When false, only the selected tab does and the
     * others show their icon (M3 navigation bar guidance for tight bars); the hidden labels stay
     * the tabs' accessibility names. Labels need [NAV_LABEL_ROOM_DP] per tab at 100 % font, scaled
     * by [fontScale].
     */
    fun showAllNavLabels(widthDp: Float, fontScale: Float, tabCount: Int): Boolean {
        if (isNarrow(widthDp)) return false
        if (tabCount <= 0) return true
        return widthDp / tabCount >= NAV_LABEL_ROOM_DP * fontScale.coerceAtLeast(1f)
    }

    /** Whether a tab's label is drawn: always for the [selected] tab, else [showAllNavLabels]. */
    fun showNavLabel(selected: Boolean, widthDp: Float, fontScale: Float, tabCount: Int): Boolean =
        selected || showAllNavLabels(widthDp, fontScale, tabCount)

    /** Floating tab bar side inset (dp) for a window [widthDp] wide. */
    fun floatingBarSideInsetDp(widthDp: Float): Float =
        if (isNarrow(widthDp)) FLOATING_BAR_SIDE_INSET_NARROW_DP else FLOATING_BAR_SIDE_INSET_DP

    /**
     * Columns of an equal-width tile grid that wants [preferred] columns: two at a large font
     * ([LARGE_FONT_SCALE]); on a narrow phone a row of four or more becomes two (2 × 2 rather than
     * 3 + 1); otherwise [preferred]. Never more than [preferred], never below one.
     */
    fun gridColumns(preferred: Int, widthDp: Float, fontScale: Float): Int {
        val wanted = preferred.coerceAtLeast(1)
        return when {
            fontScale >= LARGE_FONT_SCALE -> minOf(wanted, 2)
            isNarrow(widthDp) && wanted >= 4 -> 2
            else -> wanted
        }
    }

    /**
     * Whether two half-width tiles stack instead of sharing a row: from [stackFontScale] on any
     * phone, and already from [LARGE_FONT_SCALE] on a narrow one (a half tile is ~140 dp there).
     */
    fun stackTilePair(widthDp: Float, fontScale: Float, stackFontScale: Float): Boolean =
        fontScale >= stackFontScale || (isNarrow(widthDp) && fontScale >= LARGE_FONT_SCALE)
}

/**
 * The window's width in dp (the app's whole window, not the composable's constraints). Before the
 * window is measured (width 0) it assumes a regular phone, [CompactLayout.NARROW_WIDTH_DP].
 */
@Composable
@ReadOnlyComposable
fun windowWidthDp(): Float {
    val px = LocalWindowInfo.current.containerSize.width
    return if (px > 0) px / LocalDensity.current.density else CompactLayout.NARROW_WIDTH_DP
}

/** The current font scale (1.0 = 100 %). */
@Composable
@ReadOnlyComposable
fun currentFontScale(): Float = LocalDensity.current.fontScale
