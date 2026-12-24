// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activities

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.metric.SessionRow
import io.github.saltboard.core.ui.CompactLayout
import io.github.saltboard.core.ui.LocalUnitSystem
import io.github.saltboard.core.ui.activityTypeLabel
import io.github.saltboard.core.ui.art.SportMotif
import io.github.saltboard.core.ui.components.ActivityGlyph
import io.github.saltboard.core.ui.components.ActivityLine
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.components.SaltboardShape
import io.github.saltboard.core.ui.components.TrendChevron
import io.github.saltboard.core.ui.components.activityContainerKey
import io.github.saltboard.core.ui.components.durationFact
import io.github.saltboard.core.ui.components.saltboardShape
import io.github.saltboard.core.ui.components.saltboardSharedContainer
import io.github.saltboard.core.ui.components.startFacts
import io.github.saltboard.core.ui.currentFontScale
import io.github.saltboard.core.ui.is24HourClock
import io.github.saltboard.core.ui.rowDistance
import io.github.saltboard.core.ui.rowMetric
import io.github.saltboard.core.ui.session.sessionTitle
import io.github.saltboard.core.ui.spokenDuration
import io.github.saltboard.core.ui.spokenList
import io.github.saltboard.core.ui.spokenMeasure
import io.github.saltboard.core.ui.spokenParts
import io.github.saltboard.core.ui.spokenRowMetric
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.activityTypeIcon
import io.github.saltboard.core.ui.unbroken
import io.github.saltboard.core.ui.windowWidthDp
import io.github.saltboard.data.model.ActivityListItem

/**
 * One row of the list, on the card of its sport's colour: [item]'s badge, name, start, duration,
 * distance ([rowDistance]) and the key value of its sport ([rowMetric]) with the value's name. A
 * chevron stands at the end where the window is not narrow for its text size. TalkBack stops on the
 * row once.
 *
 * @param onClick null = not tappable (the shape of a loading row).
 * @param parts how many joined sessions the row stands for ([SessionRow.Joined.total] is then the
 *   [item]); it says so after the name and has a double badge.
 * @param containerId the activity whose detail, or joined view, the row grows into.
 */
@Composable
internal fun ActivityRow(
    item: ActivityListItem,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    parts: Int = 1,
    containerId: Long = item.activityId,
) {
    val group = ActivityGroup.fromTypeKey(item.typeKey)
    val tone = SaltboardTheme.topics.of(group)
    val units = LocalUnitSystem.current
    val type = activityTypeLabel(item.typeKey)
    val name = item.activityName?.takeIf { it.isNotBlank() } ?: type
    val title = sessionTitle(name, parts)
    val is24Hour = is24HourClock()
    val start = item.startLocalDateTime
    val duration = item.duration?.takeIf { it > 0 }
    val distance = rowDistance(item, units)
    val far = distance?.let { unbroken(it.text) }
    val key = rowMetric(item, units)
    val spoken = spokenParts(
        title,
        // The sport is seen in the badge; many names hold it already.
        type.takeUnless { name.contains(it, ignoreCase = true) },
        start?.let { spokenList(startFacts(it, dated = true, is24Hour, spoken = true)) },
        // Read as shown: minutes, no seconds.
        duration?.let { spokenDuration(it) },
        distance?.let { spokenMeasure(it) },
        key?.let { "${stringResource(it.label)} ${spokenRowMetric(it)}" },
    )
    // The badge morphs to a circle while the row is pressed; the row grows into the detail.
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val click = onClick?.let {
        Modifier.clickable(interactions, ripple(), role = Role.Button, onClick = it)
    }
    // Loading rows have no activity: with one key for all of them they would fight for its bounds.
    val container = onClick?.let {
        Modifier.saltboardSharedContainer(activityContainerKey(containerId))
    }
    SaltboardCard(modifier.then(container ?: Modifier), tone = tone) {
        Row(
            Modifier
                .fillMaxWidth()
                .then(click ?: Modifier)
                .padding(vertical = SaltboardSpacing.s)
                .padding(start = ROW_START_PADDING, end = SaltboardSpacing.xs)
                // After the click, which it would clear: the row is read once, in words.
                .clearAndSetSemantics { contentDescription = spoken },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
        ) {
            ActivityLine(
                title = title,
                facts = listOf(
                    start?.let { startFacts(it, dated = true, is24Hour) }.orEmpty(),
                    listOfNotNull(duration?.let(::durationFact), far),
                ).filter { it.isNotEmpty() }.map { spokenList(it) },
                key = key,
                quiet = tone.secondaryContent,
                modifier = Modifier.weight(1f),
            ) {
                SportBadge(item.typeKey, pressed, joined = parts > 1)
            }
            if (!CompactLayout.tileForm(windowWidthDp(), currentFontScale()).ownRow) {
                TrendChevron(tint = tone.secondaryContent)
            }
        }
    }
}

/** The sport's badge on its card; for [joined] sessions a second one shows behind it. */
@Composable
private fun SportBadge(typeKey: String, pressed: Boolean, joined: Boolean) {
    val group = ActivityGroup.fromTypeKey(typeKey)
    val tone = SaltboardTheme.topics.of(group)
    val glyph = @Composable { size: Dp, modifier: Modifier ->
        ActivityGlyph(
            group,
            modifier,
            size = size,
            pressed = pressed,
            motif = SportMotif.fromTypeKey(typeKey),
            icon = activityTypeIcon(typeKey),
            card = tone,
        )
    }
    if (!joined) {
        glyph(BADGE_SIZE, Modifier)
        return
    }
    Box(Modifier.size(BADGE_SIZE)) {
        val behind = SaltboardTheme.colors.forActivity(group).copy(alpha = BEHIND_ALPHA)
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .size(JOINED_BADGE_SIZE)
                .clip(saltboardShape(SaltboardShape.Cookie9))
                .background(behind),
        )
        glyph(JOINED_BADGE_SIZE, Modifier.align(Alignment.BottomStart))
    }
}

/** The start padding of a row and the size of its badge. */
private val ROW_START_PADDING = SaltboardSpacing.s
private val BADGE_SIZE = 48.dp

/** From the start of a row to the middle of its badge, where the line of an offer meets it. */
internal val BADGE_MIDDLE = ROW_START_PADDING + BADGE_SIZE / 2

/** Each of the two badges of joined sessions: together they take the place of one. */
private val JOINED_BADGE_SIZE = 40.dp
private const val BEHIND_ALPHA = 0.45f
