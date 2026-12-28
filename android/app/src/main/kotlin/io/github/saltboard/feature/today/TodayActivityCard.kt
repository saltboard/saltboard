// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalUnitSystem
import io.github.saltboard.core.ui.activityTypeLabel
import io.github.saltboard.core.ui.art.SportMotif
import io.github.saltboard.core.ui.components.ActivityGlyph
import io.github.saltboard.core.ui.components.ActivityLine
import io.github.saltboard.core.ui.components.CardSkeleton
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.components.StatusLine
import io.github.saltboard.core.ui.components.TrendChevron
import io.github.saltboard.core.ui.components.activityContainerKey
import io.github.saltboard.core.ui.components.durationFact
import io.github.saltboard.core.ui.components.saltboardIconButtonShapes
import io.github.saltboard.core.ui.components.saltboardSharedContainer
import io.github.saltboard.core.ui.components.startFacts
import io.github.saltboard.core.ui.is24HourClock
import io.github.saltboard.core.ui.listText
import io.github.saltboard.core.ui.loadingText
import io.github.saltboard.core.ui.rowDistance
import io.github.saltboard.core.ui.rowMetric
import io.github.saltboard.core.ui.session.sessionTitle
import io.github.saltboard.core.ui.spokenActivityDuration
import io.github.saltboard.core.ui.spokenList
import io.github.saltboard.core.ui.spokenMeasure
import io.github.saltboard.core.ui.spokenNamed
import io.github.saltboard.core.ui.spokenRowMetric
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.activityTypeIcon
import io.github.saltboard.core.ui.unbroken
import java.time.LocalDateTime

/** What the activity card opens. */
internal data class ActivityActions(
    val open: (Long) -> Unit,
    val share: (Long) -> Unit,
    /** The list of the shown day. */
    val openDay: () -> Unit,
)

/**
 * The day's activity directly under the steps (docs/ux-home.md section 5.2): the newest one with its
 * sport's key value and a share button, then "+2 more" to the list of the day. TalkBack stops on the
 * activity, on Share and on "+2 more". Joined sessions are one row with their totals; it opens and
 * shares them together.
 *
 * @param rows newest first, at least one.
 * @param latest today without an activity: [rows] holds the newest one of an earlier day, which the
 *   card names and dates.
 * @param actions null = not tappable (the shape of the loading card).
 */
