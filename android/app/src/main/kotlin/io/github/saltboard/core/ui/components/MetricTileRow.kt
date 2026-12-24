// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.CompactLayout
import io.github.saltboard.core.ui.TileForm
import io.github.saltboard.core.ui.currentFontScale
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.windowWidthDp

/**
 * What the tiles of one [MetricTileRow] or [MetricTilePair] share. The tiles of a pair have the room
 * for a [large] badge and number.
 */
class TileRowScope internal constructor(
    internal val form: TileForm,
    internal val large: Boolean = false,
) {
    /** The side padding of the card's text, for a footer that lines up with it. */
    val sidePadding: Dp get() = when {
        form.ownRow -> SaltboardSpacing.cardPadding
        large -> SaltboardSpacing.s
        else -> SaltboardSpacing.xs
    }

    /** The text is so large that a line holds one item: a unit then takes a line of its own. */
    val oneItemPerLine: Boolean get() = form == TileForm.OwnRowOnePerLine

    /** Height (px) of the row's tallest label. */
    private var labelHeight by mutableIntStateOf(0)

    /**
     * Gives the label of a tile in a shared row the height of the row's tallest one, so the
     * numbers under them line up: a label can need two lines, and an Arabic line is taller than a
     * Latin one ("HRV").
     */
    @Composable
    internal fun Modifier.sharedLabelHeight(): Modifier {
        if (form.ownRow) return this
        val height = with(LocalDensity.current) { labelHeight.toDp() }
        return onSizeChanged { labelHeight = maxOf(labelHeight, it.height) }.heightIn(min = height)
    }
}

/**
 * Tiles of equal width and height side by side, as tall as the tallest needs. They stand one under
 * the other, each as tall as its own content, when the window is narrow for its text size
 * ([CompactLayout.tileForm]), or when a word of a tile is wider than its share of the row, which
 * the system's bold text or a wider system font can cause: the word gets a wider tile instead of a
 * break inside it.
 */
@Composable
fun MetricTileRow(modifier: Modifier = Modifier, content: @Composable TileRowScope.() -> Unit) {
    val width = windowWidthDp()
    val fontScale = currentFontScale()
    val scope = remember(width, fontScale) {
        TileRowScope(CompactLayout.tileForm(width, fontScale))
    }
    TileLayout(scope, modifier, content)
}

/**
 * [MetricTileRow] for two tiles, each half as wide as the screen. The labels stand beside the badges
 * while the widest of [labels] fits there on one line, else both go under them ([CompactLayout.pairForm]),
 * so the numbers of the two always line up and no metric name is ever cut or broken. One label is one
 * tile, which then has the whole width ([CompactLayout.aloneForm]).
 */
@Composable
fun MetricTilePair(
    labels: List<String>,
    modifier: Modifier = Modifier,
    content: @Composable TileRowScope.() -> Unit,
) {
    val width = windowWidthDp()
    val fontScale = currentFontScale()
    val density = LocalDensity.current.density
    val style = MaterialTheme.typography.titleSmall
    val measurer = rememberTextMeasurer()
    val scope = remember(labels, style, measurer, width, fontScale, density) {
        val form = if (labels.size == 1) {
            CompactLayout.aloneForm(width, fontScale)
        } else {
            val widest = labels.maxOf { measurer.measure(it, style, maxLines = 1).size.width }
            CompactLayout.pairForm(width, fontScale, widest / density)
        }
        TileRowScope(form, large = true)
    }
    TileLayout(scope, modifier, content)
}

@Composable
private fun TileLayout(
    scope: TileRowScope,
    modifier: Modifier,
    content: @Composable TileRowScope.() -> Unit,
) = Layout(
    content = { scope.content() },
    modifier = modifier.fillMaxWidth(),
    measurePolicy = TileRowPolicy(scope.form.ownRow),
)

/** Lays out one or more tiles by the rule of [MetricTileRow]; [ownRow] always stacks them. */
private data class TileRowPolicy(private val ownRow: Boolean) : MeasurePolicy {
    override fun MeasureScope.measure(
        measurables: List<Measurable>,
        constraints: Constraints,
    ): MeasureResult {
        val gap = SaltboardSpacing.xs.roundToPx()
        val gaps = gap * (measurables.size - 1)
        val share = (constraints.maxWidth - gaps) / measurables.size
        // The narrowest a text can get is its longest word; with spaced letters (the labels) the
        // line breaker needs a little more than that.
        val room = share - 1.dp.roundToPx()
        val stacked = ownRow ||
            measurables.any { it.minIntrinsicWidth(Constraints.Infinity) > room }
        val width = if (stacked) constraints.maxWidth else share
        val minHeight = if (stacked) 0 else measurables.maxOf { it.minIntrinsicHeight(width) }
        val tiles = measurables.map {
            it.measure(Constraints(minWidth = width, maxWidth = width, minHeight = minHeight))
        }
        val height = if (stacked) tiles.sumOf { it.height } + gaps else tiles.maxOf { it.height }
        return layout(constraints.maxWidth, height) {
            var x = 0
            var y = 0
            tiles.forEach {
                it.placeRelative(x, y)
                if (stacked) y += it.height + gap else x += width + gap
            }
        }
    }
}
