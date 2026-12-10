// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.theme

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Pool
import androidx.compose.material.icons.filled.SportsScore
import androidx.compose.material.icons.filled.Surfing
import androidx.compose.ui.graphics.vector.ImageVector

/** Icon of an activity group (design.md 2.1 "Activity colors"; always shown with the group color). */
fun ActivityGroup.icon(): ImageVector = when (this) {
    ActivityGroup.Run -> Icons.AutoMirrored.Filled.DirectionsRun
    ActivityGroup.Bike -> Icons.AutoMirrored.Filled.DirectionsBike
    ActivityGroup.Swim -> Icons.Filled.Pool
    ActivityGroup.WaterSports -> Icons.Filled.Surfing
    ActivityGroup.Walk -> Icons.AutoMirrored.Filled.DirectionsWalk
    ActivityGroup.StrengthCardio -> Icons.Filled.FitnessCenter
    ActivityGroup.Other -> Icons.Filled.SportsScore
}
