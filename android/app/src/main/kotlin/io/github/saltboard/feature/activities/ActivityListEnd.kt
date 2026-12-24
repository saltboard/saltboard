// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activities

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.ui.art.LocalSurfArt
import io.github.saltboard.core.ui.art.SurfScene
import io.github.saltboard.core.ui.art.SurfSceneVariant
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import java.time.YearMonth

/**
 * End of the list: "That's every activity since March 2020" ([oldest] = month of the last row)
 * and, with "Surf art" on, the tonal scene under it: at least 170 dp, and taller when the list is
 * short so the item fills [minHeightPx] (the rest of the viewport, px) and the water reaches the
 * bottom edge. The scene also draws [bleedBottom] further, into the list's bottom padding behind
 * the floating tab bar, without adding height (as the Settings footer does).
 */
@Composable
internal fun ListEnd(oldest: YearMonth?, filtered: Boolean, minHeightPx: Int, bleedBottom: Dp) {
    val text = when {
        oldest == null -> stringResource(R.string.activities_end)
        filtered -> stringResource(R.string.activities_end_filtered_since, monthLabel(oldest))
        else -> stringResource(R.string.activities_end_since, monthLabel(oldest))
    }
    val surfArt = LocalSurfArt.current
    Layout(
        content = {
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(
                    horizontal = SaltboardSpacing.gutter,
                    vertical = SaltboardSpacing.m,
                ),
            )
            if (surfArt) {
                // Anchored to the bottom: the beach keeps its 170 dp composition at the bottom of
                // the box (above the bleed), and a taller box only adds empty tonal sky above it.
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val sceneHeight = maxHeight - bleedBottom
                    val water = LIST_END_ART_HEIGHT * (1f - SurfSceneVariant.ListEnd.horizon)
                    val horizon = if (maxHeight > 0.dp) (sceneHeight - water) / maxHeight else 0f
                    SurfScene(
                        SurfSceneVariant.ListEnd,
                        Modifier.fillMaxSize(),
                        horizon = horizon.coerceIn(0f, 1f),
                    )
                }
            }
        },
        modifier = Modifier.fillMaxWidth(),
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val label = measurables[0].measure(Constraints(maxWidth = width))
        // The scene: at least 170 dp, or the rest of [minHeightPx]; drawn [bleedBottom] taller
        // than it reports, into the list's bottom padding behind the tab bar.
        val artHeight = if (measurables.size > 1) {
            maxOf(LIST_END_ART_HEIGHT.roundToPx(), minHeightPx - label.height)
        } else {
            0
        }
        val art = measurables.getOrNull(1)
            ?.measure(Constraints.fixed(width, artHeight + bleedBottom.roundToPx()))
        layout(width, label.height + artHeight) {
            label.placeRelative((width - label.width) / 2, 0)
            art?.placeRelative(0, label.height)
        }
    }
}

/**
 * Minimum height (px) of the end-of-list item so that a short list fills its viewport: the
 * viewport minus the list's [paddingPx] and every other item, when all items are laid out (the first
 * visible is item 0 and every item is visible). 0 for a list longer than the viewport, where the
 * item keeps its natural height and scrolls after the last row. [visible] holds (is the end item,
 * size px) for each visible item.
 */
internal fun listEndMinHeightPx(
    viewportPx: Int,
    paddingPx: Int,
    totalItems: Int,
    firstVisibleIndex: Int,
    visible: List<Pair<Boolean, Int>>,
): Int {
    if (viewportPx <= 0 || firstVisibleIndex != 0 || visible.size != totalItems) return 0
    if (visible.none { it.first }) return 0
    val others = visible.filterNot { it.first }.sumOf { it.second }
    return (viewportPx - paddingPx - others).coerceAtLeast(0)
}

private val LIST_END_ART_HEIGHT = 170.dp
