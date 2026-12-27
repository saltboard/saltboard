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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.ui.art.SportMotif
import io.github.saltboard.core.ui.theme.CardTone
import io.github.saltboard.core.ui.theme.SaltboardShape
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.activityTypeIcon

/** The size of a [SportBadge]. */
val SportBadgeSize = 48.dp

/** Each of the two badges of joined sessions: together they take the place of one. */
private val JoinedBadgeSize = 40.dp
private const val BEHIND_ALPHA = 0.45f

/**
 * The badge of the sport of [typeKey] on its own card: in a list on the sport's pale card, on the
 * activity's own screen on the strong one ([hero]). For [joined] sessions a second one shows behind
 * it. Decorative, as the sport or the activity's name stands beside it.
 *
 * @param pressed the badge morphs to a circle while its row is pressed.
 */
@Composable
fun SportBadge(
    typeKey: String,
    joined: Boolean,
    modifier: Modifier = Modifier,
    pressed: Boolean = false,
    hero: Boolean = false,
) {
    val group = ActivityGroup.fromTypeKey(typeKey)
    val topics = SaltboardTheme.topics
    val tone = if (hero) topics.heroOf(group) else topics.of(group)
    val fill = if (hero) tone.content else SaltboardTheme.colors.forActivity(group)
    if (!joined) {
        BadgeGlyph(typeKey, tone, fill, pressed, SportBadgeSize, modifier)
        return
    }
    Box(modifier.size(SportBadgeSize)) {
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .size(JoinedBadgeSize)
                .clip(saltboardShape(SaltboardShape.Cookie9))
                .background(fill.copy(alpha = BEHIND_ALPHA)),
        )
        val front = Modifier.align(Alignment.BottomStart)
        BadgeGlyph(typeKey, tone, fill, pressed, JoinedBadgeSize, front)
    }
}

@Composable
private fun BadgeGlyph(
    typeKey: String,
    tone: CardTone,
    fill: Color,
    pressed: Boolean,
    size: Dp,
    modifier: Modifier,
) = ActivityGlyph(
    ActivityGroup.fromTypeKey(typeKey),
    modifier,
    size = size,
    pressed = pressed,
    motif = SportMotif.fromTypeKey(typeKey),
    icon = activityTypeIcon(typeKey),
    card = tone,
    fill = fill,
)
