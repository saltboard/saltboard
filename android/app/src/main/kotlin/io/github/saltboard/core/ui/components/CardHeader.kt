// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import io.github.saltboard.core.ui.CompactLayout
import io.github.saltboard.core.ui.art.MetricGlyph
import io.github.saltboard.core.ui.currentFontScale
import io.github.saltboard.core.ui.theme.CardTone
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.Topic
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.core.ui.windowWidthDp

/**
 * The first line of a card: the topic badge, the [title] and, on a card that opens something and
 * has the room, a chevron at the end.
 *
 * @param titleBelow the title takes its own line under the badge: in a narrow tile, and where the
 *   text is so large that a card holds one item per line.
 * @param chevronTint the card's quieter text colour.
 * @param titleModifier for the title alone, not the badge or the [detail].
 * @param detail a line under the title: what the card's value belongs to ([HeaderDetail]).
 * @param hero the hero card's tone when the header stands on it ([TopicBadge]).
 */
@Composable
fun CardHeader(
    topic: Topic,
    glyph: MetricGlyph,
    title: String,
    titleBelow: Boolean,
    chevron: Boolean,
    chevronTint: Color,
    modifier: Modifier = Modifier,
    titleModifier: Modifier = Modifier,
    badgeSize: Dp = TopicBadgeSize,
    titleStyle: TextStyle = MaterialTheme.typography.titleSmall,
    detail: (@Composable () -> Unit)? = null,
    hero: CardTone? = null,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
        ) {
            TopicBadge(topic, glyph, size = badgeSize, hero = hero)
            if (titleBelow) {
                Spacer(Modifier.weight(1f))
            } else {
                Column(Modifier.weight(1f)) {
                    Box(titleModifier) { WholeWordsText(title, titleStyle) }
                    detail?.invoke()
                }
            }
            if (chevron) TrendChevron(tint = chevronTint)
        }
        if (titleBelow) {
            Box(titleModifier) { WholeWordsText(title, titleStyle) }
            detail?.invoke()
        }
    }
}

/** The line under the title of a [CardHeader]: "10:57 PM – 6:04 AM". */
@Composable
fun HeaderDetail(text: String, modifier: Modifier = Modifier) =
    WholeWordsText(text, MaterialTheme.typography.bodyMedium.tabularNumbers(), modifier)

/**
 * [CardHeader] of a card as wide as the screen: a large badge, a larger title, and always a chevron,
 * as such a card opens its metric. With very large text the title stands under the badge.
 */
@Composable
fun WideCardHeader(
    topic: Topic,
    glyph: MetricGlyph,
    title: String,
    tone: CardTone,
    modifier: Modifier = Modifier,
    titleModifier: Modifier = Modifier,
    detail: (@Composable () -> Unit)? = null,
    hero: Boolean = false,
) = CardHeader(
    topic = topic,
    glyph = glyph,
    title = title,
    titleBelow = CompactLayout.oneItemPerLine(windowWidthDp(), currentFontScale()),
    chevron = true,
    chevronTint = tone.secondaryContent,
    modifier = modifier,
    titleModifier = titleModifier,
    badgeSize = TopicBadgeLargeSize,
    titleStyle = MaterialTheme.typography.titleMedium,
    detail = detail,
    hero = tone.takeIf { hero },
)
