// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.saltboard.R
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.session.SessionMetric
import io.github.saltboard.core.ui.session.metricUnit
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.unitGap
import io.github.saltboard.data.repository.PartState

/** Parts side by side under the strip; more continue on the next row. */
internal const val SHARE_PARTS_PER_ROW = 4

/** Height (px) of the strip of parts and breaks. */
private const val STRIP_PX = 18

/** Diameter (px) of a part's number beside its values. */
private const val NUMBER_PX = 48

/**
 * The joined sessions in the text panel (3.5): a strip with a bar per part and a dotted line per
 * break, true to scale ([shareStrip]), and under it each part's number and values. The number and
 * color are those of the part's track on the map. [large] is the size of the roomier card.
 */
@Composable
internal fun PartsStrip(model: ShareCardModel, large: Boolean) {
    val parts = model.content.parts
    val palette = model.palette
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            shareStrip(parts).forEachIndexed { i, width ->
                if (i % 2 == 0) {
                    val ready = parts[i / 2].state == PartState.Ready
                    val color = palette.parts.of(i / 2)
                    Box(
                        Modifier
                            .weight(width)
                            .height(STRIP_PX.dp)
                            .clip(SaltboardTheme.corners.capsule)
                            .background(if (ready) color else color.copy(alpha = 0.35f)),
                    )
                } else {
                    BreakLine(palette.inkSecondary, Modifier.weight(width).height(STRIP_PX.dp))
                }
            }
        }
        parts.withIndex().chunked(SHARE_PARTS_PER_ROW).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                row.forEach { (i, part) -> PartValues(i, part, palette, large) }
                // Later rows keep the columns of the first one.
                val empty = minOf(parts.size, SHARE_PARTS_PER_ROW) - row.size
                repeat(empty) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun BreakLine(color: Color, modifier: Modifier) {
    Canvas(modifier) {
        val y = size.height / 2
        drawLine(
            color,
            Offset(DOT_GAP_PX, y),
            Offset(size.width - DOT_GAP_PX, y),
            strokeWidth = 5f,
            cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.1f, DOT_GAP_PX)),
        )
    }
}

private const val DOT_GAP_PX = 12f

/** A part's number and values, or that it is not there yet. */
@Composable
private fun RowScope.PartValues(
    index: Int,
    part: SharePart,
    palette: SharePalette,
    large: Boolean,
) {
    // One TalkBack stop per part: its number and its values.
    Row(
        Modifier.weight(1f).semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier
                .size(NUMBER_PX.dp)
                .clip(SaltboardTheme.corners.capsule)
                .background(palette.parts.of(index)),
            contentAlignment = Alignment.Center,
        ) {
            Text(Format.integer(index + 1), style = partNumberStyle(palette))
        }
        Column {
            val main = when (part.state) {
                PartState.Ready -> part.metrics.getOrNull(0)?.let { valueText(it) }.orEmpty()
                PartState.Loading -> "–"
                PartState.Missing -> stringResource(R.string.share_part_not_loaded)
            }
            Text(
                main,
                style = TextStyle(
                    fontSize = (if (large) 34 else 30).sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.ink,
                    fontFeatureSettings = "tnum",
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                part.metrics.getOrNull(1)?.let { valueText(it) }.orEmpty(),
                style = TextStyle(
                    fontSize = (if (large) 30 else 28).sp,
                    color = palette.inkSecondary,
                    fontFeatureSettings = "tnum",
                ),
                maxLines = 1,
            )
        }
    }
}

/** The number of a part, on its color. */
internal fun partNumberStyle(palette: SharePalette) =
    TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold, color = palette.parts.ink)

@Composable
internal fun valueText(metric: SessionMetric): String =
    metricUnit(metric).let { (metric.number + unitGap(it) + it).trim() }
