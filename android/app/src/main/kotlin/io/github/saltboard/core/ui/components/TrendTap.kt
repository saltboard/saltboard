// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.saltboard.R

/*
 * Tappable affordance of cards, tiles and rows that open a metric's trend (docs/ux-metric-detail.md):
 * ripple clipped to the element's shape, one merged TalkBack node with the click label "View trend",
 * and a chevron after the title or label.
 */

/**
 * Makes the element open its trend, or what [clickLabel] says; a no-op when [onClick] is null. Apply
 * before padding.
 */
@Composable
fun Modifier.viewTrendClickable(
    shape: Shape,
    onClick: (() -> Unit)?,
    @StringRes clickLabel: Int = R.string.metric_view_trend,
): Modifier {
    if (onClick == null) return this
    val label = stringResource(clickLabel)
    return this.clip(shape).clickable(onClickLabel = label, role = Role.Button, onClick = onClick)
}

/**
 * Chevron after a card title (20 dp) or a line of text (16 dp), in the card's quieter text colour
 * [tint].
 */
@Composable
fun TrendChevron(
    size: Dp = 20.dp,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Icon(
        Icons.AutoMirrored.Filled.KeyboardArrowRight,
        contentDescription = null,
        tint = tint,
        modifier = modifier.size(size),
    )
}
