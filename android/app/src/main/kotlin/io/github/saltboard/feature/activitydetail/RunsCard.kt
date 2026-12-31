// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.annotation.StringRes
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
import io.github.saltboard.core.ui.spokenActivityDuration
import io.github.saltboard.core.ui.spokenLabel
import io.github.saltboard.core.ui.spokenParts
import io.github.saltboard.core.ui.spokenValue
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.core.ui.unbroken

/**
 * The waves, or the runs of a snow sport (both FIT runs), one under the other; the [selected] one
 * is marked. They are read here and chosen with the chips ([ScopeBar]); their count, the longest
 * and the fastest stand on the strong card.
 */
@Composable
internal fun RunsCard(runs: RunsUi, color: Color, selected: Int?, modifier: Modifier = Modifier) {
    var showAll by rememberSaveable { mutableStateOf(false) }
    val words = RowWords.of(runs.noun)
    val folded = !showAll && runs.count > COLLAPSE_ABOVE
    SaltboardCard(modifier) {
        Column(
            Modifier.padding(vertical = SaltboardSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
        ) {
            Text(
                stringResource(words.title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier
                    .padding(horizontal = SaltboardSpacing.cardPadding)
                    .semantics { heading() },
            )
            Column {
                val rows =
                    if (folded) foldedRows(runs.rows) { it.number == selected } else runs.rows
                rows.forEach { RunRowItem(it, words, color, selected == it.number) }
            }
            if (folded) ShowAllButton(runs.count) { showAll = true }
        }
    }
}

/** What the rows are called: the waves of a water sport or the runs of a snow sport. */
private enum class RowWords(
    @param:StringRes val title: Int,
    @param:StringRes val number: Int,
    @param:StringRes val longest: Int,
) {
    Waves(R.string.act_waves_title, R.string.act_wave_number, R.string.act_wave_longest),
    Runs(R.string.act_runs_title, R.string.act_run_number, R.string.act_run_longest),
    ;

    companion object {
        fun of(noun: ScopeNoun): RowWords = if (noun == ScopeNoun.Run) Runs else Waves
    }
}

/**
 * "Wave 1, Longest, 1.20 kilometers, 2 minutes 32 seconds, average 28.1 kilometers per hour, …".
 */
@Composable
private fun runDescription(row: RunRow, words: RowWords): String = spokenParts(
    stringResource(words.number, row.number),
    if (row.isLongest) stringResource(words.longest) else null,
    row.distance?.let { spokenValue(it.number, it.unit) },
    row.durationSeconds?.let { spokenActivityDuration(it, withSeconds = true) },
    row.avgSpeed?.let {
        spokenLabel(R.string.act_run_avg, spokenValue(it.number, it.unit))
    },
    row.maxSpeed?.let {
        spokenLabel(R.string.act_run_max, spokenValue(it.number, it.unit))
    },
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RunRowItem(row: RunRow, words: RowWords, color: Color, isSelected: Boolean) {
    val spoken = runDescription(row, words)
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
        NumberDisc(row.number, if (row.isLongest) SaltboardTheme.colors.longest else color)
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
                    main.ifEmpty { stringResource(words.number, row.number) },
                    style = MaterialTheme.typography.titleSmall.tabularNumbers(),
                )
                if (row.isLongest) {
                    Text(
                        stringResource(words.longest),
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
