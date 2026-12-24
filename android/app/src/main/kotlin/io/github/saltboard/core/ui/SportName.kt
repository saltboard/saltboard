// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.metric.ActivityGroup

/** The name of a sport, the same on Trends, on the activity list and on Me. */
@Composable
fun sportName(group: ActivityGroup): String = stringResource(
    when (group) {
        ActivityGroup.Run -> R.string.trends_group_run
        ActivityGroup.Bike -> R.string.trends_group_bike
        ActivityGroup.Swim -> R.string.trends_group_swim
        ActivityGroup.WaterSports -> R.string.trends_group_water
        ActivityGroup.Walk -> R.string.trends_group_walk
        ActivityGroup.StrengthCardio -> R.string.trends_group_strength
        ActivityGroup.Other -> R.string.trends_group_other
    },
)
