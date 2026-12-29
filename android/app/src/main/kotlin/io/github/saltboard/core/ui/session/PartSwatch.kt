// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.session

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.theme.PartLines
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme

/** "Part 1" for the part at [index] (from 0). */
@Composable
fun partName(index: Int): String = stringResource(R.string.joined_part, Format.integer(index + 1))

/** Width of [PartSwatch] and of its line: room for two dashes, or a dash between two dots. */
private val SWATCH_WIDTH = 26.dp
private val SWATCH_LINE = 3.dp

/**
 * A piece of the line of the part at [index], in its colour and style on the map and charts. It
 * holds whole dashes and dots only ([PartLines.marks]), as a cut one looks like another style.
 */
@Composable
fun PartSwatch(index: Int, modifier: Modifier = Modifier) {
    val color = SaltboardTheme.parts.of(index)
    Canvas(modifier.size(width = SWATCH_WIDTH, height = 12.dp)) {
        val width = SWATCH_LINE.toPx()
        val marks = PartLines.marks(index, size.width / width - 1)
        val left = (size.width - marks.last().endInclusive * width) / 2
        marks.forEach {
            drawLine(
                color,
                Offset(left + it.start * width, center.y),
                Offset(left + it.endInclusive * width, center.y),
                strokeWidth = width,
                cap = StrokeCap.Round,
            )
        }
    }
}

/** "Part 1" beside its [PartSwatch], which is decorative. */
@Composable
fun PartLabel(index: Int, modifier: Modifier = Modifier) {
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
    ) {
        PartSwatch(index)
        Text(partName(index), style = MaterialTheme.typography.labelLarge)
    }
}
