// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.session

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import io.github.saltboard.R
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalUnitSystem
import io.github.saltboard.core.ui.components.saltboardButtonShapes
import io.github.saltboard.core.ui.is24HourClock
import io.github.saltboard.core.ui.rowDistance
import io.github.saltboard.core.ui.spokenActivityDuration
import io.github.saltboard.core.ui.spokenMeasure
import io.github.saltboard.core.ui.spokenParts
import io.github.saltboard.core.ui.theme.SaltboardSizes
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.data.model.ActivityListItem

/**
 * The other [sessions] of a sport on one day, told apart by their time, for joining one by hand
 * ("Add session", "Join with…"); a tap on one calls [onPick] with its id.
 */
@Composable
fun SessionPickerDialog(
    title: String,
    sessions: List<ActivityListItem>,
    onPick: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                sessions.forEach { item -> PickerRow(item) { onPick(item.activityId) } }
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
private fun PickerRow(item: ActivityListItem, onClick: () -> Unit) {
    val time = item.startLocalDateTime?.toLocalTime()
        ?.let { Format.timeOfDay(it, is24HourClock()) }
    val duration = item.duration?.takeIf { it > 0.0 }
    val distance = rowDistance(item, LocalUnitSystem.current)
    val shown = listOfNotNull(time, duration?.let(Format::clock), distance?.text)
    val spoken = spokenParts(
        time,
        duration?.let { spokenActivityDuration(it) },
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
                contentDescription = spoken
            },
        )
    }
}
