// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/*
 * The M3 Expressive progress bars of the cards. They stand still: nothing in them runs between two
 * changes of the value, so a card with a bar costs nothing while the list scrolls. The card says
 * the value in words, so it clears the bars' own semantics.
 */

/** A straight bar, [height] thick, filled to [progress] (0 to 1): a goal, or a part of a scale. */
@Composable
fun GoalBar(
    progress: () -> Float,
    color: Color,
    trackColor: Color,
    modifier: Modifier = Modifier,
    height: Dp = 12.dp,
) = LinearProgressIndicator(
    progress = progress,
    modifier = modifier.fillMaxWidth().height(height),
    color = color,
    trackColor = trackColor,
)

/** A wavy bar filled to [progress] (0 to 1), for a goal that still fills up; straight when full. */
@Composable
fun WavyGoalBar(progress: Float, color: Color, trackColor: Color, modifier: Modifier = Modifier) =
    LinearWavyProgressIndicator(
        progress = { progress },
        modifier = modifier.fillMaxWidth(),
        color = color,
        trackColor = trackColor,
        waveSpeed = 0.dp,
    )
