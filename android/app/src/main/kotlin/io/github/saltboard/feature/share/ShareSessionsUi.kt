// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import io.github.saltboard.R
import io.github.saltboard.core.ui.CompactLayout
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.components.saltboardButtonShapes
import io.github.saltboard.core.ui.currentFontScale
import io.github.saltboard.core.ui.is24HourClock
import io.github.saltboard.core.ui.spokenDuration
import io.github.saltboard.core.ui.spokenMeasure
import io.github.saltboard.core.ui.theme.SaltboardSizes
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.windowWidthDp
import io.github.saltboard.data.model.ActivityListItem

/** What the user can do with the sessions of the image (3.5). */
class ShareSessionActions(
    val onJoin: () -> Unit = {},
    val onUndo: () -> Unit = {},
    val onAdd: (Long) -> Unit = {},
    val onSeparate: () -> Unit = {},
    val onRetry: () -> Unit = {},
)

/**
 * The lines about the sessions: a part that could not be loaded, with Retry; the last change, with
 * Undo; and the offer to join the sessions of one outing. They stand above the preview, so none of
 * their buttons is near "Share…" at the bottom, or first in the options where the screen is too low
 * ([shareSessionsAbovePreview]). [parts] is how many sessions the image has.
 */
@Composable
internal fun SessionsBand(
    sessions: ShareSessions,
    parts: Int,
    actions: ShareSessionActions,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxWidth()
            .animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()),
    ) {
        sessions.missingPart?.let { number ->
            val text = stringResource(R.string.share_part_missing, Format.integer(number))
            BandRow(text) { modifier ->
                TextButton(
                    onClick = actions.onRetry,
                    shapes = saltboardButtonShapes(),
                    modifier = modifier,
                ) {
                    Text(stringResource(R.string.action_retry))
                }
            }
        }
        sessions.changed?.let { change ->
            val text = when (change) {
                SessionsChange.Joined -> pluralStringResource(
                    R.plurals.share_sessions_joined,
                    parts,
                    Format.integer(parts),
                )

                SessionsChange.Separated -> stringResource(R.string.share_sessions_separated)
            }
            BandRow(text) { modifier ->
                TextButton(
                    onClick = actions.onUndo,
                    shapes = saltboardButtonShapes(),
                    modifier = modifier,
                ) {
                    Text(stringResource(R.string.share_sessions_undo))
                }
            }
        }
        // Right after "Separate" the same offer would only ask to take that back.
        if (sessions.offer > 0 && sessions.changed != SessionsChange.Separated) {
            BandRow(stringResource(R.string.share_sessions_offer)) { modifier ->
                FilledTonalButton(
                    onClick = actions.onJoin,
                    shapes = saltboardButtonShapes(),
                    modifier = modifier,
                ) {
                    Text(
                        pluralStringResource(
                            R.plurals.share_sessions_join,
                            sessions.offer,
                            Format.integer(sessions.offer),
                        ),
                    )
                }
            }
        }
    }
}

/**
 * A sentence with its [button]: side by side, or the sentence above a full-width button where the
 * effective width gives tiles a row of their own too ([CompactLayout.tileForm]).
 */
@Composable
private fun BandRow(text: String, button: @Composable (Modifier) -> Unit) {
    val stacked = CompactLayout.tileForm(windowWidthDp(), currentFontScale()).ownRow
    val sentence = @Composable { modifier: Modifier ->
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
    val line = Modifier.fillMaxWidth().padding(bottom = SaltboardSpacing.xs)
    if (stacked) {
        Column(line) {
            sentence(Modifier.fillMaxWidth())
            button(Modifier.fillMaxWidth())
        }
    } else {
        Row(
            line,
            horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            sentence(Modifier.weight(1f))
            button(Modifier)
        }
    }
}

/** "Add session" and "Separate sessions" at the top of the options; nothing without either. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SessionsSection(
    sessions: ShareSessions,
    content: ShareContent,
    actions: ShareSessionActions,
) {
    if (sessions.addable.isEmpty() && !sessions.joined) return
    var choosing by rememberSaveable { mutableStateOf(false) }
    SectionLabel(stringResource(R.string.share_sessions))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs)) {
        if (sessions.addable.isNotEmpty()) {
            OutlinedButton(onClick = { choosing = true }, shapes = saltboardButtonShapes()) {
                Icon(
                    Icons.Filled.Add,
                    contentDescription = null,
                    modifier = Modifier.size(ButtonDefaults.IconSize),
                )
                Text(
                    stringResource(R.string.share_sessions_add),
                    modifier = Modifier.padding(start = ButtonDefaults.IconSpacing),
                )
            }
        }
        if (sessions.joined) {
            TextButton(onClick = actions.onSeparate, shapes = saltboardButtonShapes()) {
                Text(stringResource(R.string.share_sessions_separate))
            }
        }
    }
    if (choosing) {
        AddSessionDialog(
            sessions.addable,
            content,
            onAdd = {
                choosing = false
                actions.onAdd(it)
            },
            onDismiss = { choosing = false },
        )
    }
}

/** The other sessions of the sport that day, told apart by their time; a tap adds one. */
@Composable
private fun AddSessionDialog(
    addable: List<ActivityListItem>,
    content: ShareContent,
    onAdd: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.share_sessions_add)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                addable.forEach { item ->
                    AddableRow(item, content) { onAdd(item.activityId) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, shapes = saltboardButtonShapes()) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
private fun AddableRow(item: ActivityListItem, content: ShareContent, onClick: () -> Unit) {
    val time = item.startLocalDateTime?.toLocalTime()
        ?.let { Format.timeOfDay(it, is24HourClock()) }
    val duration = item.duration?.takeIf { it > 0.0 }
    val distance = item.distance?.takeIf { it > 0.0 }
        ?.let { Format.distanceMeasure(it, content.units) }
    val shown = listOfNotNull(time, duration?.let(Format::clock), distance?.text)
    val spoken = listOfNotNull(
        time,
        duration?.let { spokenDuration(it) },
        distance?.let { spokenMeasure(it) },
    )
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = SaltboardSizes.minTouchTarget)
            .padding(horizontal = SaltboardSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            shown.joinToString(" · "),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.clearAndSetSemantics {
                contentDescription = spoken.joinToString(", ")
            },
        )
    }
}
