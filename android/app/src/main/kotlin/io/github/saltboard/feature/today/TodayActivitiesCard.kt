// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.metric.ActivityTotals
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalUnitSystem
import io.github.saltboard.core.ui.activityTypeLabel
import io.github.saltboard.core.ui.art.CardDecorationStrategy
import io.github.saltboard.core.ui.art.LocalSurfArt
import io.github.saltboard.core.ui.art.SportMotif
import io.github.saltboard.core.ui.art.cardDecoration
import io.github.saltboard.core.ui.components.ActivityGlyph
import io.github.saltboard.core.ui.components.ActivityTotalsLine
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.components.activityContainerKey
import io.github.saltboard.core.ui.components.numberWithUnit
import io.github.saltboard.core.ui.components.saltboardSharedContainer
import io.github.saltboard.core.ui.is24HourClock
import io.github.saltboard.core.ui.session.sessionTitle
import io.github.saltboard.core.ui.spokenBpm
import io.github.saltboard.core.ui.spokenDuration
import io.github.saltboard.core.ui.spokenMeasure
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.activityTypeIcon
import io.github.saltboard.core.ui.theme.metricNumber
import io.github.saltboard.core.ui.theme.tabularNumbers

/**
 * The day's activities (docs/ux-home.md section 5.5), newest first, as M3E segmented list items with the shared
 * [ActivityGlyph], joined sessions as one row; with [subtitle] "Latest activity · Sat, 29 Nov" on
 * today without activities.
 *
 * @param totals the day's totals, shown as one line under the title (ux-activity-summaries.md);
 *   null for none.
 */
@Composable
internal fun ActivitiesCard(
    activities: List<ActivityRowModel>,
    onOpenActivity: (Long) -> Unit,
    title: String = stringResource(R.string.today_activities_title),
    subtitle: String = stringResource(R.string.today_activities_newest_first),
    showDayInRow: Boolean = false,
    totals: ActivityTotals? = null,
) {
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
    ) {
        Row(
            Modifier
                .padding(
                    start = SaltboardSpacing.xxs,
                    top = SaltboardSpacing.xxs,
                    bottom = SaltboardSpacing.xs,
                )
                .semantics(mergeDescendants = true) { heading() },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        totals?.let {
            ActivityTotalsLine(
                it,
                withCount = false,
                modifier = Modifier.padding(
                    start = SaltboardSpacing.xxs,
                    bottom = SaltboardSpacing.xs,
                ),
            )
        }
        activities.forEachIndexed { i, activity ->
            ActivityRow(activity, index = i, count = activities.size, showDay = showDayInRow, onClick = {
                onOpenActivity(activity.id)
            })
        }
    }
}

/**
 * A new user's activities slot (docs/ux-empty-states.md section 4): "No activities yet. Time to
 * catch a wave?"
 */
@Composable
internal fun NoActivitiesYetCard() {
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
    ) {
        Text(
            stringResource(R.string.today_activities_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier
                .padding(start = SaltboardSpacing.xxs, top = SaltboardSpacing.xxs)
                .semantics { heading() },
        )
        SaltboardCard {
            Text(
                stringResource(R.string.today_activities_none_yet),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(SaltboardSpacing.cardPadding),
            )
        }
    }
}

@Composable
private fun ActivityRow(
    activity: ActivityRowModel,
    index: Int,
    count: Int,
    showDay: Boolean,
    onClick: () -> Unit,
) {
    val is24Hour = is24HourClock()
    val time = activity.start?.let { activityRowTime(it, showDay, is24Hour) }
    val distance =
        activity.distanceMeters?.let { Format.distanceMeasure(it, LocalUnitSystem.current) }
    val supporting = listOfNotNull(
        time,
        activity.durationSeconds?.let { Format.clock(it) },
        distance?.text,
    ).joinToString(" · ")
    // The same facts for TalkBack, with units in words.
    val spokenSupporting = listOfNotNull(
        time,
        activity.durationSeconds?.let { spokenDuration(it, withSeconds = true) },
        distance?.let { spokenMeasure(it) },
    ).joinToString(", ")
    // The glyph morphs to a circle while the row is pressed; the row grows into the detail.
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val motif = SportMotif.fromTypeKey(activity.typeKey)
    val shapes = ListItemDefaults.segmentedShapes(index, count)
    // A faint wave along the bottom of a water sport's row (design.md 10).
    val decoration = CardDecorationStrategy.forActivityRow(motif, LocalSurfArt.current)
    SegmentedListItem(
        onClick = onClick,
        shapes = shapes,
        modifier = Modifier
            .fillMaxWidth()
            .saltboardSharedContainer(activityContainerKey(activity.id))
            .cardDecoration(
                decoration,
                shapes.shape,
                MaterialTheme.colorScheme.surfaceContainer,
                contentBottomPadding = 0.dp,
            ),
        interactionSource = interactions,
        leadingContent = {
            ActivityGlyph(
                activity.group,
                size = 40.dp,
                pressed = pressed,
                motif = motif,
                icon = activityTypeIcon(activity.typeKey),
            )
        },
        supportingContent = {
            if (supporting.isNotEmpty()) {
                Text(
                    supporting,
                    modifier = Modifier.clearAndSetSemantics {
                        contentDescription = spokenSupporting
                    },
                    style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
                )
            }
        },
        trailingContent = activity.averageHr?.let { hr ->
            @Composable {
                val spoken = spokenBpm(hr)
                Text(
                    numberWithUnit(
                        Format.integer(hr),
                        stringResource(R.string.unit_bpm),
                        MaterialTheme.typography.titleMedium.metricNumber(),
                        unitStyle = MaterialTheme.typography.labelMedium,
                    ),
                    modifier = Modifier.clearAndSetSemantics { contentDescription = spoken },
                    style = MaterialTheme.typography.titleMedium.metricNumber(),
                    maxLines = 1,
                )
            }
        },
    ) {
        Text(
            sessionTitle(activity.name ?: activityTypeLabel(activity.typeKey), activity.parts),
            // "2 parts" stands last and must not be cut off by a long name.
            maxLines = if (activity.parts > 1) 2 else 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
