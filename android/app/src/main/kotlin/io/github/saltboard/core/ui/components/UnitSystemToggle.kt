// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import io.github.saltboard.R
import io.github.saltboard.core.units.UnitSystem

/**
 * Connected Metric | Imperial toggle (M3E button group, like the range selector): Login preselects
 * the region default with it and Settings changes it at any time (docs/ux-units.md 3). Each button
 * is a radio button for TalkBack, read with its examples ("Metric, km, kg, ml, °C").
 */
@Composable
fun UnitSystemToggle(
    selected: UnitSystem,
    onSelect: (UnitSystem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    Row(
        modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        UnitSystem.entries.forEachIndexed { i, units ->
            val checked = units == selected
            val label = stringResource(units.labelRes())
            val description = "$label, ${stringResource(units.hintRes())}"
            ToggleButton(
                checked = checked,
                onCheckedChange = {
                    if (!checked) {
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onSelect(units)
                    }
                },
                shapes = saltboardConnectedButtonShapes(i, UnitSystem.entries.size),
                modifier = Modifier.weight(1f).semantics {
                    role = Role.RadioButton
                    this.selected = checked
                },
            ) {
                // On the label, not the button: TalkBack would read both.
                Text(
                    label,
                    maxLines = 1,
                    modifier = Modifier.clearAndSetSemantics { contentDescription = description },
                )
            }
        }
    }
}

private fun UnitSystem.labelRes(): Int = when (this) {
    UnitSystem.Metric -> R.string.units_metric
    UnitSystem.Imperial -> R.string.units_imperial
}

private fun UnitSystem.hintRes(): Int = when (this) {
    UnitSystem.Metric -> R.string.units_metric_hint
    UnitSystem.Imperial -> R.string.units_imperial_hint
}
