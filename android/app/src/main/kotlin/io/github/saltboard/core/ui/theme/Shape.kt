// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.theme

import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/**
 * App corner scale (design.md 2.3), passed explicitly to the theme so
 * a change of the library default can never change the app silently. Includes the M3 Expressive
 * steps `largeIncreased`, `extraLargeIncreased` and `extraExtraLarge` (stable in material3 1.5.0).
 *
 * extraSmall 4: tooltips, chart scrubber · small 8: chips, stat-grid tiles · medium 12: list thumbnails, inner tiles ·
 * large 16: cards · largeIncreased 20 · extraLarge 28: hero card, sheets, dialogs, insights · extraLargeIncreased 32 ·
 * extraExtraLarge 48.
 *
 * Circular corners; [SaltboardTheme] passes the scale through [SaltboardCorners.follow], which
 * rebuilds every step with the same radii when "Smooth corners" is on.
 */
val SaltboardShapes: Shapes = Shapes(
    extraSmall = SaltboardCorners.Circular.shape(4.dp),
    small = SaltboardCorners.Circular.shape(8.dp),
    medium = SaltboardCorners.Circular.shape(12.dp),
    large = SaltboardCorners.Circular.shape(16.dp),
    extraLarge = SaltboardCorners.Circular.shape(28.dp),
    largeIncreased = SaltboardCorners.Circular.shape(20.dp),
    extraLargeIncreased = SaltboardCorners.Circular.shape(32.dp),
    extraExtraLarge = SaltboardCorners.Circular.shape(48.dp),
)
