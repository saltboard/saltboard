// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.foundation.layout.height
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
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
    modifier = modifier.asWideAsGiven().height(height),
    color = color,
    trackColor = trackColor,
)

/** A wavy bar filled to [progress] (0 to 1), for a goal that still fills up; straight when full. */
@Composable
fun WavyGoalBar(progress: Float, color: Color, trackColor: Color, modifier: Modifier = Modifier) =
    LinearWavyProgressIndicator(
        progress = { progress },
        modifier = modifier.asWideAsGiven(),
        color = color,
        trackColor = trackColor,
        waveSpeed = 0.dp,
    )

/**
 * Takes the whole width it is given and asks for none. The M3 bars ask for 240 dp, more than half a
 * screen: a tile with a bar would never share its row ([MetricTilePair]).
 */
private fun Modifier.asWideAsGiven(): Modifier = layout { measurable, constraints ->
    val width = if (constraints.hasBoundedWidth) constraints.maxWidth else 0
    val bar = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(width, bar.height) { bar.place(0, 0) }
}
