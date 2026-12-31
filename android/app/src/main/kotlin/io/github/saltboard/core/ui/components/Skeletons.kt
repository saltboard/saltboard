// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.CardTone
import io.github.saltboard.core.ui.theme.SaltboardCorners
import io.github.saltboard.core.ui.theme.SaltboardSizes
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.cardBorder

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
            .clip(SaltboardCorners.Full)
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
                .clip(SaltboardCorners.Full)
                .background(color),
        )
    }
}

/**
 * A chart while its data loads: a `surfaceContainerHighest` block of the chart's [height], no text
 * (docs/ux-empty-states.md section 2). Metric detail's History and Day cards, Activity detail's
 * chart placeholders and the Trends card skeletons use it, so a loading chart has the size of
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
 * laid out in [style] with a transparent colour over a `surfaceContainerHighest` pill, so it takes
 * the real text's place, wrapping included, at any width, font scale and language. The pill is a
 * little lower than the text, so pills under each other never touch.
 * Decorative: the loading card around it carries the TalkBack label.
 */
@Composable
fun SkeletonText(text: String, style: TextStyle, modifier: Modifier = Modifier) {
    Box(modifier.clearAndSetSemantics {}) {
        Box(
            Modifier
                .matchParentSize()
                .padding(vertical = SKELETON_LINE_INSET)
                .clip(SaltboardCorners.Full)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        )
        Text(text, style = style, color = Color.Transparent)
    }
}

/**
 * A card while its data loads, in the size it will have: [card] is the loaded card itself with
 * usual values, laid out but not drawn, so the size is right in every language, width and font
 * scale. On it, in the card's own [tone], stand a badge, a title and as many lines as [lines] says.
 * The [card] must not be tappable. TalkBack reads [label].
 */
@Composable
fun CardSkeleton(
    label: String,
    tone: CardTone,
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.large,
    lines: Int = 2,
    card: @Composable () -> Unit,
) {
    val block = tone.content.copy(alpha = SKELETON_ALPHA)
    Box(
        modifier.clip(shape)
            .background(tone.container)
            .cardBorder(SaltboardTheme.cardBorder, shape)
            .loadingCard(label),
        propagateMinConstraints = true,
    ) {
        Box(Modifier.drawWithContent {}, propagateMinConstraints = true) { card() }
        Column(
            Modifier.matchParentSize().padding(SaltboardSpacing.s),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
            ) {
                Box(
                    Modifier
                        .size(TopicBadgeLargeSize)
                        .clip(SaltboardCorners.Full)
                        .background(block),
                )
                SkeletonBlock(block, SKELETON_TITLE_WIDTH, SKELETON_TITLE_HEIGHT)
            }
            repeat(lines) { line ->
                // The number, then full-width lines.
                val width = SKELETON_NUMBER_WIDTH.takeIf { line == 0 }
                val height = if (line == 0) SKELETON_NUMBER_HEIGHT else SKELETON_TITLE_HEIGHT
                SkeletonBlock(block, width, height)
            }
        }
    }
}

/** Opacity of the pills of a [CardSkeleton]: the card's text colour, faint on any tone. */
private const val SKELETON_ALPHA = 0.12f

private val SKELETON_TITLE_WIDTH = 72.dp
private val SKELETON_TITLE_HEIGHT = 14.dp
private val SKELETON_NUMBER_WIDTH = 104.dp
private val SKELETON_NUMBER_HEIGHT = 28.dp

/**
 * One TalkBack node for a skeleton: "Loading sleep" for a card, "Loading today" for a page
 * (docs/ux-empty-states.md section 2). Its blocks are not read, and nothing is announced when
 * the card arrives.
 */
fun Modifier.loadingCard(label: String): Modifier =
    clearAndSetSemantics { contentDescription = label }

/** Space above and below a skeleton pill inside its line, so it reads as text, not a bar. */
internal val SKELETON_LINE_INSET = 3.dp
