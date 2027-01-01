// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalSystemIs24Hour
import io.github.saltboard.core.ui.spokenLabel
import io.github.saltboard.core.units.ClockFormat
import java.time.LocalTime

/**
 * Connected System | 12-hour | 24-hour toggle ([ConnectedChoiceRow]) for the "Time format" setting
 * on Login and in Settings (docs/ux-units.md 6). TalkBack reads each button with the [title] of the
 * setting and an example time in that format ("Time format, 12-hour, for example 1:05 PM");
 * "System" names what the phone uses now. Where a label does not fit a third of the row, the
 * buttons stand two in a row or under each other.
 */
@Composable
fun ClockFormatToggle(selected: ClockFormat, onSelect: (ClockFormat) -> Unit, title: String) {
    val systemIs24Hour = LocalSystemIs24Hour.current
    ConnectedChoiceRow(
        options = ClockFormat.entries,
        selected = selected,
        label = { it.label() },
        onSelect = onSelect,
        description = {
            val example = Format.timeOfDay(EXAMPLE_TIME, it.is24Hour(systemIs24Hour))
            stringResource(R.string.clock_format_option_a11y, it.spokenLabel(), example)
        },
        title = title,
        maxLines = 1,
        wraps = true,
    )
}

@Composable
private fun ClockFormat.label(): String = when (this) {
    ClockFormat.System -> stringResource(R.string.clock_format_system)
    ClockFormat.TwelveHour -> stringResource(R.string.clock_format_12h, Format.digits(12))
    ClockFormat.TwentyFourHour -> stringResource(R.string.clock_format_24h, Format.digits(24))
}

/** The [label] in whole words, where a language shortens the hours. */
@Composable
private fun ClockFormat.spokenLabel(): String = when (this) {
    ClockFormat.System -> label()
    ClockFormat.TwelveHour -> spokenLabel(R.string.clock_format_12h, Format.digits(12))
    ClockFormat.TwentyFourHour -> spokenLabel(R.string.clock_format_24h, Format.digits(24))
}

/** The time the TalkBack labels show as an example: 1:05 PM / 13:05. */
private val EXAMPLE_TIME: LocalTime = LocalTime.of(13, 5)
