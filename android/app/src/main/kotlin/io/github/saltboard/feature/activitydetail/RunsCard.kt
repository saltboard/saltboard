// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import io.github.saltboard.R
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.spokenDuration
import io.github.saltboard.core.ui.spokenValue
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.core.ui.unbroken

/** More waves than this collapse to the first [COLLAPSED_WAVES] and a "Show all" button. */
private const val COLLAPSE_ABOVE = 12

private const val COLLAPSED_WAVES = 10

/**
 * The waves (FIT runs) inside the activity, one under the other; the [selected] one is marked. They
 * are read here and chosen with the chips ([ScopeBar]); their count, the longest and the fastest
 * stand on the strong card.
 */
@Composable
internal fun RunsCard(runs: RunsUi, color: Color, selected: Int?, modifier: Modifier = Modifier) {
    var showAll by rememberSaveable { mutableStateOf(false) }
    val collapsed = !showAll && runs.count > COLLAPSE_ABOVE
    SaltboardCard(modifier) {
        Column(
            Modifier.padding(vertical = SaltboardSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
        ) {
            Text(
                stringResource(R.string.act_runs_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier
                    .padding(horizontal = SaltboardSpacing.cardPadding)
                    .semantics { heading() },
            )
            Column {
                val rows = if (collapsed) runs.rows.take(COLLAPSED_WAVES) else runs.rows
                rows.forEach { RunRowItem(it, color, selected == it.number) }
            }
            if (collapsed) ShowAllButton(runs.count) { showAll = true }
        }
    }
}

/** "Wave 1, longest, 1.20 kilometers, 2 minutes 32 seconds, avg 28.1 kilometers per hour, …". */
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RunRowItem(row: RunRow, color: Color, isSelected: Boolean) {
    val spoken = runDescription(row)
    val quiet = SaltboardTheme.topics.neutral.secondaryContent
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(selectedRowColor(isSelected))
            .padding(horizontal = SaltboardSpacing.cardPadding, vertical = SaltboardSpacing.xs)
            .clearAndSetSemantics {
                contentDescription = spoken
                if (isSelected) selected = true
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
    ) {
        NumberDisc(row.number, if (row.isLongest) LONGEST_RUN_ACCENT else color)
        Column(Modifier.weight(1f)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                val main = listOfNotNull(
                    row.distance?.let { unbroken("${it.number} ${it.unit}") },
                    row.durationSeconds?.let(Format::clock),
                ).joinToString("\u00A0· ")
                Text(
                    main.ifEmpty { stringResource(R.string.act_run_number, row.number) },
                    style = MaterialTheme.typography.titleSmall.tabularNumbers(),
                )
                if (row.isLongest) {
                    Text(
                        stringResource(R.string.act_run_longest),
                        style = MaterialTheme.typography.bodyMedium,
                        color = quiet,
                    )
                }
            }
            val speeds = listOfNotNull(
                row.avgSpeed?.let {
                    stringResource(R.string.act_run_avg, unbroken("${it.number} ${it.unit}"))
                },
                row.maxSpeed?.let {
                    stringResource(R.string.act_run_max, unbroken("${it.number} ${it.unit}"))
                },
            ).joinToString("\u00A0· ")
            if (speeds.isNotEmpty()) {
                Text(
                    speeds,
                    style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
                    color = quiet,
                )
            }
        }
    }
}
