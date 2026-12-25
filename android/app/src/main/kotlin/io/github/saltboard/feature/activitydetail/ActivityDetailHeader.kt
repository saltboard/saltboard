// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.ui.DateSkeleton
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.components.SaltboardMenuItem
import io.github.saltboard.core.ui.components.SaltboardOverflowMenu
import io.github.saltboard.core.ui.components.saltboardIconButtonShapes
import io.github.saltboard.core.ui.is24HourClock
import io.github.saltboard.core.ui.session.SessionPickerDialog
import io.github.saltboard.core.ui.spokenParts
import io.github.saltboard.core.ui.startCased

/**
 * The button at the end of the top bar: the same activity in Garmin Connect (companion role: the app
 * if it is installed, else the website). While the day has other sessions it can be joined with, a
 * menu takes its place, with "Join with…" and Garmin Connect.
 */
@Composable
internal fun DetailMenu(joining: DetailJoining, onOpenInConnect: () -> Unit) {
    if (joining.sessions.addable.isEmpty()) {
        IconButton(onClick = onOpenInConnect, shapes = saltboardIconButtonShapes()) {
            Icon(
                Icons.AutoMirrored.Filled.OpenInNew,
                contentDescription = stringResource(R.string.act_open_in_connect),
            )
        }
        return
    }
    var open by remember { mutableStateOf(false) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, shapes = saltboardIconButtonShapes()) {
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

/** "Sat, Dec 19, 2026, 5:24 PM · Lagoon Bay" under the activity's name; null without either. */
@Composable
internal fun detailSubtitle(ui: ActivityDetailUi): String? {
    val start = ui.start?.let {
        val date = startCased(Format.date(it, DateSkeleton.WEEKDAY_DAY_MONTH_YEAR))
        spokenParts(date, Format.timeOfDay(it.toLocalTime(), is24HourClock()))
    }
    return listOfNotNull(start, ui.location?.takeIf { it.isNotBlank() })
        .joinToString(" · ").ifEmpty { null }
}

/** "Session 2 of 3 that day" for one of several sessions of a day; nothing otherwise. */
@Composable
internal fun SessionsLine(ui: ActivityDetailUi) {
    ui.sessions?.takeIf { it.total > 1 }?.let { sessions ->
        Text(
            stringResource(R.string.act_session_of, sessions.index, sessions.total),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
