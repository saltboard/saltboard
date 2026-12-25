// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import io.github.saltboard.R
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalUnitSystem
import io.github.saltboard.core.ui.Measure
import io.github.saltboard.core.ui.chart.CurveSpan
import io.github.saltboard.core.ui.chart.SaltboardLineChart
import io.github.saltboard.core.ui.chart.curveTicks
import io.github.saltboard.core.ui.components.ChartSkeleton
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.components.SkeletonText
import io.github.saltboard.core.ui.components.loadingCard
import io.github.saltboard.core.ui.spokenBpm
import io.github.saltboard.core.ui.spokenMeasure
import io.github.saltboard.core.ui.theme.SaltboardSizes
import io.github.saltboard.core.ui.theme.SaltboardSpacing

/**
 * The charts of one scope ([current] run or lap, null = the whole activity): the details'
 * heart-rate and speed cards, their placeholders while the details load ([layout]), and the FIT
 * charts and HR zones.
 */
@Composable
internal fun ScopeCharts(
    ui: ActivityDetailUi,
    current: RunScope?,
    runs: RunsUi?,
    layout: DetailsLayout,
    activityColor: Color,
) {
    Column(verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.cardGap)) {
        // FIT charts and HR zones (docs/ux-activity-extras.md 5) replace the details-based HR and
        // speed cards where they have the same metric.
        val fitCharts = ui.charts?.forScope(current?.number)
        val hr = (if (current == null) ui.heartRate else current.heartRate)
            .takeUnless { fitCharts?.hasHeartRate == true }
        val speed = (if (current == null) ui.speed else current.speed)
            .takeUnless { fitCharts?.hasSpeed == true }
        // Session scope shades each run; a run scope already shows only that run's window.
        val bands = if (current == null) runs?.bands ?: RunBands.None else RunBands.None
        hr?.let {
            HeartRateCard(it, dimmed = ui.waterHrCaveat, color = activityColor, runBands = bands)
        }
        speed?.let { SpeedCard(it, color = activityColor, runBands = bands) }
        // The details charts the summary promises hold their place while the details load.
        val pending = layout.pendingCharts(
            ui,
            heartRateCovered = hr != null || fitCharts?.hasHeartRate == true,
            speedCovered = speed != null || fitCharts?.hasSpeed == true,
            runBands = !bands.isEmpty,
        )
        pending.heartRate?.let { slot ->
            ChartPlaceholder(
                label = stringResource(R.string.act_loading_heart_rate_chart),
                title = stringResource(R.string.act_chart_heart_rate),
                note = heartRateNote(ui.waterHrCaveat, bands).takeIf { slot.note },
            )
        }
        pending.speed?.let { slot ->
            ChartPlaceholder(
                label = stringResource(R.string.act_loading_speed_chart),
                title = stringResource(R.string.act_chart_speed),
                note = speedNote(bands).takeIf { slot.note },
            )
        }
        fitCharts?.let {
            ActivityChartsSection(it, activityColor, waterHrNote = ui.waterHrCaveat)
        }
    }
}

/**
 * A details chart while the details load: the same [ChartCardFrame] as the real card, with its
 * [title] and [note] (null = none, see [ChartSlot]) as [SkeletonText] of the real words, so the
 * lines wrap exactly as the real card's, and a [ChartSkeleton] of the chart's height; read by
 * TalkBack as one [label] node.
 */
@Composable
internal fun ChartPlaceholder(label: String, title: String, note: String?) {
    val typography = MaterialTheme.typography
    ChartCardFrame(
        title = { SkeletonText(title, typography.titleMedium) },
        note = note?.let { { SkeletonText(it, typography.bodyMedium) } },
        modifier = Modifier.loadingCard(label),
    ) {
        ChartSkeleton()
    }
}

