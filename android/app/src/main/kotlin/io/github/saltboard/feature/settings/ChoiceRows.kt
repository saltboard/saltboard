// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.ui.components.ClockFormatToggle
import io.github.saltboard.core.ui.components.ConnectedChoiceRow
import io.github.saltboard.core.ui.components.UnitSystemToggle
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.units.ClockFormat
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.model.AppTheme
import io.github.saltboard.data.model.ColorStyle

/*
 * The settings with a few named choices as connected buttons, each a row of a segmented group.
 * Where a label is too long for its share of the row, the buttons stand under each
 * other: all of them stay in sight and no label is cut. TalkBack reads the title of the row with
 * every button ("Theme, System").
 */

/** "Units: Metric | Imperial" (docs/ux-units.md 3). */
@Composable
internal fun UnitsRow(
    selected: UnitSystem,
    onSelect: (UnitSystem) -> Unit,
    shapes: ListItemShapes,
) = ChoiceRow(R.string.settings_units_item, R.string.settings_units_hint, shapes) {
    UnitSystemToggle(selected, onSelect, title = it)
}

/** "Time format: System | 12-hour | 24-hour" (docs/ux-units.md 6). */
@Composable
internal fun ClockFormatRow(
    selected: ClockFormat,
    onSelect: (ClockFormat) -> Unit,
    shapes: ListItemShapes,
) = ChoiceRow(
    R.string.settings_clock_format_item,
    R.string.settings_clock_format_hint,
    shapes,
) {
    ClockFormatToggle(selected, onSelect, title = it)
}

/**
 * "Theme: System | Light | Dark" (ADR 0025). The buttons explain themselves, so there is no hint.
 * [selected] is the stored choice, never what the screen looks like: "System" can be dark, too.
 */
@Composable
internal fun ThemeRow(selected: AppTheme, onSelect: (AppTheme) -> Unit, shapes: ListItemShapes) =
    ChoiceRow(R.string.settings_theme, hint = null, shapes) {
        ConnectedChoiceRow(
            options = AppTheme.entries,
            selected = selected,
            label = { stringResource(it.labelRes()) },
            onSelect = onSelect,
            title = it,
            maxLines = 1,
            wraps = true,
        )
    }

/**
 * "Colors: Calm | Vivid" (android/docs/design.md §2.1). Two named choices and no switch, as "off"
 * would name no look.
 */
@Composable
internal fun ColorStyleRow(
    selected: ColorStyle,
    onSelect: (ColorStyle) -> Unit,
    shapes: ListItemShapes,
) = ChoiceRow(R.string.settings_color_style, R.string.settings_color_style_hint, shapes) {
    ConnectedChoiceRow(
        options = ColorStyle.entries,
        selected = selected,
        label = { stringResource(it.labelRes()) },
        onSelect = onSelect,
        title = it,
        maxLines = 1,
        wraps = true,
    )
}

/**
 * The [title], and under it the [hint], if any, and the [buttons], which get the title to read. The
 * buttons stand at the same distance from the text above them, be it the hint or the title.
 */
@Composable
private fun ChoiceRow(
    @StringRes title: Int,
    @StringRes hint: Int?,
    shapes: ListItemShapes,
    buttons: @Composable (title: String) -> Unit,
) = SegmentedListItem(
    shapes = shapes,
    supportingContent = {
        Column {
            hint?.let { Text(stringResource(it)) }
            Spacer(Modifier.height(SaltboardSpacing.s))
            buttons(stringResource(title))
        }
    },
) { Text(stringResource(title)) }

private fun AppTheme.labelRes(): Int = when (this) {
    AppTheme.System -> R.string.theme_system
    AppTheme.Light -> R.string.theme_light
    AppTheme.Dark -> R.string.theme_dark
}

private fun ColorStyle.labelRes(): Int = when (this) {
    ColorStyle.Calm -> R.string.color_style_calm
    ColorStyle.Vivid -> R.string.color_style_vivid
}
