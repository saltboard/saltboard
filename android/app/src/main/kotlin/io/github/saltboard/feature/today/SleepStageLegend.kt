// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.CompactLayout
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.currentFontScale
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.core.ui.windowWidthDp
import kotlin.math.roundToInt

/**
 * Stage legend: equal columns, the word over the duration (4 × 1; 2 × 2 at large font scales and
 * on narrow phones, [CompactLayout.gridColumns]). A duration whose hours and minutes do not fit
 * its column on one line sets the minutes on a second line, never cutting them off (#178: "1時間
 * 11分" in a quarter row).
 */
@Composable
internal fun StageLegend(items: List<Triple<String, List<String>, Color>>) {
    val perRow = CompactLayout.gridColumns(4, windowWidthDp(), currentFontScale())
    val labelStyle = MaterialTheme.typography.labelMedium.copy(hyphens = Hyphens.Auto)
    Column(verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs)) {
        items.chunked(perRow).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { (label, parts, color) ->
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(
                                    8.dp,
                                ).clip(MaterialTheme.shapes.extraSmall).background(color),
                            )
                            Spacer(Modifier.width(SaltboardSpacing.xs))
                            // Wraps (hyphenated) before it ellipsizes: "Бодрствование" in a quarter row.
                            Text(
                                label,
                                style = labelStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        FlowRow(
                            modifier = Modifier.padding(
                                start = SaltboardSpacing.s + SaltboardSpacing.xxs,
                            ),
                            horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
                        ) {
                            parts.forEach { part ->
                                Text(
                                    part,
                                    style = MaterialTheme.typography.labelLarge.tabularNumbers(),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }
                repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/**
 * A stage's duration in the legend: its hours and its minutes (`1h`, `11m`), which [StageLegend]
 * keeps together on one line when they fit.
 */
internal fun stageDurationParts(seconds: Int): List<String> {
    val (hours, minutes) = sleepHoursMinutes(seconds)
    return Format.hoursMinutesParts(hours, minutes)
}

/**
 * [seconds] rounded to whole minutes and split into hours and minutes: the one rounding of the
 * Sleep card's durations, so the legend and the TalkBack text always show the same value.
 */
internal fun sleepHoursMinutes(seconds: Int): Pair<Long, Long> {
    val totalMinutes = (seconds / 60.0).roundToInt()
    return totalMinutes / 60L to totalMinutes % 60L
}
