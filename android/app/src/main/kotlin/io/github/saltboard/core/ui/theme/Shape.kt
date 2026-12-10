// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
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
 */
val SaltboardShapes: Shapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(28.dp),
    largeIncreased = RoundedCornerShape(20.dp),
    extraLargeIncreased = RoundedCornerShape(32.dp),
    extraExtraLarge = RoundedCornerShape(48.dp),
)
