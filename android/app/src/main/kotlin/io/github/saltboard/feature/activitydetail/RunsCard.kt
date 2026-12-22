// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.spokenDuration
import io.github.saltboard.core.ui.spokenValue
import io.github.saltboard.core.ui.theme.SaltboardCorners
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.tabularNumbers

/** Runs (waves) inside the activity: summary tiles and a selectable list; the selected run is highlighted on the map. */
@Composable
internal fun RunsCard(
    runs: RunsUi,
    color: Color,
    selected: Int?,
    hasMap: Boolean,
    onSelect: (Int) -> Unit,
) {
    SaltboardCard {
        Column(
            Modifier.padding(vertical = SaltboardSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
        ) {
            Column(Modifier.padding(horizontal = SaltboardSpacing.cardPadding)) {
                Text(
                    stringResource(R.string.act_runs_title),
                    style = MaterialTheme.typography.titleMedium,
                )
                if (hasMap) {
                    Text(
                        stringResource(R.string.act_runs_hint),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            val columns = if (LocalDensity.current.fontScale > 1.3f) 2 else 3
            // In run scope the stats grid already shows that run: the card is just the list.
            if (selected ==
                null
            ) {
                Column(
                    Modifier.padding(horizontal = SaltboardSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
                ) {
                    runs.summary.chunked(columns).forEach { row ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
                        ) {
                            row.forEach { StatTile(it, Modifier.weight(1f)) }
                            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            Column {
                runs.rows.forEach { row ->
                    RunRowItem(
                        row,
                        color,
                        selected == row.number,
                        hasMap = hasMap,
                        onSelect = onSelect,
                    )
                }
            }
        }
    }
}

/** "Run 1, longest, 1.20 kilometers, 2 minutes 32 seconds, avg 28.1 kilometers per hour, …". */
@Composable
private fun runDescription(row: RunRow): String = listOfNotNull(
    stringResource(R.string.act_run_number, row.number),
    if (row.isLongest) stringResource(R.string.act_run_longest).lowercase() else null,
    row.distance?.let { spokenValue(it.number, it.unit) },
    row.durationSeconds?.let { spokenDuration(it, withSeconds = true) },
    row.avgSpeed?.let {
        stringResource(R.string.act_run_avg, spokenValue(it.number, it.unit))
    },
    row.maxSpeed?.let {
        stringResource(R.string.act_run_max, spokenValue(it.number, it.unit))
    },
).joinToString(", ")

@Composable
private fun RunRowItem(
    row: RunRow,
    color: Color,
    isSelected: Boolean,
    hasMap: Boolean,
    onSelect: (Int) -> Unit,
) {
    val markerColor = if (row.isLongest) LONGEST_RUN_ACCENT else color
    val clickLabel = scopeRowClickLabel(isSelected, hasMap)
    val spoken = runDescription(row)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (isSelected) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent,
            )
            .clickable(onClickLabel = clickLabel, role = Role.Button) { onSelect(row.number) }
            .semantics { selected = isSelected }
            .padding(horizontal = SaltboardSpacing.cardPadding, vertical = SaltboardSpacing.xs)
            // After the click and the state, which it would clear: the values are read in words.
            .clearAndSetSemantics { contentDescription = spoken },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
    ) {
        Box(
            Modifier.size(28.dp).clip(SaltboardCorners.Circle).background(markerColor),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                Format.integer(row.number),
                style = MaterialTheme.typography.labelLarge.tabularNumbers(),
                color = if (markerColor.luminance() > 0.45f) Color.Black else Color.White,
            )
        }
        Column(Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
            ) {
                val main = listOfNotNull(
                    row.distance?.let { "${it.number} ${it.unit}" },
                    row.durationSeconds?.let(Format::clock),
                ).joinToString(" · ")
                Text(
                    main.ifEmpty { stringResource(R.string.act_run_number, row.number) },
                    style = MaterialTheme.typography.titleSmall.tabularNumbers(),
                )
                if (row.isLongest) {
                    Text(
                        stringResource(R.string.act_run_longest),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            val speeds = listOfNotNull(
                row.avgSpeed?.let {
                    stringResource(R.string.act_run_avg, "${it.number} ${it.unit}")
                },
                row.maxSpeed?.let {
                    stringResource(R.string.act_run_max, "${it.number} ${it.unit}")
                },
            ).joinToString(" · ")
            if (speeds.isNotEmpty()) {
                Text(
                    speeds,
                    style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
