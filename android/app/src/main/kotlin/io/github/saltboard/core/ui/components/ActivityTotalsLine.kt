// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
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
import io.github.saltboard.core.ui.spokenActivityDuration
import io.github.saltboard.core.ui.spokenList
import io.github.saltboard.core.ui.spokenMeasure
import io.github.saltboard.core.ui.spokenWhole
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.core.ui.unbroken

/**
 * The totals above an activity list (docs/ux-activities.md), e.g.
 * "8 activities · 24.6 km · 6h 40m · 2h 10m in the water · 1,240 active kcal", on as many lines as
 * they need. No line ends inside a value ([unbroken]) or starts with a dot. TalkBack reads one
 * description with the units spelled out.
 *
 * @param totals the set's totals; nothing is drawn when it has no part to show.
 */
@Composable
fun ActivityTotalsLine(totals: ActivityTotals, modifier: Modifier = Modifier) {
    val parts = totals.parts()
    if (parts.isEmpty()) return
    val text = parts.map { shownText(it) }.joinToString(SEPARATOR)
    val spoken = stringResource(
        R.string.act_summary_cd,
        spokenList(parts.map { spokenText(it) }),
    )
    Box(modifier.clearAndSetSemantics { contentDescription = spoken }) {
        WholeWordsText(
            text,
            MaterialTheme.typography.bodyMedium.tabularNumbers(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Held to the part before it, so it never starts a line. */
private const val SEPARATOR = "\u00A0· "

@Composable
private fun shownText(part: SummaryPart): String = when (part) {
    is SummaryPart.Count -> pluralStringResource(
        R.plurals.act_filter_summary_count,
        part.count,
        Format.integer(part.count),
    )

    is SummaryPart.Distance ->
        unbroken(Format.distance(part.meters, LocalUnitSystem.current))

    is SummaryPart.Time -> unbroken(Format.activityDuration(part.seconds))

    is SummaryPart.WaterTime -> stringResource(
        R.string.act_summary_in_water,
        unbroken(Format.activityDuration(part.seconds)),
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

    is SummaryPart.Time -> spokenActivityDuration(part.seconds)

    is SummaryPart.WaterTime -> stringResource(
        if (part.share) {
            R.string.act_summary_of_which_in_water_spoken
        } else {
            R.string.act_summary_in_water_spoken
        },
        spokenActivityDuration(part.seconds),
    )

    is SummaryPart.ActiveKcal ->
        spokenWhole(R.plurals.act_summary_active_kcal_spoken, Format.integer(part.kcal))
}
