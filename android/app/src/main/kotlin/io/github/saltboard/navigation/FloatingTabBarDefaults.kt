// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.SaltboardCorners
import io.github.saltboard.core.ui.theme.SmoothCorners
import kotlin.math.abs

/** Sizes of the floating tab bar (docs/translucent-bars.md). */
internal object FloatingTabBarDefaults {
    /** Bar height when expanded: icon + label. */
    val Height = 64.dp

    /** Bar height when minimised: the selected icon only. */
    val MinimizedHeight = 52.dp

    /** Width of the single item shown when minimised. */
    val MinimizedItemWidth = 60.dp

    /** Gap between the bar and the navigation bar (gesture handle). */
    val BottomGap = 8.dp

    /**
     * Padding between the bar's rim and the selection lens; the lens radius is the bar radius
     * minus this.
     */
    val InnerPadding = 4.dp

    /** Height of the selection pill: the bar minus its inner padding (a capsule, radius half). */
    val LensHeight = Height - InnerPadding * 2

    /** Size of a tab's icon, above its label. */
    val IconSize = 24.dp

    /** Least room between a label and each end of its pill, whatever the end's shape. */
    val LabelMinInset = 4.dp

    /**
     * Most room between a label and each end of its pill. At large fonts the label reaches the
     * pill's top or bottom, where the curve is the whole radius deep; clearing it there would leave
     * a 360 dp phone's tab only a few dp for the label (just "…"), so the label keeps some room and
     * may touch the curve slightly instead.
     */
    val LabelMaxInset = 12.dp

    /**
     * Room on each side of a label so that it clears the curved ends of a capsule pill of
     * [radius] and [width]: the curve's depth at whichever of the label's top or bottom edge is
     * farther from the pill's centre line — `r − sqrt(r² − d²)` for circular ends, the smooth
     * outline's depth with [SaltboardCorners.Smooth] (#42), the whole radius when that edge is at
     * or past the pill's top or bottom — kept between [LabelMinInset] and [LabelMaxInset]. A label
     * that does not fit in the rest of the tab ellipsizes; it never widens the pill.
     *
     * @param labelOffset the label's top edge relative to the pill's centre line (dp, positive
     *   below it).
     * @param labelHeight the label's line height.
     * @param width the pill's width (one tab); only smooth ends depend on it.
     */
    fun labelInset(
        radius: Dp,
        labelOffset: Dp,
        labelHeight: Dp,
        corners: SaltboardCorners = SaltboardCorners.Circular,
        width: Dp = radius * 2,
    ): Dp {
        val d = maxOf(abs(labelOffset.value), abs((labelOffset + labelHeight).value))
        val curve = SmoothCorners.capsuleDepth(
            width = width.value,
            height = radius.value * 2,
            d = d,
            smooth = corners.isSmooth,
        )
        return curve.dp.coerceIn(LabelMinInset, LabelMaxInset)
    }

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
     * gives the capsule a crisp outline over light content without a rim ([ambientShadow]).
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

    /** Room screens keep free above the navigation bar: bar + gap below + gap above. */
    val Clearance = Height + BottomGap + 8.dp
}
