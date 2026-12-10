// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import io.github.saltboard.R
import io.github.saltboard.core.metric.ActivityTotals
import io.github.saltboard.core.metric.SummaryPart
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalUnitSystem
import io.github.saltboard.core.ui.spokenMeasure
import io.github.saltboard.core.ui.theme.tabularNumbers

/**
 * The one-line totals above an activity list (docs/ux-activity-summaries.md), e.g.
 * "8 activities · 24.6 km · 6h 40m · 2h 10m in the water · 1,240 active kcal". Wraps to at most
 * two lines; TalkBack reads one description with the units spelled out.
 *
 * @param totals the set's totals; nothing is drawn when it has no part to show.
 * @param withCount false where the count is already on screen ([ActivityTotals.parts]).
 */
@Composable
fun ActivityTotalsLine(totals: ActivityTotals, withCount: Boolean, modifier: Modifier = Modifier) {
    val parts = totals.parts(withCount)
    if (parts.isEmpty()) return
    val text = parts.map { shownText(it) }.joinToString(" · ")
    val spoken = stringResource(
        R.string.act_summary_cd,
        parts.map { spokenText(it) }.joinToString(", "),
    )
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 2,
        modifier = modifier.clearAndSetSemantics { contentDescription = spoken },
    )
}

@Composable
private fun shownText(part: SummaryPart): String = when (part) {
    is SummaryPart.Count -> pluralStringResource(
        R.plurals.act_filter_summary_count,
        part.count,
        Format.integer(part.count),
    )

    is SummaryPart.Distance -> Format.distance(part.meters, LocalUnitSystem.current)

    is SummaryPart.Time -> Format.duration(part.seconds)

    is SummaryPart.WaterTime -> stringResource(
        R.string.act_summary_in_water,
        Format.duration(part.seconds),
    )

    is SummaryPart.ActiveKcal -> stringResource(
        R.string.act_summary_active_kcal,
        Format.integer(part.kcal),
    )
}

@Composable
private fun spokenText(part: SummaryPart): String = when (part) {
    is SummaryPart.Count -> pluralStringResource(
        R.plurals.act_filter_summary_count,
        part.count,
        Format.integer(part.count),
    )

    is SummaryPart.Distance ->
        spokenMeasure(Format.distanceMeasure(part.meters, LocalUnitSystem.current))

    is SummaryPart.Time -> spokenDuration(part.seconds)

    is SummaryPart.WaterTime -> stringResource(
        if (part.share) {
            R.string.act_summary_of_which_in_water_spoken
        } else {
            R.string.act_summary_in_water_spoken
        },
        spokenDuration(part.seconds),
    )

    is SummaryPart.ActiveKcal -> stringResource(
        R.string.act_summary_active_kcal_spoken,
        Format.integer(part.kcal),
    )
}

/** "6 hours 40 minutes", "40 minutes", "2 hours". */
@Composable
private fun spokenDuration(seconds: Double): String {
    val (hours, minutes) = Format.hoursMinutes(seconds)
    val h = hours.toInt()
    val m = minutes.toInt()
    val hoursText = pluralStringResource(R.plurals.act_summary_hours_spoken, h, h)
    val minutesText = pluralStringResource(R.plurals.act_summary_minutes_spoken, m, m)
    return when {
        h == 0 -> minutesText
        m == 0 -> hoursText
        else -> "$hoursText $minutesText"
    }
}
