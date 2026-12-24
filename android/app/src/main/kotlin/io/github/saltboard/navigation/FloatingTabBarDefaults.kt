// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.CompactLayout
import io.github.saltboard.core.ui.theme.SaltboardCorners
import io.github.saltboard.core.ui.windowWidthDp

/** Sizes of the floating tab bar (docs/translucent-bars.md). */
internal object FloatingTabBarDefaults {
    /** Least height of the bar: icon and label at 100 % font. It grows with the label. */
    val MinHeight = 64.dp

    /** Space above the icon and below the label inside the pill. */
    private val PillPadding = 8.dp

    /**
     * The corners of the bar: its capsule (with its shadow, edge and clip), the
     * selection lens and each tab's pill. Always circular ends, whatever the corner style
     * ("Smooth corners" in Settings, android/docs/design.md §2.3): on a capsule only 64 dp tall
     * the smooth outline eases the long sides into the ends, so the middle of the bar reads thick
     * and the lens's 4 dp inset from the rim looks uneven at the ends. With circular ends the
     * lens's ends are concentric with the bar's and the inset is the same all the way round
     * (#272).
     */
    val Corners: SaltboardCorners = SaltboardCorners.Circular

    /**
     * The bar: a capsule at its least height. A taller bar keeps this radius, so its ends leave the
     * labels the same room.
     */
    val BarShape: CornerBasedShape = Corners.shape(MinHeight / 2)

    /** Gap between the bar and the navigation bar (gesture handle). */
    val BottomGap = 8.dp

    /**
     * Padding between the bar's rim and the selection lens; the lens radius is the bar radius
     * minus this.
     */
    val InnerPadding = 4.dp

    /** Radius of the selection pill's ends, concentric with [BarShape]. */
    val PillRadius = MinHeight / 2 - InnerPadding

    /** Each tab's own area, as the selection pill lies on it. */
    val PillShape: CornerBasedShape = Corners.shape(PillRadius)

    /**
     * Width of the bar's edge in `outline`, over the material: 3:1 against the bar or against the
     * content beside it, whatever that is (TranslucentMaterialTest).
     */
    val EdgeWidth = 1.dp

    /** Size of a tab's icon, above its label. */
    val IconSize = 24.dp

    /**
     * Room on each side of a label. The pill's ends are this deep where the letters stand, at the
     * label's baseline 12 dp above the pill's bottom: `r − sqrt(r² − 16²)` for a radius of 28 dp.
     */
    val LabelInset = 5.dp

    /** Room between the bar and the end of the content above it. */
    private val TopGap = 8.dp

    /** The bar's height with labels [labelHeight] high. */
    fun height(labelHeight: Dp): Dp =
        maxOf(MinHeight, InnerPadding * 2 + PillPadding * 2 + IconSize + labelHeight)

    /** Room screens keep free above the navigation bar for a bar [height] high, gaps included. */
    fun clearance(height: Dp): Dp = height + BottomGap + TopGap

    /**
     * The wide, soft part of the capsule's shadow (#43): visible all around the capsule (its blur
     * reaches past the top and the sides), slightly lower than the capsule, as M3's floating
     * elements (floating toolbar, FAB: elevation level 3) cast it. Light theme: clearly visible
     * over light content; dark theme: stronger black, which over dark content stays subtle (the
     * capsule's tonal contrast does most of the separation there).
     *
     * A drop shadow with fixed colours, not an elevation shadow: the platform multiplies an
     * elevation shadow's colours by the theme's `ambientShadowAlpha` / `spotShadowAlpha` (about
     * 4 % and 19 %) and casts it mostly below the element, so a soft elevation shadow over a light
     * screen disappears. With blur the capsule's backdrop copy is opaque, so the shadow never shows
     * through the capsule; under the 94 % frosted fallback it darkens the capsule by under 2 %,
     * which only raises the labels' contrast.
     */
    fun ambientShadow(dark: Boolean): Shadow = Shadow(
        radius = AmbientShadowRadius,
        color = Color.Black,
        offset = DpOffset(0.dp, AmbientShadowOffsetY),
        alpha = if (dark) AMBIENT_SHADOW_ALPHA_DARK else AMBIENT_SHADOW_ALPHA_LIGHT,
    )

    /**
     * The tight part of the capsule's shadow: a short contact shadow just under its edge that
     * lifts its edge off light content ([ambientShadow]).
     */
    fun keyShadow(dark: Boolean): Shadow = Shadow(
        radius = KeyShadowRadius,
        color = Color.Black,
        offset = DpOffset(0.dp, KeyShadowOffsetY),
        alpha = if (dark) KEY_SHADOW_ALPHA_DARK else KEY_SHADOW_ALPHA_LIGHT,
    )

    /** Blur radius of [ambientShadow]: wide, so the shadow fades softly. */
    val AmbientShadowRadius = 24.dp

    /** Downward offset of [ambientShadow]: small, so the shadow still shows above the capsule. */
    val AmbientShadowOffsetY = 4.dp

    /** Opacity of [ambientShadow] (black) in the light theme. */
    const val AMBIENT_SHADOW_ALPHA_LIGHT = 0.18f

    /** Opacity of [ambientShadow] (black) in the dark theme. */
    const val AMBIENT_SHADOW_ALPHA_DARK = 0.40f

    /** Blur radius of [keyShadow]. */
    val KeyShadowRadius = 4.dp

    /** Downward offset of [keyShadow]. */
    val KeyShadowOffsetY = 1.dp

    /** Opacity of [keyShadow] (black) in the light theme. */
    const val KEY_SHADOW_ALPHA_LIGHT = 0.10f

    /** Opacity of [keyShadow] (black) in the dark theme. */
    const val KEY_SHADOW_ALPHA_DARK = 0.24f

    /** The bar never gets wider than this on large screens (it is centred there). */
    val MaxWidth = 560.dp

    /** Width of each of [count] tabs in a bar with [available] width (at most [MaxWidth]). */
    fun itemWidth(available: Dp, count: Int): Dp =
        (minOf(available, MaxWidth) - InnerPadding * 2) / count.coerceAtLeast(1)
}

/**
 * What the floating tab bar takes in the current window and font: worked out by the shell, so the
 * screens leave exactly the room the bar is drawn in.
 *
 * @property labelStyle the style of all four labels ([rememberTabLabelStyle]).
 * @property height the bar's height, with a whole label under each icon.
 * @property sideInset the bar's distance from the sides of the window.
 */
@Immutable
internal data class FloatingTabBarLayout(
    val labelStyle: TextStyle,
    val height: Dp,
    val sideInset: Dp,
) {
    /** Room screens keep free above the navigation bar. */
    val clearance: Dp get() = FloatingTabBarDefaults.clearance(height)
}

/** The [FloatingTabBarLayout] for the current window, font and language. */
@Composable
internal fun rememberFloatingTabBarLayout(): FloatingTabBarLayout {
    val window = windowWidthDp()
    val sideInset = CompactLayout.floatingTabBarSideInsetDp(window).dp
    val item = FloatingTabBarDefaults.itemWidth(
        window.dp - sideInset * 2,
        TopLevelDestination.entries.size,
    )
    val style = rememberTabLabelStyle(room = item - FloatingTabBarDefaults.LabelInset * 2)
    val labelHeight = with(LocalDensity.current) { style.lineHeight.toDp() }
    return FloatingTabBarLayout(style, FloatingTabBarDefaults.height(labelHeight), sideInset)
}
