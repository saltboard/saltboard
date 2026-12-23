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

    /** Room (dp at 100 % font) a navigation tab needs to show its label without cutting it. */
    const val NAV_LABEL_ROOM_DP = 72f

    /** Side inset (dp) of the floating tab bar from the screen edges; less on narrow phones. */
    const val FLOATING_TAB_BAR_SIDE_INSET_DP = 20f

    /**
     * [FLOATING_TAB_BAR_SIDE_INSET_DP] on narrow phones, where every dp of the bar goes to the tabs
     * and the selected tab's label.
     */
    const val FLOATING_TAB_BAR_SIDE_INSET_NARROW_DP = 12f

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
    fun floatingTabBarSideInsetDp(widthDp: Float): Float = if (isNarrow(widthDp)) {
        FLOATING_TAB_BAR_SIDE_INSET_NARROW_DP
    } else {
        FLOATING_TAB_BAR_SIDE_INSET_DP
    }

    /** Effective width (dp) from which small tiles share a row; below it each has its own row. */
    const val SHARED_ROW_FROM_DP = 340f

    /** Effective width (dp) from which a card puts items side by side; below it one per line. */
    const val SIDE_BY_SIDE_FROM_DP = 240f

    /** Effective width (dp) from which a tile in a row of three has room for a chevron. */
    const val TILE_CHEVRON_FROM_DP = 400f

    /**
     * The width text really has: a window [widthDp] wide at a [fontScale] of 2 holds as much text
     * as one half as wide at 100 %. One number for narrow windows and large text alike.
     */
    fun effectiveWidthDp(widthDp: Float, fontScale: Float): Float = widthDp / fontScale

    /** How the tiles of a row of three are laid out in a window [widthDp] wide at [fontScale]. */
    fun tileForm(widthDp: Float, fontScale: Float): TileForm {
        val width = effectiveWidthDp(widthDp, fontScale)
        return when {
            width < SIDE_BY_SIDE_FROM_DP -> TileForm.OwnRowOnePerLine
            width < SHARED_ROW_FROM_DP -> TileForm.OwnRow
            width < TILE_CHEVRON_FROM_DP -> TileForm.Shared
            else -> TileForm.SharedWithChevron
        }
    }

    /** How the top bar of the main screens is laid out in a window [widthDp] wide. */
    fun topBarForm(widthDp: Float, fontScale: Float): TopBarForm {
        val width = effectiveWidthDp(widthDp, fontScale)
        return when {
            width < SIDE_BY_SIDE_FROM_DP -> TopBarForm.ScrollsAway
            width < SHARED_ROW_FROM_DP -> TopBarForm.DateBelow
            else -> TopBarForm.OneRow
        }
    }

    /**
     * Whether the top bar's one row has room for a fourth button next to every title and date. In a
     * narrower window the bar measures whether the shown ones leave it.
     */
    fun topBarHasSpareRoom(widthDp: Float, fontScale: Float): Boolean =
        effectiveWidthDp(widthDp, fontScale) >= TILE_CHEVRON_FROM_DP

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
}

/**
 * The form of a tile in a row of three ([CompactLayout.tileForm]).
 *
 * @param ownRow the tile takes the full width; the tiles stand one under the other.
 * @param titleBelow the label is under the badge, not next to it.
 * @param chevron the chevron is shown; without room for it the tile opens its detail all the same.
 */
enum class TileForm(val ownRow: Boolean, val titleBelow: Boolean, val chevron: Boolean) {
    SharedWithChevron(ownRow = false, titleBelow = true, chevron = true),
    Shared(ownRow = false, titleBelow = true, chevron = false),
    OwnRow(ownRow = true, titleBelow = false, chevron = true),
    OwnRowOnePerLine(ownRow = true, titleBelow = true, chevron = true),
}

/** The form of the top bar of the main screens ([CompactLayout.topBarForm]). */
enum class TopBarForm {
    /** Title and date, then the arrows and the settings, in one row that stays. */
    OneRow,

    /**
     * The date has the whole width under the title. The arrows stand in the title's row, or under
     * the date where the screen's titles do not fit beside them; the bar stays.
     */
    DateBelow,

    /**
     * As [DateBelow], with large text in a narrow window: the bar would cover too much of it, so it
     * scrolls away with the content.
     */
    ScrollsAway,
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
