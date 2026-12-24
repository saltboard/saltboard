// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.theme

import android.view.RoundedCorner
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp

/**
 * App corner scale (design.md §2.3), concentric with the corners of the display: cards sit one
 * screen gutter in from its edge, so their radius is [displayCorner] minus the gutter (20..32 dp);
 * inner tiles sit one card padding further in; the hero, dialogs and insights are a step rounder
 * than a card. Small controls keep the M3E steps. Passed explicitly to the theme, with the M3
 * Expressive steps, so a change of the library default can never change the app silently.
 *
 * extraSmall: tooltips, chart scrubber · small: chips, stat-grid tiles · medium: list thumbnails,
 * inner tiles · large: cards · extraLarge: hero card, dialogs, insights.
 *
 * Circular corners; [SaltboardTheme] passes the scale through [SaltboardCorners.follow], which
 * rebuilds every step with the same radii when "Smooth corners" is on.
 */
fun saltboardShapes(displayCorner: Dp): Shapes {
    val card = concentricRadius(displayCorner, SaltboardSpacing.gutter, 20.dp).coerceAtMost(32.dp)
    val tile = concentricRadius(card, SaltboardSpacing.cardPadding, 12.dp)
    val hero = (card + 8.dp).coerceAtMost(40.dp)
    return Shapes(
        extraSmall = SaltboardCorners.Circular.shape(4.dp),
        small = SaltboardCorners.Circular.shape(10.dp),
        medium = SaltboardCorners.Circular.shape(tile),
        large = SaltboardCorners.Circular.shape(card),
        extraLarge = SaltboardCorners.Circular.shape(hero),
        largeIncreased = SaltboardCorners.Circular.shape(card + 4.dp),
        extraLargeIncreased = SaltboardCorners.Circular.shape(hero + 4.dp),
        extraExtraLarge = SaltboardCorners.Circular.shape(48.dp),
    )
}

/** A radius nested [inset] inside a container of radius [outer], never below [min]. */
fun concentricRadius(outer: Dp, inset: Dp, min: Dp): Dp = (outer - inset).coerceAtLeast(min)

/**
 * Corner radius of the display (the bottom-left corner as Android reports it), or a phone-like
 * default when the device does not report one.
 */
@Composable
fun rememberDisplayCornerRadius(): Dp {
    val view = LocalView.current
    val density = LocalDensity.current
    return remember(view, density) {
        val px =
            view.rootWindowInsets?.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_LEFT)?.radius ?: 0
        if (px > 0) with(density) { px.toDp() } else DEFAULT_DISPLAY_CORNER
    }
}

private val DEFAULT_DISPLAY_CORNER = 40.dp

/** Shape of a bottom sheet: its top corners follow the display's, which it touches. */
@Composable
fun saltboardSheetShape(): Shape {
    val corner = rememberDisplayCornerRadius()
    return SaltboardTheme.corners.shape(corner, corner, 0.dp, 0.dp)
}
