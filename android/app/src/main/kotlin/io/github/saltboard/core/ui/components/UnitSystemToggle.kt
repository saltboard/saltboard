// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.ui.spokenParts
import io.github.saltboard.core.units.UnitSystem

/**
 * Connected Metric | Imperial toggle ([ConnectedChoiceRow]): Login preselects the region default
 * with it and Settings changes it at any time (docs/ux-units.md 3). TalkBack reads each button with
 * the [title] of the setting and its examples ("Units, Metric, km, kg, ml, °C"). Where a label does
 * not fit half of the row, the buttons stand under each other.
 */
@Composable
fun UnitSystemToggle(selected: UnitSystem, onSelect: (UnitSystem) -> Unit, title: String) =
    ConnectedChoiceRow(
        options = UnitSystem.entries,
        selected = selected,
        label = { stringResource(it.labelRes()) },
        onSelect = onSelect,
        description = { spokenParts(stringResource(it.labelRes()), stringResource(it.hintRes())) },
        title = title,
        maxLines = 1,
        wraps = true,
    )

private fun UnitSystem.labelRes(): Int = when (this) {
    UnitSystem.Metric -> R.string.units_metric
    UnitSystem.Imperial -> R.string.units_imperial
}

private fun UnitSystem.hintRes(): Int = when (this) {
    UnitSystem.Metric -> R.string.units_metric_hint
    UnitSystem.Imperial -> R.string.units_imperial_hint
}
