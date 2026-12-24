// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.ui.components.ClockFormatToggle
import io.github.saltboard.core.ui.components.ConnectedChoiceRow
import io.github.saltboard.core.ui.components.UnitSystemToggle
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.units.ClockFormat
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.model.ColorStyle

/*
 * The settings with a few named choices as connected buttons, each item `index` of a segmented group
 * of `count`. Where a label is too long for its share of the row, the buttons stand under each
 * other: all of them stay in sight and no label is cut.
 */

/** "Units: Metric | Imperial" (docs/ux-units.md 3). */
@Composable
internal fun UnitsRow(
    selected: UnitSystem,
    onSelect: (UnitSystem) -> Unit,
    index: Int,
    count: Int,
) = ChoiceRow(R.string.settings_units_item, R.string.settings_units_hint, index, count) {
    UnitSystemToggle(selected, onSelect)
}

/** "Time format: System | 12-hour | 24-hour" (docs/ux-units.md 6). */
@Composable
internal fun ClockFormatRow(
    selected: ClockFormat,
    onSelect: (ClockFormat) -> Unit,
    index: Int,
    count: Int,
) = ChoiceRow(
    R.string.settings_clock_format_item,
    R.string.settings_clock_format_hint,
    index,
    count,
) {
    ClockFormatToggle(selected, onSelect)
}

/**
 * "Colors: Calm | Vivid" (android/docs/design.md §2.1). Two named choices and no switch, as "off"
 * would name no look.
 */
@Composable
internal fun ColorStyleRow(
    selected: ColorStyle,
    onSelect: (ColorStyle) -> Unit,
    index: Int,
    count: Int,
) = ChoiceRow(R.string.settings_color_style, R.string.settings_color_style_hint, index, count) {
    ConnectedChoiceRow(
        options = ColorStyle.entries,
        selected = selected,
        label = { stringResource(it.labelRes()) },
        onSelect = onSelect,
        maxLines = 1,
        wraps = true,
    )
}

/** The [title], and under it the [hint] and the [buttons]. */
@Composable
private fun ChoiceRow(
    @StringRes title: Int,
    @StringRes hint: Int,
    index: Int,
    count: Int,
    buttons: @Composable () -> Unit,
) = SegmentedListItem(
    shapes = ListItemDefaults.segmentedShapes(index, count),
    supportingContent = {
        Column(verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.s)) {
            Text(stringResource(hint))
            buttons()
        }
    },
) { Text(stringResource(title)) }

private fun ColorStyle.labelRes(): Int = when (this) {
    ColorStyle.Calm -> R.string.color_style_calm
    ColorStyle.Vivid -> R.string.color_style_vivid
}
