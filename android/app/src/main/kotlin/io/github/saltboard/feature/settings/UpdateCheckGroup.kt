// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import io.github.saltboard.R
import io.github.saltboard.data.update.UpdateCheckMode

/**
 * Settings → Updates (ADR 0011, 0012): Off (the default) / Stable / Nightly / Canary as one
 * segmented group of radio rows (each row reads as a radio button to TalkBack), then a note on what
 * GitHub sees. Rows, not a connected button group: the labels are long in German or at 200 % font.
 */
@Composable
internal fun UpdateCheckGroup(selected: UpdateCheckMode, onSelect: (UpdateCheckMode) -> Unit) {
    val haptics = LocalHapticFeedback.current
    val modes = UpdateCheckMode.entries
    val count = modes.size + 1
    Column(
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
    ) {
        modes.forEachIndexed { index, mode ->
            val checked = mode == selected
            SegmentedListItem(
                onClick = {
                    if (!checked) {
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onSelect(mode)
                    }
                },
                shapes = ListItemDefaults.segmentedShapes(index, count),
                modifier = Modifier.semantics {
                    role = Role.RadioButton
                    this.selected = checked
                },
                leadingContent = { RadioButton(selected = checked, onClick = null) },
                supportingContent = { Text(stringResource(mode.hintRes())) },
            ) { Text(stringResource(mode.labelRes())) }
        }
        SegmentedListItem(
            shapes = ListItemDefaults.segmentedShapes(count - 1, count),
            supportingContent = { Text(stringResource(R.string.settings_updates_privacy)) },
        ) { Text(stringResource(R.string.settings_updates_privacy_title)) }
    }
}

private fun UpdateCheckMode.labelRes(): Int = when (this) {
    UpdateCheckMode.Off -> R.string.settings_updates_off
    UpdateCheckMode.Stable -> R.string.settings_updates_stable
    UpdateCheckMode.Nightly -> R.string.settings_updates_nightly
    UpdateCheckMode.Canary -> R.string.settings_updates_canary
}

private fun UpdateCheckMode.hintRes(): Int = when (this) {
    UpdateCheckMode.Off -> R.string.settings_updates_off_hint
    UpdateCheckMode.Stable -> R.string.settings_updates_stable_hint
    UpdateCheckMode.Nightly -> R.string.settings_updates_nightly_hint
    UpdateCheckMode.Canary -> R.string.settings_updates_canary_hint
}
