// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package io.github.saltboard.core.ui.theme

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle

/**
 * [this] type scale with every one of its 30 roles changed: the 15 baseline roles and the 15
 * `*Emphasized` roles M3 Expressive components use (the full `copy` is an experimental M3E API,
 * so it is only called here). [heading] gets display, headline and title roles, [body] the body
 * roles and [label] the label roles. Used for per-language text settings (locale, line breaking:
 * `typographyFor` in `Type.kt`).
 */
fun Typography.mapRoles(
    heading: (TextStyle) -> TextStyle,
    body: (TextStyle) -> TextStyle,
    label: (TextStyle) -> TextStyle,
): Typography = copy(
    displayLarge = heading(displayLarge),
    displayMedium = heading(displayMedium),
    displaySmall = heading(displaySmall),
    headlineLarge = heading(headlineLarge),
    headlineMedium = heading(headlineMedium),
    headlineSmall = heading(headlineSmall),
    titleLarge = heading(titleLarge),
    titleMedium = heading(titleMedium),
    titleSmall = heading(titleSmall),
    bodyLarge = body(bodyLarge),
    bodyMedium = body(bodyMedium),
    bodySmall = body(bodySmall),
    labelLarge = label(labelLarge),
    labelMedium = label(labelMedium),
    labelSmall = label(labelSmall),
    displayLargeEmphasized = heading(displayLargeEmphasized),
    displayMediumEmphasized = heading(displayMediumEmphasized),
    displaySmallEmphasized = heading(displaySmallEmphasized),
    headlineLargeEmphasized = heading(headlineLargeEmphasized),
    headlineMediumEmphasized = heading(headlineMediumEmphasized),
    headlineSmallEmphasized = heading(headlineSmallEmphasized),
    titleLargeEmphasized = heading(titleLargeEmphasized),
    titleMediumEmphasized = heading(titleMediumEmphasized),
    titleSmallEmphasized = heading(titleSmallEmphasized),
    bodyLargeEmphasized = body(bodyLargeEmphasized),
    bodyMediumEmphasized = body(bodyMediumEmphasized),
    bodySmallEmphasized = body(bodySmallEmphasized),
    labelLargeEmphasized = label(labelLargeEmphasized),
    labelMediumEmphasized = label(labelMediumEmphasized),
    labelSmallEmphasized = label(labelSmallEmphasized),
)