@Composable
internal fun ActivityCard(
    rows: List<ActivityRowModel>,
    actions: ActivityActions?,
    modifier: Modifier = Modifier,
    latest: Boolean = false,
    insight: Insight? = null,
) {
    val newest = rows.first()
    SaltboardCard(modifier.saltboardSharedContainer(activityContainerKey(newest.id))) {
        Row(
            Modifier.fillMaxWidth().padding(end = SaltboardSpacing.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NewestActivity(newest, latest, actions, Modifier.weight(1f))
            FilledIconButton(
                onClick = { actions?.share?.invoke(newest.id) },
                shapes = saltboardIconButtonShapes(),
                modifier = Modifier.size(48.dp),
                enabled = actions != null,
            ) {
                Icon(
                    Icons.Filled.Share,
                    contentDescription = stringResource(R.string.share_action),
                )
            }
        }
        if (insight != null) {
            StatusLine(
                insightText(insight),
                Modifier.padding(horizontal = SaltboardSpacing.m, vertical = SaltboardSpacing.xs),
            )
        }
        if (rows.size > 1) MoreOfTheDay(rows.size - 1, actions)
    }
}

/** The glyph, the name with time, duration and distance, and the key value of [activity]. */
@Composable
private fun NewestActivity(
    activity: ActivityRowModel,
    latest: Boolean,
    actions: ActivityActions?,
    modifier: Modifier,
) {
    val name = sessionTitle(activity.name ?: activityTypeLabel(activity.typeKey), activity.parts)
    val units = LocalUnitSystem.current
    val key = rowMetric(
        activity.typeKey,
        activity.averageSpeedMps,
        activity.maxSpeedMps,
        activity.averageHr?.toDouble(),
        units,
    )
    val is24Hour = is24HourClock()
    val start = activity.start?.let { startFacts(it, latest, is24Hour) }.orEmpty()
    val distance = rowDistance(activity.typeKey, activity.distanceMeters, units)
    val duration = activity.durationSeconds?.let { durationFact(it) }
    // "7:30 AM, 1h 11m" over "1.5 km"; an earlier day's date takes a line of its own.
    val far = distance?.let { unbroken(it.text) }
    val facts = if (latest) {
        listOf(start, listOfNotNull(duration, far))
    } else {
        listOf(start + listOfNotNull(duration), listOfNotNull(far))
    }
    val caption = stringResource(R.string.today_latest_activity).takeIf { latest }
    val named = spokenNamed(
        name,
        activity.start?.let { spokenList(startFacts(it, latest, is24Hour, spoken = true)) },
        // Read as shown: minutes, no seconds.
        activity.durationSeconds?.let { spokenActivityDuration(it) },
        distance?.let { spokenMeasure(it) },
        key?.let { stringResource(it.label) },
        key?.let { spokenRowMetric(it) },
    )
    val spoken = listText(listOfNotNull(caption, named))
    // The glyph morphs to a circle while the row is pressed; the card grows into the detail.
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val click = if (actions != null) {
        Modifier.clickable(interactions, ripple(), role = Role.Button) { actions.open(activity.id) }
    } else {
        Modifier
    }
    ActivityLine(
        title = name,
        facts = facts.filter { it.isNotEmpty() }.map { listText(it) },
        key = key,
        quiet = SaltboardTheme.topics.neutral.secondaryContent,
        modifier = modifier
            .clip(MaterialTheme.shapes.large)
            .then(click)
            .padding(vertical = SaltboardSpacing.s)
            .padding(start = SaltboardSpacing.s, end = SaltboardSpacing.xs)
            // After the click, which it would clear: the activity is read once, in words.
            .clearAndSetSemantics { contentDescription = spoken },
        caption = caption,
    ) {
        ActivityGlyph(
            activity.group,
            pressed = pressed,
            motif = SportMotif.fromTypeKey(activity.typeKey),
            icon = activityTypeIcon(activity.typeKey),
        )
    }
}

/** "+2 more" across the card's bottom edge, opening the list of the day. */
@Composable
private fun MoreOfTheDay(count: Int, actions: ActivityActions?) {
    val label = stringResource(R.string.today_activities_show_day)
    val click = if (actions != null) {
        Modifier.clickable(onClickLabel = label, role = Role.Button, onClick = actions.openDay)
    } else {
        Modifier
    }
    Row(
        Modifier
            .fillMaxWidth()
            .then(click)
            .heightIn(min = 48.dp)
            .padding(horizontal = SaltboardSpacing.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            pluralStringResource(R.plurals.today_activities_more, count, Format.integer(count)),
            Modifier.weight(1f),
            style = MaterialTheme.typography.titleSmall,
        )
        TrendChevron(tint = SaltboardTheme.topics.neutral.secondaryContent)
    }
}

/** A new user's card in the activity's place (docs/ux-empty-states.md section 4). */
@Composable
internal fun NoActivitiesYetCard() {
    SaltboardCard {
        Text(
            stringResource(R.string.today_activities_none_yet),
            style = MaterialTheme.typography.bodyMedium,
            color = SaltboardTheme.topics.neutral.secondaryContent,
            modifier = Modifier.padding(SaltboardSpacing.cardPadding),
        )
    }
}

/** The activity card while the day's activities load, in the size of one activity. */
@Composable
internal fun ActivitySkeleton(modifier: Modifier = Modifier) {
    CardSkeleton(
        label = loadingText(stringResource(R.string.nav_activities)),
        tone = SaltboardTheme.topics.neutral,
        modifier = modifier,
        lines = 0,
    ) {
        ActivityCard(listOf(UsualActivity), actions = null)
    }
}

/** Usual values, for the size of the loading card. */
private val UsualActivity = ActivityRowModel(
    id = 0,
    name = null,
    typeKey = "running",
    group = ActivityGroup.Run,
    start = LocalDateTime.of(2026, 1, 1, 12, 0),
    durationSeconds = 3_600.0,
    distanceMeters = 10_000.0,
    averageHr = null,
    averageSpeedMps = 2.8,
)
