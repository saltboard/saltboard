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
 * color when [dynamicColor] is on (always available: minSdk 35), otherwise the Lagoon fallback
 * schemes. Explicit [SaltboardShapes] and [SaltboardTypography]. Extended colors (trend, data series, activity)
 * via [LocalSaltboardColors]; they never follow dynamic color, so rings and charts stay vivid in dark mode
 * (design.md §12).
 *
 * This is the single theme entry point. [look] switches the experimental translucent bars look
 * (docs/translucent-bars.md): it only swaps the corner scale for concentric [translucentBarsShapes]
 * and publishes [LocalSaltboardLook]; colors, type and motion stay M3E. With
 * [SaltboardLook.Expressive] (the default) the theme is exactly the M3E theme.
 */
@Composable
fun SaltboardTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    look: SaltboardLook = SaltboardLook.Expressive,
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

    val displayCorner = rememberDisplayCornerRadius()
    val shapes = if (look.isTranslucentBars) {
        remember(displayCorner) {
            translucentBarsShapes(displayCorner)
        }
    } else {
        SaltboardShapes
    }

    CompositionLocalProvider(
        LocalSaltboardColors provides extended,
        LocalSaltboardLook provides look,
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
}
