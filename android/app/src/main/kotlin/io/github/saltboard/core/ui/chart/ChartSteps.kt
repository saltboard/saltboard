// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.chart

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import io.github.saltboard.R

/**
 * TalkBack's way through the [count] values of a chart, which a finger scrubs: the actions
 * "Previous point" and "Next point" move the marker, and the chart's state is the [text] of the
 * [current] value (null: none is marked). The first step goes to the first or the last value, and a
 * step past an end stays there. [onStep] gets the index to mark. A chart without values has no
 * steps.
 */
@Composable
internal fun Modifier.chartSteps(
    count: Int,
    current: Int?,
    text: @Composable (Int) -> String,
    onStep: (Int) -> Unit,
): Modifier {
    if (count == 0) return this
    val previousLabel = stringResource(R.string.chart_previous_point)
    val nextLabel = stringResource(R.string.chart_next_point)
    fun step(from: Int, by: Int): Boolean {
        onStep((from + by).coerceIn(0, count - 1))
        return true
    }
    val marked = current?.let { text(it) }
    return semantics {
        marked?.let { stateDescription = it }
        customActions = listOf(
            CustomAccessibilityAction(previousLabel) { step(from = current ?: count, by = -1) },
            CustomAccessibilityAction(nextLabel) { step(from = current ?: -1, by = 1) },
        )
    }
}
