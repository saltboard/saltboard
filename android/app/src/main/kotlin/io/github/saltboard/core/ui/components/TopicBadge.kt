// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.art.MetricGlyph
import io.github.saltboard.core.ui.art.MetricIcon
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.Topic

/** Side of a [TopicBadge]. */
val TopicBadgeSize = 28.dp

/** The glyph in the badge: the smallest size the metric icons are drawn for. */
private val BadgeGlyphSize = 18.dp

/**
 * The [topic]'s sign on a card: the metric's [glyph] in the topic's accent colour and shape.
 * Decorative, as the card's title stands next to it.
 */
@Composable
fun TopicBadge(topic: Topic, glyph: MetricGlyph, modifier: Modifier = Modifier) {
    val colors = SaltboardTheme.topics.of(topic)
    Box(
        modifier
            .size(TopicBadgeSize)
            .clip(saltboardShape(colors.badgeShape))
            .background(colors.accent),
        contentAlignment = Alignment.Center,
    ) {
        MetricIcon(glyph, size = BadgeGlyphSize, tint = colors.onAccent)
    }
}