/** A details chart card: [title], an optional [note] line under it, then the chart ([content]). */
@Composable
internal fun ChartCard(title: String, note: String?, content: @Composable () -> Unit) {
    ChartCardFrame(
        title = {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
        },
        note = note?.let {
            {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        content = content,
    )
}

/**
 * The layout of a details chart card, shared by [ChartCard] and [ChartPlaceholder] so a placeholder
 * has the real card's padding and spacing: [title], an optional [note] line, then the chart.
 */
@Composable
private fun ChartCardFrame(
    title: @Composable () -> Unit,
    note: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    SaltboardCard(modifier) {
        Column(
            Modifier.padding(SaltboardSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
        ) {
            title()
            note?.invoke()
            content()
        }
    }
}

/** Runs shaded on a session chart: 12% of the activity color (ux-activity-extras.md §7). */
private const val RUN_BAND_ALPHA = 0.12f

/** Legend under the chart title when runs are shaded, so the bands are not explained by color alone. */
@Composable
private fun runBandsNote(runBands: RunBands): String? = when {
    runBands.isEmpty -> null
    runBands.noun == ScopeNoun.Run -> stringResource(R.string.act_chart_runs_legend)
    else -> stringResource(R.string.act_chart_waves_legend)
}

/**
 * The heart-rate card's note line: the water-sport caveat ([dimmed]) and the runs legend; null =
 * none ([heartRateCardHasNote], the rule its placeholder follows too).
 */
@Composable
private fun heartRateNote(dimmed: Boolean, runBands: RunBands): String? {
    if (!heartRateCardHasNote(dimmed, !runBands.isEmpty)) return null
    return listOfNotNull(
        if (dimmed) stringResource(R.string.act_water_hr_note) else null,
        runBandsNote(runBands),
    ).joinToString(" · ")
}

/** The speed card's note line: the runs legend; null = none ([speedCardHasNote]). */
@Composable
private fun speedNote(runBands: RunBands): String? =
    if (speedCardHasNote(!runBands.isEmpty)) runBandsNote(runBands) else null

/** Chart description with the number of shaded runs appended for TalkBack. */
@Composable
private fun withRunBands(description: String, runBands: RunBands): String = if (runBands.isEmpty) {
    description
} else {
    description + ". " +
        pluralStringResource(
            if (runBands.noun == ScopeNoun.Run) {
                R.plurals.act_chart_runs_description
            } else {
                R.plurals.act_chart_waves_description
            },
            runBands.ranges.size,
            runBands.ranges.size,
        )
}

@Composable
private fun HeartRateCard(
    series: ChartSeries,
    dimmed: Boolean,
    color: Color,
    runBands: RunBands = RunBands.None,
) {
    val description = withRunBands(
        stringResource(
            R.string.act_hr_chart_description,
            Format.integer(series.average),
            spokenBpm(series.max),
        ),
        runBands,
    )
    ChartCard(
        title = stringResource(R.string.act_chart_heart_rate),
        note = heartRateNote(dimmed, runBands),
    ) {
        SaltboardLineChart(
            x = series.x,
            y = series.y,
            height = SaltboardSizes.chartOnDetail,
            xLabels = timeAxisLabels(series.x.maxOrNull() ?: 0.0),
            yTicks = remember(series) {
                curveTicks(series.y.min(), series.y.max(), CurveSpan.HeartRate)
            },
            // Dim only the line, not the axis labels (contrast).
            color = if (dimmed) color.copy(alpha = 0.6f) else color,
            areaFill = true,
            unit = stringResource(R.string.unit_bpm),
            gapThreshold = series.gapMinutes,
            contentDescription = description,
            xBands = runBands.ranges,
            xBandColor = color.copy(alpha = RUN_BAND_ALPHA),
        )
    }
}

@Composable
private fun SpeedCard(series: ChartSeries, color: Color, runBands: RunBands = RunBands.None) {
    val units = LocalUnitSystem.current
    val top = Measure(Format.decimal(series.max), units.speedUnit)
    val description =
        withRunBands(
            stringResource(R.string.act_speed_chart_description, spokenMeasure(top)),
            runBands,
        )
    ChartCard(title = stringResource(R.string.act_chart_speed), note = speedNote(runBands)) {
        SaltboardLineChart(
            x = series.x,
            y = series.y,
            height = SaltboardSizes.chartOnDetail,
            xLabels = timeAxisLabels(series.x.maxOrNull() ?: 0.0),
            yTicks = remember(series) {
                curveTicks(series.y.min(), series.y.max(), CurveSpan.Speed)
            },
            color = color,
            unit = units.speedUnit.symbol,
            gapThreshold = series.gapMinutes,
            contentDescription = description,
            xBands = runBands.ranges,
            xBandColor = color.copy(alpha = RUN_BAND_ALPHA),
        )
    }
}
