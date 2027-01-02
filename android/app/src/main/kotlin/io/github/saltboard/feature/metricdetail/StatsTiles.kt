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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.components.ChoiceLabelFit
import io.github.saltboard.core.ui.spokenParts
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.metricNumber

/** A stats tile: [label] over [value]; [spoken] is the value as TalkBack reads it, in words. */
internal data class StatsTile(val label: String, val value: String, val spoken: String = value)

/**
 * Stats tiles (label over value) on the inner grey of the neutral card, inside a History card:
 * equal shares of one row, or below each other at the full width when a share is too narrow for a
 * value with its unit or for a whole word of a label (200 % font on a small phone). All values have
 * one size, the largest at which every one of them fits.
 */
@Composable
internal fun StatsTiles(tiles: List<StatsTile>) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // In whole pixels, each gap and padding rounded on its own, as the row lays them out.
        val padding = with(LocalDensity.current) { SaltboardSpacing.s.roundToPx() * 2 }
        val gap = with(LocalDensity.current) { SaltboardSpacing.xs.roundToPx() }
        val share = (constraints.maxWidth - gap * (tiles.size - 1)) / tiles.size - padding
        val inRow = valueSize(tiles, share).takeIf { labelsFit(tiles, share) }
        if (inRow != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs)) {
                tiles.forEach { Tile(it, inRow, Modifier.weight(1f)) }
            }
        } else {
            val size = valueSize(tiles, constraints.maxWidth - padding) ?: MIN_VALUE
            Column(verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs)) {
                tiles.forEach { Tile(it, size, Modifier.fillMaxWidth()) }
            }
        }
    }
}

/**
 * The largest size, from that of the style down to [MIN_VALUE], at which the value of every tile
 * stands on one line of [width] pixels; null when there is none.
 */
@Composable
private fun valueSize(tiles: List<StatsTile>, width: Int): TextUnit? {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val locale = Format.locale()
    val style = valueStyle()
    val values = tiles.map { it.value }
    return remember(values, width, density, locale, style) {
        generateSequence(style.fontSize.value) { it - SIZE_STEP }
            .takeWhile { it >= MIN_VALUE.value }
            .map { it.sp }
            .firstOrNull { size ->
                val sized = style.copy(fontSize = size)
                values.all { measurer.measure(it, sized, softWrap = false).size.width <= width }
            }
    }
}

/** Whether every label breaks only between words on [width] pixels. */
@Composable
private fun labelsFit(tiles: List<StatsTile>, width: Int): Boolean {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val locale = Format.locale()
    val style = MaterialTheme.typography.labelMedium
    val labels = tiles.map { it.label }
    return remember(labels, width, density, locale, style) {
        width > 0 && labels.all { label ->
            val layout = measurer.measure(label, style, constraints = Constraints(0, width))
            ChoiceLabelFit.fits(layout, Int.MAX_VALUE, locale)
        }
    }
}

@Composable
private fun valueStyle(): TextStyle = MaterialTheme.typography.titleLarge.metricNumber()

@Composable
private fun Tile(tile: StatsTile, valueSize: TextUnit, modifier: Modifier) {
    val spoken = spokenParts(tile.label, tile.spoken)
    Column(
        modifier
            .clip(MaterialTheme.shapes.small)
            .background(SaltboardTheme.topics.inner.container)
            .padding(SaltboardSpacing.s)
            // One text with the unit in words; the visible symbol is never read (#285).
            .clearAndSetSemantics { contentDescription = spoken },
        verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.numberToLabel),
    ) {
        Text(
            tile.label,
            style = MaterialTheme.typography.labelMedium,
            color = SaltboardTheme.topics.inner.secondaryContent,
        )
        Text(
            tile.value,
            style = valueStyle().copy(fontSize = valueSize),
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** The smallest size of the values before the tiles go below each other. */
private val MIN_VALUE = 14.sp

/** How much smaller the next size is that is tried, in sp. */
private const val SIZE_STEP = 0.5f
