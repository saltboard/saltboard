// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import io.github.saltboard.R
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.art.SportMotif
import io.github.saltboard.core.ui.components.ActivityGlyph
import io.github.saltboard.core.ui.components.ChannelBadge
import io.github.saltboard.core.ui.components.GarminSourceLabel
import io.github.saltboard.core.ui.components.SaltboardMenuItem
import io.github.saltboard.core.ui.components.SaltboardOverflowMenu
import io.github.saltboard.core.ui.components.saltboardIconButtonShapes
import io.github.saltboard.core.ui.is24HourClock
import io.github.saltboard.core.ui.session.SessionPickerDialog
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.activityTypeIcon

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DetailTopBar(
    title: String,
    solidness: Float,
    onBack: () -> Unit,
    onOpenMap: (() -> Unit)?,
    onOpenInConnect: () -> Unit,
    onShare: (() -> Unit)?,
    joining: DetailJoining = DetailJoining(),
) {
    val container = MaterialTheme.colorScheme.surfaceContainer
    TopAppBar(
        title = {
            Text(
                title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.alpha(solidness),
            )
        },
        navigationIcon = {
            FilledTonalIconButton(
                onClick = onBack,
                shapes = saltboardIconButtonShapes(),
                modifier = Modifier.padding(start = SaltboardSpacing.xxs),
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.action_back),
                )
            }
        },
        actions = {
            ChannelBadge(Modifier.padding(end = SaltboardSpacing.xs))
            // Share image (docs/ux-activity-extras.md 3): visible over the map and in the solid bar.
            if (onShare != null) {
                FilledTonalIconButton(
                    onClick = onShare,
                    shapes = saltboardIconButtonShapes(),
                    modifier = Modifier.padding(end = SaltboardSpacing.xxs),
                ) {
                    Icon(
                        Icons.Filled.Share,
                        contentDescription = stringResource(R.string.share_action),
                    )
                }
            }
            // Companion role: the same activity in Garmin Connect (app if installed, else the website).
            if (joining.sessions.addable.isEmpty()) {
                FilledTonalIconButton(
                    onClick = onOpenInConnect,
                    shapes = saltboardIconButtonShapes(),
                    modifier = Modifier.padding(end = SaltboardSpacing.xxs),
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = stringResource(R.string.act_open_in_connect),
                    )
                }
            } else {
                DetailMenu(joining, onOpenInConnect)
            }
            if (onOpenMap != null) {
                FilledTonalIconButton(
                    onClick = onOpenMap,
                    shapes = saltboardIconButtonShapes(),
                    modifier = Modifier.padding(end = SaltboardSpacing.xxs),
                ) {
                    Icon(
                        Icons.Filled.Fullscreen,
                        contentDescription = stringResource(R.string.act_open_map),
                    )
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = container.copy(alpha = solidness),
            scrolledContainerColor = container.copy(alpha = solidness),
        ),
    )
}

/**
 * The menu of an activity that can be joined with others of its day: "Join with…", and Garmin
 * Connect, whose button gives its place to the menu, so a narrow bar keeps room for the title.
 */
@Composable
private fun DetailMenu(joining: DetailJoining, onOpenInConnect: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    Box(Modifier.padding(end = SaltboardSpacing.xxs)) {
        FilledTonalIconButton(onClick = { open = true }, shapes = saltboardIconButtonShapes()) {
            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.joined_more))
        }
        SaltboardOverflowMenu(
            expanded = open,
            onDismissRequest = { open = false },
            items = listOf(
                SaltboardMenuItem(
                    stringResource(R.string.sessions_join_with),
                    Icons.Filled.Link,
                ) { choosing = true },
                SaltboardMenuItem(
                    stringResource(R.string.act_open_in_connect),
                    Icons.AutoMirrored.Filled.OpenInNew,
                    onOpenInConnect,
                ),
            ),
        )
    }
    if (choosing) {
        SessionPickerDialog(
            title = stringResource(R.string.sessions_join_with),
            sessions = joining.sessions.addable,
            onPick = {
                choosing = false
                joining.onJoinWith(it)
            },
            onDismiss = { choosing = false },
        )
    }
}

@Composable
internal fun DetailHeader(ui: ActivityDetailUi, title: String, color: Color, motif: SportMotif?) {
    Row(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
    ) {
        ActivityGlyph(ui.group, motif = motif, icon = activityTypeIcon(ui.typeKey))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle = detailSubtitle(ui)
            if (subtitle.isNotEmpty()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // Data-source attribution right under the title (Garmin API Brand Guidelines).
            GarminSourceLabel(
                deviceModel = ui.deviceModel,
                viaConnectOnly = ui.notFromGarminDevice,
                modifier = Modifier.padding(top = SaltboardSpacing.xxs),
            )
            SessionsLine(ui, color)
        }
    }
}

/** "Date, time · place" under the activity title; empty when neither is known. */
@Composable
internal fun detailSubtitle(ui: ActivityDetailUi): String = listOfNotNull(
    ui.start?.let { Format.dateTime(it, is24HourClock()) },
    ui.location?.takeIf { it.isNotBlank() },
).joinToString(" · ")

/** "Session 2 of 3" for a multi-session activity, in the activity [color]; nothing otherwise. */
@Composable
internal fun SessionsLine(ui: ActivityDetailUi, color: Color) {
    ui.sessions?.takeIf { it.total > 1 }?.let { sessions ->
        Text(
            stringResource(R.string.act_session_of, sessions.index, sessions.total),
            style = MaterialTheme.typography.labelLarge,
            color = color,
        )
    }
}

@Composable
internal fun Notes(ui: ActivityDetailUi) {
    val notes = buildList {
        if (ui.distanceApprox) add(R.string.act_gps_approx_note)
        if (ui.hrNotRecorded) add(R.string.act_hr_not_recorded)
        if (ui.hotSeasonRun) add(R.string.act_hot_season_note)
    }
    notes.forEach { NoteRow(stringResource(it)) }
}
