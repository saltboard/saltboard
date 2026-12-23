// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.joined

import androidx.annotation.StringRes
import io.github.saltboard.R
import io.github.saltboard.core.metric.SessionNumbers
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.session.SessionMetric
import io.github.saltboard.core.ui.session.SessionMetricKind
import io.github.saltboard.core.ui.session.label
import java.time.LocalDateTime

/** One number of the table: as written ([text], without the row's unit) and what it stands for. */
sealed interface JoinedCell {
    data class Value(val value: JoinedValue) : JoinedCell

    /** A length of time (s) that is no metric of its own: how long the longest wave took. */
    data class Time(val seconds: Double) : JoinedCell

    data class Clock(val time: LocalDateTime) : JoinedCell

    data object None : JoinedCell
}

/**
 * A row of the table of the parts: a cell per part, then the [whole]. The [unit] stands beside the
 * label when every cell has the same one ("Max speed, km/h"); else each cell has its own.
 */
data class JoinedRow(
    @StringRes val label: Int,
    val unit: String?,
    val cells: List<JoinedCell>,
    val whole: JoinedCell,
)

/** The rows of the table, in this order. */
private val TABLE_KINDS = listOf(
    SessionMetricKind.Waves,
    SessionMetricKind.OnTheWater,
    SessionMetricKind.Duration,
    SessionMetricKind.Distance,
    SessionMetricKind.MaxSpeed,
    SessionMetricKind.LongestWave,
    SessionMetricKind.AvgSpeed,
    SessionMetricKind.AvgPace,
    SessionMetricKind.Pace100,
    SessionMetricKind.Pace500,
    SessionMetricKind.AvgHr,
    SessionMetricKind.MaxHr,
    SessionMetricKind.ElevGain,
    SessionMetricKind.Calories,
)

/** The table of [parts] with the numbers [all] of the whole. */
internal fun joinedRows(
    all: List<JoinedValue>,
    parts: List<JoinedPart>,
    totals: SessionNumbers,
): List<JoinedRow> {
    val waves = all.any { it.metric.kind == SessionMetricKind.Waves }
    val rows = TABLE_KINDS.flatMap { kind ->
        val whole = all.firstOrNull { it.metric.kind == kind } ?: return@flatMap emptyList()
        listOfNotNull(
            metricRow(whole, parts, waves),
            waveTimeRow(parts, totals, whole.known)
                .takeIf { kind == SessionMetricKind.LongestWave },
        )
    }
    val starts = parts.map { part -> part.start?.let(JoinedCell::Clock) ?: JoinedCell.None }
    return rows + JoinedRow(R.string.joined_start, null, starts, starts.first())
}

private fun metricRow(whole: JoinedValue, parts: List<JoinedPart>, waves: Boolean): JoinedRow {
    val values = parts.map { JoinedValue(it.metric(whole.metric, waves), it.numbers) }
    val shared = (values + whole).filter { it.known }.map { it.metric.unit }.distinct()
    return JoinedRow(
        label = joinedLabel(whole.metric.kind, waves),
        unit = shared.singleOrNull()?.ifEmpty { null },
        cells = values.map(::cell),
        whole = cell(whole),
    )
}

private fun cell(value: JoinedValue): JoinedCell =
    if (value.known) JoinedCell.Value(value) else JoinedCell.None

private fun waveTimeRow(
    parts: List<JoinedPart>,
    totals: SessionNumbers,
    known: Boolean,
): JoinedRow? {
    fun time(numbers: SessionNumbers): JoinedCell =
        numbers.longestWaveSeconds?.let(JoinedCell::Time) ?: JoinedCell.None
    if (parts.all { it.numbers.longestWaveSeconds == null }) return null
    return JoinedRow(
        label = R.string.joined_longest_wave_time,
        unit = null,
        cells = parts.map { time(it.numbers) },
        whole = if (known) time(totals) else JoinedCell.None,
    )
}

/**
 * The label of a metric here: with several recordings, the time is what was "Recorded", apart from
 * the time from start to finish, and the longest wave has room for its full name. With [waves] the
 * speed is the "Fastest wave": Garmin's top speed, in the list and the detail, is often the boat's.
 */
@StringRes
internal fun joinedLabel(kind: SessionMetricKind, waves: Boolean): Int = when (kind) {
    SessionMetricKind.MaxSpeed -> if (waves) R.string.joined_fastest_wave else kind.label
    SessionMetricKind.Duration -> R.string.joined_recorded
    SessionMetricKind.LongestWave -> R.string.joined_longest_wave
    else -> kind.label
}

/** The unit that [cell] writes itself in a row with [rowUnit]: its own when the row has none. */
internal fun ownUnit(metric: SessionMetric, rowUnit: String?): String? =
    metric.unit.takeIf { rowUnit == null && it.isNotEmpty() }

/** `44:05` or `1:24:17`. */
internal fun clock(seconds: Double): String = Format.clock(seconds)
