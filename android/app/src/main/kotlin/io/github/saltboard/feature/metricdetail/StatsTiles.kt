// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.components.AutoSizeNumber
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.metricNumber

/** A stats tile: [label] over [value]; [spoken] is the value as TalkBack reads it, in words. */
internal data class StatsTile(val label: String, val value: String, val spoken: String = value)

/**
 * Stats tiles (label over value) on `surfaceContainer`, inside a History card: equal shares of one
 * row, or below each other at the full width when a share is too narrow for a value with its unit
 * or for a whole word of a label (200 % font on a small phone).
 */
@Composable
internal fun StatsTiles(tiles: List<StatsTile>) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gaps = SaltboardSpacing.xs * (tiles.size - 1)
        val share = (maxWidth - gaps) / tiles.size - SaltboardSpacing.s * 2
        if (tilesFit(tiles, share)) {
            Row(horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs)) {
                tiles.forEach { Tile(it, Modifier.weight(1f)) }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs)) {
                tiles.forEach { Tile(it, Modifier.fillMaxWidth()) }
            }
        }
    }
}

/**
 * Whether every tile's content fits a [width]: the value on one line at the smallest size
 * [AutoSizeNumber] shrinks it to, and the label broken only between words.
 */
@Composable
private fun tilesFit(tiles: List<StatsTile>, width: Dp): Boolean {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val locale = Format.locale()
    val labelStyle = MaterialTheme.typography.labelMedium
    val valueStyle = MaterialTheme.typography.titleLarge.metricNumber().copy(fontSize = MIN_VALUE)
    return remember(tiles, width, density, locale, labelStyle, valueStyle) {
        val widthPx = with(density) { width.toPx() }.toInt()
        widthPx > 0 && tiles.all { tile ->
            val label =
                measurer.measure(tile.label, labelStyle, constraints = Constraints(0, widthPx))
            val value = measurer.measure(tile.value, valueStyle, softWrap = false)
            value.size.width <= widthPx && ChoiceLabelFit.fits(label, Int.MAX_VALUE, locale)
        }
    }
}

@Composable
private fun Tile(tile: StatsTile, modifier: Modifier) {
    Column(
        modifier
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(SaltboardSpacing.s)
            // One text with the unit in words; the visible symbol is never read (#285).
            .clearAndSetSemantics { contentDescription = "${tile.label}, ${tile.spoken}" },
        verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.numberToLabel),
    ) {
        Text(
            tile.label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        AutoSizeNumber(
            tile.value,
            style = MaterialTheme.typography.titleLarge.metricNumber(),
            minFontSize = MIN_VALUE,
        )
    }
}

/** The smallest size a tile's value shrinks to before the tiles go below each other. */
private val MIN_VALUE = 14.sp
