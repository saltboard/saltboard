// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.joined

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.is24HourClock
import io.github.saltboard.core.ui.session.metricUnit
import io.github.saltboard.core.ui.session.spokenMetric
import io.github.saltboard.core.ui.spokenDuration
import io.github.saltboard.data.repository.PartState
import java.time.LocalDateTime

/** [value] for screen readers; "Not loaded" while it is not known. */
@Composable
internal fun spokenValue(value: JoinedValue): String =
    if (value.known) spokenMetric(value.metric, value.numbers) else notKnown()

/** The [value] of a part for screen readers: one that the part does not have is "none". */
@Composable
internal fun spokenCell(cell: JoinedCell): String = when (cell) {
    is JoinedCell.Value -> spokenValue(cell.value)
    is JoinedCell.Time -> spokenDuration(cell.seconds, withSeconds = true)
    is JoinedCell.Clock -> timeText(cell.time)
    JoinedCell.None -> notKnown()
}

@Composable
private fun notKnown(): String = stringResource(R.string.joined_no_value)

/** [cell] as written in a row with [rowUnit]. */
@Composable
internal fun cellText(cell: JoinedCell, rowUnit: String?): String = when (cell) {
    is JoinedCell.Value -> {
        val unit = ownUnit(cell.value.metric, rowUnit)
        listOfNotNull(cell.value.metric.number, unit).joinToString(" ")
    }

    is JoinedCell.Time -> clock(cell.seconds)

    is JoinedCell.Clock -> timeText(cell.time)

    JoinedCell.None -> NO_VALUE
}

@Composable
internal fun timeText(time: LocalDateTime): String =
    Format.timeOfDay(time.toLocalTime(), is24HourClock())

/** "4:54 – 5:24 PM"; null while one of the times is missing. */
@Composable
internal fun windowText(from: LocalDateTime?, to: LocalDateTime?): String? =
    if (from == null || to == null) {
        null
    } else {
        Format.timeWindow(from.toLocalTime(), to.toLocalTime(), is24HourClock())
    }
