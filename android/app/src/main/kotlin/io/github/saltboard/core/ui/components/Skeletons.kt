// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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

/*
 * The pieces of a card skeleton (docs/ux-empty-states.md section 2): grey blocks in the final
 * layout of the card, so nothing shifts when its data arrives. Today and Week/Month build their
 * card skeletons from these.
 */

/** A grey pill [width] wide (null = the full width) and at least [height] tall. */
@Composable
fun SkeletonBlock(color: Color, width: Dp?, height: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier
            .then(if (width != null) Modifier.width(width) else Modifier.fillMaxWidth())
            .heightIn(min = height)
            .clip(CircleShape)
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
                .clip(CircleShape)
                .background(color),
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
