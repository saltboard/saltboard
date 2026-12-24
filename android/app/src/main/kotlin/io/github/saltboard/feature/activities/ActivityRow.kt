// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activities

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.metric.SessionRow
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalUnitSystem
import io.github.saltboard.core.ui.activityTypeLabel
import io.github.saltboard.core.ui.art.CardDecorationStrategy
import io.github.saltboard.core.ui.art.LocalSurfArt
import io.github.saltboard.core.ui.art.SportMotif
import io.github.saltboard.core.ui.art.cardDecoration
import io.github.saltboard.core.ui.components.ActivityGlyph
import io.github.saltboard.core.ui.components.activityContainerKey
import io.github.saltboard.core.ui.components.saltboardSharedContainer
import io.github.saltboard.core.ui.is24HourClock
import io.github.saltboard.core.ui.rowDistance
import io.github.saltboard.core.ui.session.sessionTitle
import io.github.saltboard.core.ui.spokenBpm
import io.github.saltboard.core.ui.spokenDuration
import io.github.saltboard.core.ui.spokenMeasure
import io.github.saltboard.core.ui.spokenPacePerLength
import io.github.saltboard.core.ui.theme.activityTypeIcon
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.data.model.ActivityListItem

/**
 * One row of the list: [item]'s glyph, name, start, duration, distance ([rowDistance]) and key
 * metric ([rowMetric]), every number through [Format] in the app's locale. [index] and [count]
 * place the row in its month's segmented group.
 *
 * @param parts how many joined sessions the row stands for ([SessionRow.Joined.total] is then the
 *   [item]); it says so after the name.
 * @param containerId the activity whose detail, or joined view, the row grows into.
 */
@Composable
internal fun ActivityRow(
    item: ActivityListItem,
    index: Int,
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    parts: Int = 1,
    containerId: Long = item.activityId,
) {
    val group = ActivityGroup.fromTypeKey(item.typeKey)
    val units = LocalUnitSystem.current
    val is24Hour = is24HourClock()
    // The glyph morphs to a circle while the row is pressed; the row grows into the detail.
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val motif = SportMotif.fromTypeKey(item.typeKey)
    val shapes = ListItemDefaults.segmentedShapes(index, count)
    // A faint wave along the bottom of a water sport's row (design.md 10).
    val decoration = CardDecorationStrategy.forActivityRow(motif, LocalSurfArt.current)
    // The type is read once, by its name: by the glyph, or by the headline of an unnamed activity.
    val typeLabel = activityTypeLabel(item.typeKey)
    SegmentedListItem(
        onClick = onClick,
        shapes = shapes,
        modifier = modifier
            .fillMaxWidth()
            .saltboardSharedContainer(activityContainerKey(containerId))
            .cardDecoration(
                decoration,
                shapes.shape,
                MaterialTheme.colorScheme.surfaceContainer,
                contentBottomPadding = 0.dp,
            ),
        interactionSource = interactions,
        leadingContent = {
            ActivityGlyph(
                group,
                pressed = pressed,
                contentDescription = typeLabel.takeIf { item.activityName != null },
                motif = motif,
                icon = activityTypeIcon(item.typeKey),
            )
        },
        supportingContent = {
            val time = item.startLocalDateTime?.let { Format.dateTime(it, is24Hour) }
            val duration = item.duration?.takeIf { it > 0 }
            val distance = rowDistance(item, units)
            val facts = listOfNotNull(duration?.let(Format::clock), distance?.text)
            val spokenFacts = listOfNotNull(
                duration?.let { spokenDuration(it, withSeconds = true) },
                distance?.let { spokenMeasure(it) },
            ).joinToString(", ")
            if (time != null || facts.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    time?.let { Text(it) }
                    if (facts.isNotEmpty()) {
                        Text(
                            facts.joinToString(" · "),
                            modifier = Modifier.clearAndSetSemantics {
                                contentDescription = spokenFacts
                            },
                            style = LocalTextStyle.current.tabularNumbers(),
                        )
                    }
                }
            }
        },
        trailingContent = rowMetric(item, units)?.let { metric ->
            @Composable {
                // TalkBack reads "/500 m" or "km/h" as a slash and letters: the value is spoken in
                // words. The visible text is cleared from the semantics, so the row's merged node
                // holds only the spoken form, whichever of the two a screen reader picks (#268).
                val spoken = spokenKeyMetric(metric)
                Text(
                    metric.text,
                    modifier = Modifier.clearAndSetSemantics { contentDescription = spoken },
                    style = MaterialTheme.typography.labelLarge.tabularNumbers(),
                    maxLines = 1,
                )
            }
        },
    ) {
        Text(
            sessionTitle(item.activityName ?: typeLabel, parts),
            // "2 parts" stands last and must not be cut off by a long name.
            maxLines = if (parts > 1) 2 else 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** [metric] in words: "3:31 per 100 meters", "21.4 kilometers per hour", "154 beats per minute". */
@Composable
private fun spokenKeyMetric(metric: RowMetric): String = when (metric) {
    is RowMetric.PerLength ->
        spokenPacePerLength(paceClock(metric.pace.seconds), metric.pace.length)

    is RowMetric.Value -> spokenMeasure(metric.measure)

    is RowMetric.HeartRate -> spokenBpm(metric.bpm)
}
