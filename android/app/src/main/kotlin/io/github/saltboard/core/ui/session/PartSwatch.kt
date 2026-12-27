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
import androidx.compose.ui.graphics.PathEffect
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

/** A piece of the line of the part at [index], in its colour and style on the map and charts. */
@Composable
fun PartSwatch(index: Int, modifier: Modifier = Modifier) {
    val color = SaltboardTheme.parts.of(index)
    Canvas(modifier.size(width = 18.dp, height = 12.dp)) {
        val width = 3.dp.toPx()
        drawLine(
            color,
            Offset(width / 2, size.height / 2),
            Offset(size.width - width / 2, size.height / 2),
            strokeWidth = width,
            cap = StrokeCap.Round,
            pathEffect = PartLines.intervals(index, width)?.let { PathEffect.dashPathEffect(it) },
        )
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
