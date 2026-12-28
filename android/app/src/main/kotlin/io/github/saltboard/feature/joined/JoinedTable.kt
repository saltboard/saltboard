// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.joined

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import io.github.saltboard.R
import io.github.saltboard.core.ui.CompactLayout
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.components.WholeWordsText
import io.github.saltboard.core.ui.currentFontScale
import io.github.saltboard.core.ui.listText
import io.github.saltboard.core.ui.session.PartLabel
import io.github.saltboard.core.ui.session.PartSwatch
import io.github.saltboard.core.ui.session.partName
import io.github.saltboard.core.ui.spokenActivityDuration
import io.github.saltboard.core.ui.spokenList
import io.github.saltboard.core.ui.spokenParts
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.core.ui.unbroken
import io.github.saltboard.core.ui.windowWidthDp

/** Effective widths (dp) of the table's label column and of a value like "1:24:17". */
private const val LABEL_DP = 104f
private const val VALUE_DP = 58f

/** Gutters and paddings (dp) beside the table. */
private const val MARGINS_DP = 64f

/** Whether a table with [parts] columns and the whole fits an effective [width] (dp). */
internal fun tableFits(width: Float, parts: Int): Boolean =
    width - MARGINS_DP >= LABEL_DP + VALUE_DP * (parts + 1)

/**
 * The parts side by side with the whole last. Where that is too narrow (many parts, a large font),
 * each number gets a line of its own under the row's label. TalkBack reads a row at a time.
 */
@Composable
internal fun JoinedTable(ui: JoinedUi, modifier: Modifier = Modifier) {
    val width = CompactLayout.effectiveWidthDp(windowWidthDp(), currentFontScale())
    val wide = tableFits(width, ui.parts.size)
    SaltboardCard(modifier) {
        Column(
            Modifier.padding(
                horizontal = SaltboardSpacing.cardPadding,
                vertical = SaltboardSpacing.xs,
            ),
        ) {
            if (wide) HeaderRow(ui.parts.size)
            ui.rows.forEachIndexed { i, row ->
                if (wide || i > 0) HorizontalDivider()
                val spoken = spokenRow(row)
                val line = Modifier
                    .fillMaxWidth()
                    .clearAndSetSemantics { contentDescription = spoken }
                    .padding(vertical = SaltboardSpacing.s)
                if (wide) WideRow(row, line) else StackedRow(row, line)
            }
        }
    }
}

/** The names of the columns; each row says them itself to TalkBack. */
@Composable
private fun HeaderRow(parts: Int) {
    Row(
        Modifier
            .fillMaxWidth()
            .clearAndSetSemantics {}
            .padding(vertical = SaltboardSpacing.s),
        verticalAlignment = Alignment.Bottom,
    ) {
        Spacer(Modifier.weight(LABEL_DP))
        repeat(parts) { i ->
            Column(Modifier.weight(VALUE_DP), horizontalAlignment = Alignment.End) {
                PartSwatch(i)
                Text(
                    partName(i),
                    style = MaterialTheme.typography.labelLarge,
                    textAlign = TextAlign.End,
                )
            }
        }
        Text(
            stringResource(R.string.joined_whole),
            Modifier.weight(VALUE_DP),
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.End,
        )
    }
}

@Composable
private fun WideRow(row: JoinedRow, modifier: Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        WholeWordsText(
            rowLabel(row),
            MaterialTheme.typography.bodyMedium,
            Modifier.weight(LABEL_DP),
        )
        row.cells.forEach { Number(it, row.unit, Modifier.weight(VALUE_DP)) }
        Number(row.whole, row.unit, Modifier.weight(VALUE_DP), bold = true)
    }
}

@Composable
private fun StackedRow(row: JoinedRow, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs)) {
        WholeWordsText(rowLabel(row), MaterialTheme.typography.titleSmall)
        row.cells.forEachIndexed { i, cell ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                PartLabel(i, Modifier.weight(1f))
                Number(cell, row.unit)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.joined_whole),
                Modifier.weight(1f),
                style = MaterialTheme.typography.labelLarge,
            )
            Number(row.whole, row.unit, bold = true)
        }
    }
}

@Composable
private fun Number(
    cell: JoinedCell,
    unit: String?,
    modifier: Modifier = Modifier,
    bold: Boolean = false,
) {
    Text(
        cellText(cell, unit),
        modifier,
        style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
        fontWeight = if (bold) FontWeight.SemiBold else null,
        textAlign = TextAlign.End,
    )
}

/** "Max speed, km/h"; the label alone for a count or a time. */
@Composable
private fun rowLabel(row: JoinedRow): String =
    listText(listOfNotNull(stringResource(row.label), row.unit?.let(::unbroken)))

/** "Max speed, Part 1: 21.7 kilometers per hour, Part 2: …, Whole: …". */
@Composable
private fun spokenRow(row: JoinedRow): String {
    val parts = row.cells.mapIndexed { i, cell ->
        stringResource(R.string.joined_part_value, Format.integer(i + 1), spokenCell(cell))
    }
    val whole = stringResource(R.string.joined_whole_value, spokenCell(row.whole))
    return spokenList(listOf(stringResource(row.label)) + parts + whole)
}

/** The breaks and the time from the first start to the last end, with their clock times. */
@Composable
internal fun BreakCard(ui: JoinedUi, modifier: Modifier = Modifier) {
    val elapsed = ui.elapsedSeconds ?: return
    SaltboardCard(modifier) {
        Column(
            Modifier.padding(SaltboardSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
        ) {
            ui.breaks.forEach {
                TimeLine(R.string.joined_break, it.seconds, windowText(it.from, it.to))
            }
            // The part that ends last; not always the one that started last.
            val end = ui.parts.mapNotNull { it.end }.maxOrNull()
            TimeLine(
                R.string.joined_start_to_finish,
                elapsed,
                windowText(ui.parts.firstOrNull()?.start, end),
            )
        }
    }
}

@Composable
private fun TimeLine(label: Int, seconds: Double, window: String?) {
    val name = stringResource(label)
    val spoken = spokenParts(name, spokenActivityDuration(seconds, withSeconds = true), window)
    Row(
        Modifier
            .fillMaxWidth()
            .clearAndSetSemantics { contentDescription = spoken },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleSmall)
            window?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = SaltboardTheme.topics.neutral.secondaryContent,
                )
            }
        }
        Text(clock(seconds), style = MaterialTheme.typography.titleLarge.tabularNumbers())
    }
}
