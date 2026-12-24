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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.art.MetricGlyph
import io.github.saltboard.core.ui.art.MetricIcon
import io.github.saltboard.core.ui.theme.CardTone
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.Topic

/** Side of a [TopicBadge] in a tile of a row of three. */
val TopicBadgeSize = 28.dp

/** Side of a [TopicBadge] on a card that has the whole width or half of it. */
val TopicBadgeLargeSize = 40.dp

/**
 * The [topic]'s sign on a card: the metric's [glyph] in the topic's accent colour and shape.
 * Decorative, as the card's title stands next to it.
 *
 * @param hero the tone of the hero card under the badge, which has no accent: the badge then takes
 *   its text colour, the glyph its container.
 */
@Composable
fun TopicBadge(
    topic: Topic,
    glyph: MetricGlyph,
    modifier: Modifier = Modifier,
    size: Dp = TopicBadgeSize,
    hero: CardTone? = null,
) {
    val colors = SaltboardTheme.topics.of(topic)
    Box(
        modifier
            .size(size)
            .clip(saltboardShape(colors.badgeShape))
            .background(hero?.content ?: colors.accent),
        contentAlignment = Alignment.Center,
    ) {
        // 18 dp is the smallest size the metric icons are drawn for.
        MetricIcon(
            glyph,
            size = if (size < TopicBadgeLargeSize) 18.dp else 24.dp,
            tint = hero?.container ?: colors.onAccent,
        )
    }
}
