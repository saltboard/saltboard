// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.chart

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.theme.SaltboardCorners
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.tabularNumbers
import java.time.LocalDate

/**
 * Month calendar heat-grid (design.md section 4): 7 columns starting Monday, each day tinted with
 * the steps series color ([SaltboardTheme.colors] `seriesSteps`) by [levels] (0..4, null = no data), a dot on [dotDays] (activity days)
 * and a 2 dp outline on [today]. Cells are 48 dp tall; past days and today open [onDayClick]
 * (docs/ux-period-navigation.md section 5). Each cell is its own TalkBack node ([cellDescription]);
 * [description] is a summary heading read before the grid. The [weekdayLabels] header row reads
 * only [description]: TalkBack would read narrow initials as letters ("Capital M"), and each cell
 * already says its date with the weekday (#161).
 */
@Composable
fun CalendarHeatGrid(
    days: List<LocalDate>,
    levels: List<Int?>,
    dotDays: Set<LocalDate>,
    today: LocalDate,
    weekdayLabels: List<String>,
    description: String,
    modifier: Modifier = Modifier,
    onDayClick: ((LocalDate) -> Unit)? = null,
    openDayLabel: String? = null,
    cellDescription: ((Int) -> String)? = null,
) {
    if (days.isEmpty()) return
    val primary = SaltboardTheme.colors.seriesSteps
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    val empty = MaterialTheme.colorScheme.surfaceContainerHighest
    val onSurface = MaterialTheme.colorScheme.onSurface
    val alphas = listOf(0.12f, 0.28f, 0.45f, 0.65f, 1f)
    val leading = days.first().dayOfWeek.value - 1
    val cells: List<Int?> = List(leading) { null } + days.indices.toList()
    val weeks = cells.chunked(7)
    val textStyle = MaterialTheme.typography.labelSmall.tabularNumbers()

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().clearAndSetSemantics {
                heading()
                contentDescription = description
            },
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            weekdayLabels.take(7).forEach { label ->
                Text(
                    label,
                    modifier = Modifier.weight(1f),
                    style = textStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
        weeks.forEach { week ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (slot in 0 until 7) {
                    val index = week.getOrNull(slot)
                    if (index == null) {
                        Spacer(Modifier.weight(1f).height(48.dp))
                        continue
                    }
                    val date = days[index]
                    val level = levels.getOrNull(index)
                    val background = if (level ==
                        null
                    ) {
                        empty
                    } else {
                        primary.copy(alpha = alphas[level.coerceIn(0, 4)])
                    }
                    val content = if (level != null && level >= 3) onPrimary else onSurface
                    val future = date.isAfter(today)
                    val shape = MaterialTheme.shapes.small
                    val clickModifier = if (onDayClick != null && !future) {
                        Modifier.clickable(onClickLabel = openDayLabel, role = Role.Button) {
                            onDayClick(date)
                        }
                    } else {
                        Modifier
                    }
                    val cellSemantics = cellDescription?.let { describe ->
                        Modifier.clearAndSetSemantics {
                            contentDescription = describe(index)
                            if (onDayClick != null &&
                                !future
                            ) {
                                onClick(label = openDayLabel) {
                                    onDayClick(date)
                                    true
                                }
                            }
                        }
                    } ?: Modifier
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(shape)
                            .background(if (future) Color.Transparent else background)
                            .then(
                                if (date ==
                                    today
                                ) {
                                    Modifier.border(2.dp, primary, shape)
                                } else {
                                    Modifier
                                },
                            )
                            .then(clickModifier)
                            .then(cellSemantics),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                Format.integer(date.dayOfMonth),
                                style = textStyle,
                                color = if (future) {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                        alpha = 0.5f,
                                    )
                                } else {
                                    content
                                },
                            )
                            Box(
                                Modifier
                                    .padding(top = 2.dp)
                                    .size(4.dp)
                                    .clip(SaltboardCorners.Circle)
                                    .background(
                                        if (date in
                                            dotDays
                                        ) {
                                            content
                                        } else {
                                            Color.Transparent
                                        },
                                    ),
                            )
                        }
                    }
                }
            }
        }
    }
}
