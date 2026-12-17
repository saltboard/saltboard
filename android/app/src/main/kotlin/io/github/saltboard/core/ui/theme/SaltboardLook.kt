// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.theme

import android.view.RoundedCorner
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp

/**
 * The app's look. [Expressive] (Material 3 Expressive) is the default and the reference design;
 * [TranslucentBars] is the opt-in experimental mode from Settings (docs/translucent-bars.md): a
 * translucent, blurred navigation layer floating above unchanged content. Read it with
 * [LocalSaltboardLook]; the shell and the bar/sheet wrappers switch on it.
 */
enum class SaltboardLook {
    Expressive,
    TranslucentBars,
    ;

    val isTranslucentBars: Boolean get() = this == TranslucentBars
}

val LocalSaltboardLook = staticCompositionLocalOf { SaltboardLook.Expressive }

/**
 * Corner radius of the display (the bottom-left corner as Android reports it), or a phone-like
 * default when the device does not report one. The translucent bars look makes shapes concentric to
 * it (a nested radius is the parent's radius minus the padding between them).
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

/** A radius nested [inset] inside a container of radius [outer], never below [min] (the "fallback radius"). */
fun concentricRadius(outer: Dp, inset: Dp, min: Dp): Dp = (outer - inset).coerceAtLeast(min)

/**
 * Translucent bars corner scale. Cards sit one screen gutter in from the display edge, so their
 * radius is the display radius minus the gutter (clamped 20..32 dp); inner tiles one card padding
 * further in; sheets and the hero follow the display radius itself. Small controls keep the M3E
 * steps. Circular corners; the theme applies the corner style ([SaltboardCorners.follow]).
 */
fun translucentBarsShapes(displayCorner: Dp): Shapes {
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
