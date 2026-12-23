// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.HrvStatusShare
import io.github.saltboard.core.metric.UsualBand
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.GuideNumbers
import io.github.saltboard.core.ui.chart.TrendBarChart
import io.github.saltboard.core.ui.chart.TrendLineChart
import io.github.saltboard.core.ui.chart.TrendRangeBarChart
import io.github.saltboard.core.ui.chart.describeUsualRange
import io.github.saltboard.core.ui.components.HrvStatus
import io.github.saltboard.core.ui.components.SkeletonText
import io.github.saltboard.core.ui.components.hrvStatusWord
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme

// ---------------------------------------------------------------- resting heart rate

@Composable
internal fun RestingHrCard(summary: TrendsSummary) {
    val rhr = summary.restingHr
    val metric = stringResource(R.string.metric_resting_hr)
    val mean = rhr.mean ?: return NoReadingsCard(summary, metric, DetailMetric.HeartRate)
    val bpm = stringResource(R.string.unit_bpm)
    TrendCard(title = metric, metric = DetailMetric.HeartRate) {
        HeroValue(
            Format.integer(mean),
            unit = bpm,
            label = withCoverage(
                stringResource(R.string.trends_average),
                summary.coverage(rhr.perDay),
            ),
        )
        ChangeLine(
            rhr.change,
            summary.previousReference(),
            pending = rhr.changePending,
        ) { signedInt(it, " $bpm") }
        // The note explains the change line, which the first day of a period does not have.
        if (summary.hotSeasonNote && summary.comparesDays) {
            HotSeasonNote(R.string.trends_rhr_hot_season)
        }
        // The usual band: the 28 days before the period ± 3 bpm, the same days as "Your usual".
        val band = UsualBand.around(rhr.baseline, UsualBand.RESTING_HR_BPM)
        TrendLineChart(
            values = rhr.perDay,
            xLabels = xLabels(summary.period, summary.days),
            description = withUsualRange(
                seriesDescription(metric, summary, rhr.perDay) { "${Format.integer(it)} $bpm" },
                band,
                bpm,
            ),
            tooltip = { i ->
                rhr.perDay[i]?.let { "${dayLabel(summary.days[i])} · ${Format.integer(it)} $bpm" }
            },
            formatTick = { Format.integer(it) },
            bandLow = band?.let { b -> rhr.perDay.map { b.start } },
            bandHigh = band?.let { b -> rhr.perDay.map { b.endInclusive } },
            highlightIndex = summary.todayIndex(),
            futureFrom = summary.futureFrom,
        )
        UsualLine(
            rhr.baseline?.let {
                "${Format.integer(it)} $bpm"
            },
            rhr.changeVsBaseline,
            pending = rhr.baselinePending,
            compares = summary.comparesDays,
        ) { signedInt(it, " $bpm") }
        // The legend keeps its place while the baseline loads, so the card does not grow.
        if (summary.restingHrBandFits) {
            if (band != null) {
                BandLegend(TrendsLegend.RestingHrBand)
            } else {
                SkeletonText(
                    TrendsLegend.RestingHrBand.text(),
                    MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}

// ---------------------------------------------------------------- HRV

@Composable
internal fun HrvCard(summary: TrendsSummary) {
    val hrv = summary.hrv
    val metric = stringResource(R.string.trends_hrv_title)
    val mean = hrv.mean ?: return NoReadingsCard(summary, metric, DetailMetric.Hrv)
    val ms = stringResource(R.string.unit_ms)
    TrendCard(title = metric, metric = DetailMetric.Hrv) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.l),
        ) {
            HeroValue(
                Format.integer(hrv.latestWeeklyAverage ?: mean.rounded()),
                unit = ms,
                label = if (hrv.latestWeeklyAverage != null) {
                    stringResource(R.string.trends_hrv_weekly_avg, GuideNumbers.hrvAverageDays())
                } else {
                    stringResource(R.string.trends_average)
                },
            )
            HrvStatus(hrv.latestStatus)
        }
        StatusShareLine(hrv.statusShare)
        StatLine(
            withCoverage(
                stringResource(R.string.trends_hrv_nightly_mean),
                summary.coverage(hrv.perNight),
                nights = true,
            ),
            "${Format.integer(mean)} $ms",
        )
        ChangeLine(
            hrv.change,
            summary.previousReference(),
            pending = hrv.changePending,
        ) { signedInt(it, " $ms") }
        TrendLineChart(
            values = hrv.perNight,
            xLabels = xLabels(summary.period, summary.days),
            description = withUsualRange(
                seriesDescription(metric, summary, hrv.perNight, nights = true) {
                    "${Format.integer(it)} $ms"
                },
                latestBand(hrv.bandLow, hrv.bandHigh),
                ms,
            ),
            tooltip = { i ->
                hrv.perNight[i]?.let { v ->
                    val band = if (hrv.bandLow[i] != null && hrv.bandHigh[i] != null) {
                        " (${Format.integer(hrv.bandLow[i])}–${Format.integer(hrv.bandHigh[i])})"
                    } else {
                        ""
                    }
                    "${dayLabel(summary.days[i])} · ${Format.integer(v)} $ms$band"
                }
            },
            formatTick = { Format.integer(it) },
            bandLow = hrv.bandLow,
            bandHigh = hrv.bandHigh,
            highlightIndex = summary.todayIndex(),
            futureFrom = summary.futureFrom,
        )
        if (hrv.bandLow.any { it != null }) BandLegend(TrendsLegend.HrvBand)
    }
}

/** What the shaded band of a recovery chart is, under the chart. */
@Composable
private fun BandLegend(legend: TrendsLegend) {
    Text(
        legend.text(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** [description] and "Usual range ‹low› to ‹high› ‹unit›." when a [band] is drawn. */
@Composable
private fun withUsualRange(
    description: String,
    band: ClosedFloatingPointRange<Double>?,
    unit: String,
): String = band?.let {
    describeUsualRange(
        description,
        Format.integer(it.start),
        "${Format.integer(it.endInclusive)} $unit",
    )
} ?: description

/**
 * The resting HR card can draw its usual band: the 28 days before the period give a valid
 * baseline, or are still loading. The card and its skeleton keep the band legend's place by this
 * one rule, so neither grows nor shrinks when the baseline arrives.
 */
internal val TrendsSummary.restingHrBandFits: Boolean
    get() = restingHr.baseline != null || TrendsInput.Baseline in pending

/** The band of the latest day that has both bounds (Garmin's HRV balanced range), or null. */
internal fun latestBand(
    low: List<Double?>,
    high: List<Double?>,
): ClosedFloatingPointRange<Double>? =
    low.indices.reversed().firstNotNullOfOrNull { UsualBand.balanced(low[it], high.getOrNull(it)) }

/**
 * "Balanced on 24 of 30 days": Garmin's latest status and how often it held (docs/health.md
 * §2); nothing without [share] (no status or too few days).
 */
@Composable
private fun StatusShareLine(share: HrvStatusShare?) {
    if (share == null) return
    SummaryLine(
        stringResource(
            R.string.trends_hrv_status_share,
            hrvStatusWord(share.status),
            pluralText(R.plurals.trends_coverage_days, share.of, share.days, share.of),
        ),
    )
}

// ---------------------------------------------------------------- Body Battery

@Composable
internal fun BodyBatteryCard(summary: TrendsSummary) {
    val bb = summary.bodyBattery
    val metric = stringResource(R.string.metric_body_battery)
    if (!bb.hasData) return NoReadingsCard(summary, metric, DetailMetric.BodyBattery)
    TrendCard(title = metric, metric = DetailMetric.BodyBattery) {
        Row(horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.l)) {
            HeroValue(
                Format.integer(bb.meanHigh),
                unit = null,
                label = withCoverage(
                    stringResource(R.string.trends_bb_avg_high),
                    summary.coverage(bb.highPerDay),
                ),
            )
            HeroValue(
                Format.integer(bb.meanLow),
                unit = null,
                label = stringResource(R.string.trends_bb_avg_low),
            )
        }
        ChangeLine(bb.change, summary.previousReference(), pending = bb.changePending)
        TrendRangeBarChart(
            low = bb.lowPerDay,
            high = bb.highPerDay,
            xLabels = xLabels(summary.period, summary.days),
            description = seriesDescription(
                stringResource(R.string.trends_bb_high_desc),
                summary,
                bb.highPerDay,
            ) {
                Format.integer(it)
            },
            tooltip = { i ->
                bb.highPerDay[i]?.let { h ->
                    "${dayLabel(
                        summary.days[i],
                    )} · ${Format.integer(bb.lowPerDay[i] ?: h)}–${Format.integer(h)}"
                }
            },
            formatTick = { Format.integer(it) },
            color = SaltboardTheme.colors.seriesBattery,
            highlightIndex = summary.todayIndex(),
            futureFrom = summary.futureFrom,
        )
        OvernightChargeLines(summary, bb)
    }
}

/**
 * Under the Body Battery range bars (#48): "Average overnight charge · 6 of 7 nights   +45" and
 * its change against the previous period (arrow + number + words, ± 10). Hidden when no night of
 * the period has a charge (a watch without sleep tracking); a night without one is missing, not 0.
 */
@Composable
private fun OvernightChargeLines(summary: TrendsSummary, bb: BodyBatteryStats) {
    val charge = bb.meanCharge ?: return
    StatLine(
        withCoverage(
            stringResource(R.string.trends_bb_avg_charge),
            summary.coverage(bb.chargePerDay),
            nights = true,
        ),
        signedInt(charge),
    )
    ChangeLine(
        bb.chargeChange,
        summary.previousReference(),
        pending = bb.chargeChangePending,
    )
}

// ---------------------------------------------------------------- stress

@Composable
internal fun StressCard(summary: TrendsSummary) {
    val stress = summary.stress
    val metric = stringResource(R.string.metric_stress)
    val mean = stress.mean ?: return NoReadingsCard(summary, metric, DetailMetric.Stress)
    TrendCard(
        title = metric,
        trailing = stringResource(stressBand(mean)),
        metric = DetailMetric.Stress,
    ) {
        HeroValue(
            Format.integer(mean),
            unit = null,
            label = withCoverage(
                stringResource(R.string.trends_average),
                summary.coverage(stress.perDay),
            ),
        )
        ChangeLine(
            stress.change,
            summary.previousReference(),
            pending = stress.changePending,
        )
        TrendBarChart(
            values = stress.perDay,
            xLabels = xLabels(summary.period, summary.days),
            description = seriesDescription(metric, summary, stress.perDay) {
                Format.integer(it)
            },
            tooltip = { i ->
                stress.perDay[i]?.let { "${dayLabel(summary.days[i])} · ${Format.integer(it)}" }
            },
            formatTick = { Format.integer(it) },
            // Fixed series token: amber, like the intensity series.
            color = SaltboardTheme.colors.seriesIntensity,
            highlightIndex = summary.todayIndex(),
            futureFrom = summary.futureFrom,
        )
        UsualLine(
            stress.baseline?.let { Format.integer(it) },
            stress.changeVsBaseline,
            pending = stress.baselinePending,
            compares = summary.comparesDays,
        )
    }
}

/**
 * A recovery card of a period without a single reading: "—" + "no readings this week" / "…this
 * month" (docs/ux-empty-states.md section 5), still opening the metric's detail.
 */
@Composable
private fun NoReadingsCard(summary: TrendsSummary, title: String, metric: DetailMetric) {
    EmptyMeasurementCard(
        title = title,
        reason = stringResource(
            if (summary.period == TrendsPeriod.Week) {
                R.string.trends_no_readings_week
            } else {
                R.string.trends_no_readings_month
            },
        ),
        metric = metric,
    )
}

/** Garmin's stress bands (health.md): 0–25 rest, 26–50 low, 51–75 medium, 76–100 high. */
private fun stressBand(value: Double): Int = when {
    value <= 25 -> R.string.trends_stress_rest
    value <= 50 -> R.string.trends_stress_low
    value <= 75 -> R.string.trends_stress_medium
    else -> R.string.trends_stress_high
}
