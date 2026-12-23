// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.foundation.layout.Arrangement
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
import io.github.saltboard.core.ui.art.MetricGlyph
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.Topic

/**
 * The first line of a card: the topic badge, the [title] and, on a card that opens something and
 * has the room, a chevron at the end.
 *
 * @param titleBelow the title takes its own line under the badge: in a narrow tile, and where the
 *   text is so large that a card holds one item per line.
 * @param chevronTint the card's quieter text colour.
 * @param titleLines lines the title takes at least, so the tiles of a row can line up.
 * @param onTitleLines reports how many lines the title needs.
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
    titleLines: Int = 1,
    onTitleLines: (Int) -> Unit = {},
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
        ) {
            TopicBadge(topic, glyph)
            if (titleBelow) {
                Spacer(Modifier.weight(1f))
            } else {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            }
            if (chevron) TrendChevron(tint = chevronTint)
        }
        if (titleBelow) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                minLines = titleLines,
                onTextLayout = { onTitleLines(it.lineCount) },
            )
        }
    }
}
