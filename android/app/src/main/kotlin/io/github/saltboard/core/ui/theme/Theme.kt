// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import io.github.saltboard.core.ui.Format

/**
 * App theme: Material 3 Expressive (expressive motion scheme, stable in material3 1.5.0), dynamic
 * color when [dynamicColor] is on (always available: minSdk 35), otherwise the app's own Lagoon
 * schemes. Explicit [SaltboardShapes] and [SaltboardTypography]. Extended colors (trend, data series, activity)
 * via [LocalSaltboardColors] and topic colors via [LocalSaltboardTopicColors]; they never follow
 * dynamic color, so cards, rings and charts keep their colors and stay vivid in dark mode
 * (design.md §2.1, §12).
 *
 * This is the single theme entry point. [look] switches the experimental translucent bars look
 * (docs/translucent-bars.md): it only swaps the corner scale for concentric [translucentBarsShapes]
 * and publishes [LocalSaltboardLook]; colors, type and motion stay M3E. With
 * [SaltboardLook.Expressive] the theme is exactly the M3E theme.
 *
 * [corners] is the corner style ("Smooth corners (experimental)", #42): the shape scale is passed
 * through [SaltboardCorners.follow] and [LocalSaltboardCorners] is provided, so every rounded
 * corner follows it. [CornerStyle.Circular] leaves the scale untouched.
 *
 * [look] and [corners] default to the app's defaults (translucent bars and smooth corners on,
 * #236), so previews show what a fresh install shows.
 */
@Composable
fun SaltboardTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean,
    look: SaltboardLook = SaltboardLook.TranslucentBars,
    corners: CornerStyle = CornerStyle.Smooth,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor ->
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)

        darkTheme -> SaltboardDarkColors

        else -> SaltboardLightColors
    }
    val extended = if (darkTheme) SaltboardDarkExtendedColors else SaltboardLightExtendedColors
    val topics = if (darkTheme) SaltboardDarkTopicColors else SaltboardLightTopicColors

    val displayCorner = rememberDisplayCornerRadius()
    val cornerSource = SaltboardCorners.of(corners)
    val shapes = remember(look, displayCorner, cornerSource) {
        val scale = if (look.isTranslucentBars) {
            translucentBarsShapes(displayCorner)
        } else {
            SaltboardShapes
        }
        cornerSource.follow(scale)
    }

    CompositionLocalProvider(
        LocalSaltboardColors provides extended,
        LocalSaltboardTopicColors provides topics,
        LocalPartColors provides if (darkTheme) PartColors.Dark else PartColors.Light,
        LocalSaltboardLook provides look,
        LocalSaltboardCorners provides cornerSource,
    ) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            motionScheme = MotionScheme.expressive(),
            shapes = shapes,
            typography = typographyFor(Format.locale()),
            content = content,
        )
    }
}

/** Shortcut: `SaltboardTheme.colors.trendGood`. */
object SaltboardTheme {
    val colors: SaltboardColors
        @Composable get() = LocalSaltboardColors.current

    /** Shortcut: `SaltboardTheme.topics.of(Topic.Heart)` and the neutral card's colors. */
    val topics: SaltboardTopicColors
        @Composable get() = LocalSaltboardTopicColors.current

    /** Shortcut: `SaltboardTheme.parts.of(0)`, the colours of the parts of joined sessions. */
    val parts: PartColors
        @Composable get() = LocalPartColors.current

    /** Shortcut: `SaltboardTheme.corners.capsule`, the one source of rounded shapes. */
    val corners: SaltboardCorners
        @Composable get() = LocalSaltboardCorners.current
}
