// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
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
import io.github.saltboard.core.ui.CompactLayout
import io.github.saltboard.core.ui.DateSkeleton
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalUnitSystem
import io.github.saltboard.core.ui.RowMetric
import io.github.saltboard.core.ui.activityTypeLabel
import io.github.saltboard.core.ui.art.SportMotif
import io.github.saltboard.core.ui.components.ActivityGlyph
import io.github.saltboard.core.ui.components.AutoSizeNumber
import io.github.saltboard.core.ui.components.BesideOrBelow
import io.github.saltboard.core.ui.components.CardSkeleton
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.components.StatusLine
import io.github.saltboard.core.ui.components.TrendChevron
import io.github.saltboard.core.ui.components.WholeWordsText
import io.github.saltboard.core.ui.components.WidePart
import io.github.saltboard.core.ui.components.activityContainerKey
import io.github.saltboard.core.ui.components.saltboardIconButtonShapes
import io.github.saltboard.core.ui.components.saltboardSharedContainer
import io.github.saltboard.core.ui.currentFontScale
import io.github.saltboard.core.ui.is24HourClock
import io.github.saltboard.core.ui.rowMetric
import io.github.saltboard.core.ui.session.sessionTitle
import io.github.saltboard.core.ui.spokenDuration
import io.github.saltboard.core.ui.spokenMeasure
import io.github.saltboard.core.ui.spokenRowMetric
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.activityTypeIcon
import io.github.saltboard.core.ui.theme.metricNumber
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.core.ui.windowWidthDp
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
    val start = activity.start?.let { startText(it, latest) }
    val distance = activity.distanceMeters?.let { Format.distanceMeasure(it, units) }
    val facts = listOfNotNull(activity.durationSeconds?.let { Format.clock(it) }, distance?.text)
    val caption = stringResource(R.string.today_latest_activity).takeIf { latest }
    val spoken = spokenParts(
        caption,
        name,
        start,
        activity.durationSeconds?.let { spokenDuration(it, withSeconds = true) },
        distance?.let { spokenMeasure(it) },
        key?.let { "${stringResource(it.label)} ${spokenRowMetric(it)}" },
    )
    // The glyph morphs to a circle while the row is pressed; the card grows into the detail.
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val click = if (actions != null) {
        Modifier.clickable(interactions, ripple(), role = Role.Button) { actions.open(activity.id) }
    } else {
        Modifier
    }
    GlyphAndText(
        modifier
            .clip(MaterialTheme.shapes.large)
            .then(click)
            .padding(SaltboardSpacing.s)
            // After the click, which it would clear: the activity is read once, in words.
            .clearAndSetSemantics { contentDescription = spoken },
        glyph = {
            ActivityGlyph(
                activity.group,
                pressed = pressed,
                motif = SportMotif.fromTypeKey(activity.typeKey),
                icon = activityTypeIcon(activity.typeKey),
            )
        },
    ) {
        val text = @Composable { ActivityText(caption, name, listOfNotNull(start) + facts) }
        if (key == null) {
            text()
        } else {
            BesideOrBelow(
                wide = WidePart.Main,
                gap = SaltboardSpacing.xs,
                main = text,
                aside = { KeyValue(key) },
            )
        }
    }
}

/** The glyph beside the text; above it with very large text, which then has the whole width. */
@Composable
private fun GlyphAndText(
    modifier: Modifier,
    glyph: @Composable () -> Unit,
    text: @Composable () -> Unit,
) {
    if (CompactLayout.oneItemPerLine(windowWidthDp(), currentFontScale())) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs)) {
            glyph()
            text()
        }
    } else {
        Row(
            modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
        ) {
            glyph()
            text()
        }
    }
}

/** `12:41 PM`; for an activity of an earlier day its date and time. */
@Composable
private fun startText(start: LocalDateTime, latest: Boolean): String {
    val is24Hour = is24HourClock()
    if (!latest) return Format.timeOfDay(start.toLocalTime(), is24Hour)
    return listOf(
        Format.date(start, DateSkeleton.DAY_TITLE),
        Format.timeOfDay(start.toLocalTime(), is24Hour),
    ).joinToString(" · ")
}

@Composable
private fun ActivityText(caption: String?, name: String, facts: List<String>) {
    val quiet = SaltboardTheme.topics.neutral.secondaryContent
    val style = MaterialTheme.typography.bodyMedium.tabularNumbers()
    Column {
        if (caption != null) WholeWordsText(caption, style, color = quiet)
        WholeWordsText(name, MaterialTheme.typography.titleMedium)
        // The time on its own line, then duration and distance.
        facts.take(1).forEach { WholeWordsText(it, style, color = quiet) }
        val rest = facts.drop(1).joinToString(" · ")
        if (rest.isNotEmpty()) WholeWordsText(rest, style, color = quiet)
    }
}

/** `22.4 km/h` over "Max speed". */
@Composable
private fun KeyValue(key: RowMetric) {
    Column {
        AutoSizeNumber(
            key.text,
            style = MaterialTheme.typography.titleLarge.metricNumber()
                .copy(color = LocalContentColor.current),
        )
        Text(
            stringResource(key.label),
            style = MaterialTheme.typography.bodyMedium,
            color = SaltboardTheme.topics.neutral.secondaryContent,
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
        label = loadingText(stringResource(R.string.today_activities_title)),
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
