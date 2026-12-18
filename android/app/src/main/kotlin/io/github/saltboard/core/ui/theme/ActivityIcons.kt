// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.theme

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Pool
import androidx.compose.material.icons.filled.Rowing
import androidx.compose.material.icons.filled.SportsScore
import androidx.compose.material.icons.filled.Surfing
import androidx.compose.ui.graphics.vector.ImageVector
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.metric.normalizedTypeKey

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

/** Garmin's rowing types: on the water (a water sport) and on a machine (indoor cardio). */
private val ROWING_KEYS = setOf("rowing", "indoor_rowing")

/**
 * Icon of the activity type [typeKey]: Material's rower for rowing, on the water or on a
 * machine (the group color tells them apart), otherwise the icon of its group. Rows, the
 * activity header and the Type filter use it, so a type has the same icon everywhere;
 * group-level places (group chips, Week/Month "by type") keep [ActivityGroup.icon].
 */
fun activityTypeIcon(typeKey: String?): ImageVector =
    if (normalizedTypeKey(typeKey.orEmpty()) in ROWING_KEYS) {
        Icons.Filled.Rowing
    } else {
        ActivityGroup.fromTypeKey(typeKey).icon()
    }
