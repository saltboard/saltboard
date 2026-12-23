// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.SaltboardSizes
import io.github.saltboard.core.ui.theme.SaltboardTheme

/*
 * The pieces of a card skeleton (docs/ux-empty-states.md section 2): grey blocks in the final
 * layout of the card, so nothing shifts when its data arrives. Every screen builds its card
 * skeletons from these (one version of each piece).
 */

/** A grey pill [width] wide (null = the full width) and at least [height] tall. */
@Composable
fun SkeletonBlock(color: Color, width: Dp?, height: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier
            .then(if (width != null) Modifier.width(width) else Modifier.fillMaxWidth())
            .heightIn(min = height)
            .clip(SaltboardTheme.corners.capsule)
            .background(color),
    )
}

/**
 * A grey pill as tall as one line of [style] (measured with an invisible space, so it follows the
 * font scale): the skeleton's stand-in for a line of text, keeping the loaded layout's heights.
 * TalkBack never reads it.
 */
@Composable
fun SkeletonLine(color: Color, style: TextStyle, width: Dp, modifier: Modifier = Modifier) {
    Box(modifier.width(width).clearAndSetSemantics {}) {
        Text(" ", style = style, color = Color.Transparent, maxLines = 1)
        Box(
            Modifier
                .matchParentSize()
                .padding(vertical = SKELETON_LINE_INSET)
                .clip(SaltboardTheme.corners.capsule)
                .background(color),
        )
    }
}

/**
 * A chart while its data loads: a `surfaceContainerHighest` block of the chart's [height], no text
 * (docs/ux-empty-states.md section 2). Metric detail's History and Day cards, Activity detail's
 * chart placeholders and the Week/Month card skeletons use it, so a loading chart has the size of
 * the real one.
 */
@Composable
fun ChartSkeleton(modifier: Modifier = Modifier, height: Dp = SaltboardSizes.chartOnDetail) {
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(MaterialTheme.shapes.extraSmall)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    )
}

/**
 * The skeleton of a text not shown yet: [text] (the real words, or a stand-in of the same length)
 * laid out in [style] with a transparent colour over a `surfaceContainerHighest` block, so the
 * block has the real text's size, wrapping included, at any width, font scale and language.
 * Decorative: the loading card around it carries the TalkBack label.
 *
 * @param minLines lines the block takes at least.
 * @param onLines reports how many lines the text needs.
 */
@Composable
fun SkeletonText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    minLines: Int = 1,
    onLines: (Int) -> Unit = {},
) {
    Box(modifier.clearAndSetSemantics {}) {
        Box(
            Modifier
                .matchParentSize()
                .clip(MaterialTheme.shapes.extraSmall)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        )
        Text(
            text,
            style = style,
            color = Color.Transparent,
            minLines = minLines,
            onTextLayout = { onLines(it.lineCount) },
        )
    }
}

/**
 * One TalkBack node for a skeleton: "Loading sleep" for a card, "Loading today" for a page
 * (docs/ux-empty-states.md section 2). Its blocks are not read, and nothing is announced when
 * the card arrives.
 */
fun Modifier.loadingCard(label: String): Modifier =
    clearAndSetSemantics { contentDescription = label }

/** Space above and below a [SkeletonLine] pill inside its line, so it reads as text, not a bar. */
private val SKELETON_LINE_INSET = 3.dp
