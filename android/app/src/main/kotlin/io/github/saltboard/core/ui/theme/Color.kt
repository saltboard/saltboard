// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/*
 * The app's own color schemes, used unless "Use wallpaper colors" is on.
 * Source: android/docs/design.md section 2.1, brand seed #0E7C6B "Lagoon". Roles the spec does not
 * list were derived from the same seed (Material Theme Builder tones). ColorStyle.Vivid uses them
 * as they are; ColorStyle.Calm changes a few roles (CalmColors.kt).
 *
 * Dark: brand-tinted surfaces with visible steps between the container levels (card on background
 * 1.16:1), so cards do not look grey on grey (design.md §12).
 * Data colors are not here: rings and chart series use `SaltboardColors.series*`.
 */

val SaltboardLightColors: ColorScheme = lightColorScheme(
    primary = Color(0xFF006B5F),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF74F8E5),
    onPrimaryContainer = Color(0xFF00201C),
    inversePrimary = Color(0xFF53DBC9),
    secondary = Color(0xFF4A635F),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFCCE8E2),
    onSecondaryContainer = Color(0xFF05201C),
    tertiary = Color(0xFF456179),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFCCE5FF),
    onTertiaryContainer = Color(0xFF001E31),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF7FAF9),
    onBackground = Color(0xFF171D1C),
    surface = Color(0xFFF7FAF9),
    onSurface = Color(0xFF171D1C),
    surfaceVariant = Color(0xFFDAE5E1),
    onSurfaceVariant = Color(0xFF3F4947),
    inverseSurface = Color(0xFF2B3231),
    inverseOnSurface = Color(0xFFECF2F0),
    outline = Color(0xFF6F7977),
    outlineVariant = Color(0xFFBEC9C5),
    surfaceDim = Color(0xFFD7DBDA),
    surfaceBright = Color(0xFFF7FAF9),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF1F4F3),
    surfaceContainer = Color(0xFFEBF0EF),
    surfaceContainerHigh = Color(0xFFE5EAE9),
    surfaceContainerHighest = Color(0xFFE0E3E2),
)

val SaltboardDarkColors: ColorScheme = darkColorScheme(
    primary = Color(0xFF53DBC9),
    onPrimary = Color(0xFF003731),
    primaryContainer = Color(0xFF00574D),
    onPrimaryContainer = Color(0xFF74F8E5),
    inversePrimary = Color(0xFF006B5F),
    secondary = Color(0xFFB1CCC6),
    onSecondary = Color(0xFF1C3531),
    secondaryContainer = Color(0xFF334B47),
    onSecondaryContainer = Color(0xFFCCE8E2),
    tertiary = Color(0xFFADCAE6),
    onTertiary = Color(0xFF153349),
    tertiaryContainer = Color(0xFF2D4961),
    onTertiaryContainer = Color(0xFFCCE5FF),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF0E1413),
    onBackground = Color(0xFFDEE4E2),
    surface = Color(0xFF0E1413),
    onSurface = Color(0xFFDEE4E2),
    surfaceVariant = Color(0xFF3F4947),
    onSurfaceVariant = Color(0xFFBEC9C5),
    inverseSurface = Color(0xFFDEE4E2),
    inverseOnSurface = Color(0xFF2B3231),
    outline = Color(0xFF899390),
    outlineVariant = Color(0xFF3F4947),
    surfaceDim = Color(0xFF0E1413),
    surfaceBright = Color(0xFF353F3E),
    surfaceContainerLowest = Color(0xFF090E0E),
    surfaceContainerLow = Color(0xFF1A2322),
    surfaceContainer = Color(0xFF212B2A),
    surfaceContainerHigh = Color(0xFF2B3534),
    surfaceContainerHighest = Color(0xFF353F3E),
)
