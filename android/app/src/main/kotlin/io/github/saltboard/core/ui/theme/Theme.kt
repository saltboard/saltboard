// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import io.github.saltboard.core.ui.Format
import io.github.saltboard.data.model.ColorStyle

/**
 * App theme: Material 3 Expressive (expressive motion scheme, stable in material3 1.5.0), dynamic
 * color when [dynamicColor] is on (always available: minSdk 31), otherwise the app's own Lagoon
 * schemes. Explicit [saltboardShapes] and [SaltboardTypography]. Extended colors (trend, data
 * series, activity) via [LocalSaltboardColors] and topic colors via [LocalSaltboardTopicColors];
 * they never follow dynamic color, so cards, rings and charts keep their colors (design.md §2.1,
 * §12).
 *
 * [colorStyle] picks one bundle of all these colors ([LookColors]); with [dynamicColor] the page,
 * bars and buttons follow the wallpaper in either style, in Calm with less saturated buttons
 * ([LookColors.ofWallpaper]).
 *
 * With the system's high contrast settings ([rememberMoreContrast]) cards get borders, and quiet
 * text and grid lines get stronger ([LookColors.withMoreContrast]).
 *
 * New colors reach the whole page in one frame, whatever a component animates
 * ([rememberMotionFor]).
 *
 * [darkTheme] is the configuration's: "Theme" in Settings changes that for the whole app (ADR 0025,
 * [io.github.saltboard.core.ui.AppNightMode]), so nothing here asks for the stored choice.
 *
 * This is the single theme entry point. [look] is the look of the bars (docs/translucent-bars.md),
 * published as [LocalSaltboardLook]; colors, shapes, type and motion are the same in both.
 *
 * [corners] is the corner style ("Smooth corners (experimental)", #42): the shape scale is passed
 * through [SaltboardCorners.follow] and [LocalSaltboardCorners] is provided, so every rounded
 * rectangle follows it; fully rounded elements have round ends in both styles.
 *
 * [colorStyle], [look] and [corners] default to the app's defaults (calm colors, translucent
 * bars, smooth corners), so previews show what a fresh install shows.
 */
@Composable
fun SaltboardTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean,
    colorStyle: ColorStyle = ColorStyle.Calm,
    look: SaltboardLook = SaltboardLook.TranslucentBars,
    corners: CornerStyle = CornerStyle.Smooth,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val moreContrast = rememberMoreContrast()
    val colors = remember(colorStyle, darkTheme, moreContrast) {
        LookColors.of(colorStyle, darkTheme)
            .let { if (moreContrast) it.withMoreContrast() else it }
    }
    // The wallpaper's colours are read anew only when they can have changed.
    val configuration = LocalConfiguration.current
    val colorScheme = rememberSameColors(
        remember(colors, dynamicColor, context, configuration) {
            when {
                !dynamicColor -> colors.scheme
                darkTheme -> colors.ofWallpaper(dynamicDarkColorScheme(context))
                else -> colors.ofWallpaper(dynamicLightColorScheme(context))
            }
        },
    )

    val displayCorner = rememberDisplayCornerRadius()
    val cornerSource = SaltboardCorners.of(corners)
    val shapes = remember(displayCorner, cornerSource) {
        cornerSource.follow(saltboardShapes(displayCorner))
    }

    CompositionLocalProvider(
        LocalSaltboardColors provides colors.extended,
        LocalSaltboardTopicColors provides colors.topics,
        LocalPartColors provides if (darkTheme) PartColors.Dark else PartColors.Light,
        LocalSaltboardLines provides colors.lines,
        LocalSaltboardLook provides look,
        LocalSaltboardCorners provides cornerSource,
    ) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            motionScheme = rememberMotionFor(colorScheme),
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

    /** The strength of the grid lines. */
    val lines: SaltboardLines
        @Composable get() = LocalSaltboardLines.current

    /** The edge of every card with the system's high contrast settings, else null. */
    val cardBorder: BorderStroke?
        @Composable get() =
            lines.cardBorder?.let { BorderStroke(it, MaterialTheme.colorScheme.outline) }

    /** Shortcut: `SaltboardTheme.corners.shape(8.dp)`, the corners in the person's style. */
    val corners: SaltboardCorners
        @Composable get() = LocalSaltboardCorners.current
}
