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
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalSystemIs24Hour
import io.github.saltboard.core.units.ClockFormat
import java.time.LocalTime

/**
 * Connected System | 12-hour | 24-hour toggle (M3E button group, like [UnitSystemToggle]) for the
 * "Time format" setting on Login and in Settings (docs/ux-units.md 6). Each button is a radio
 * button for TalkBack, read with an example time in that format ("12-hour, 1:05 PM"); "System"
 * names what the phone uses now.
 */
@Composable
fun ClockFormatToggle(
    selected: ClockFormat,
    onSelect: (ClockFormat) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val systemIs24Hour = LocalSystemIs24Hour.current
    Row(
        modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        ClockFormat.entries.forEachIndexed { i, format ->
            val checked = format == selected
            val label = when (format) {
                ClockFormat.System -> stringResource(R.string.clock_format_system)

                ClockFormat.TwelveHour -> stringResource(
                    R.string.clock_format_12h,
                    Format.digits(12),
                )

                ClockFormat.TwentyFourHour ->
                    stringResource(R.string.clock_format_24h, Format.digits(24))
            }
            val example = Format.timeOfDay(EXAMPLE_TIME, format.is24Hour(systemIs24Hour))
            val description = stringResource(R.string.clock_format_option_a11y, label, example)
            ToggleButton(
                checked = checked,
                onCheckedChange = {
                    if (!checked) {
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onSelect(format)
                    }
                },
                shapes = saltboardConnectedButtonShapes(i, ClockFormat.entries.size),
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

/** The time the TalkBack labels show as an example: 1:05 PM / 13:05. */
private val EXAMPLE_TIME: LocalTime = LocalTime.of(13, 5)
