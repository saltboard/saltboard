// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.metric.UsualBand
import io.github.saltboard.core.stats.TrendMath

/**
 * The fixed numbers that legends, insights and "About this metric" texts name (baseline days,
 * band widths, sleep and intensity guidelines), written by [Format] in the locale's digits and
 * passed to the strings as placeholders (docs/ux-i18n.md 3.4). Each comes from the constant the
 * app computes with, so a text never names another number than the chart or rule uses.
 */
object GuideNumbers {
    /** Days of the "usual" baseline (28). */
    fun baselineDays(): String = Format.integer(TrendMath.BASELINE_DAYS)

    /** Width of the resting heart rate's usual band, in bpm (3). */
    fun restingHrBand(): String = Format.integer(UsualBand.RESTING_HR_BPM)

    /** Hours of sleep most adults do best with, the short-night line (7). */
    fun sleepHours(): String = Format.integer(TrendMath.SHORT_NIGHT_SECONDS / SECONDS_PER_HOUR)

    /** The WHO's weekly intensity minutes (150). */
    fun weeklyIntensityMinutes(): String = Format.integer(TrendMath.WHO_WEEKLY_INTENSITY_MINUTES)

    /** Days of Garmin's HRV average (7). */
    fun hrvAverageDays(): String = Format.integer(TrendMath.HRV_AVERAGE_DAYS)

    private const val SECONDS_PER_HOUR = 3600
}

/**
 * The resting heart rate's usual band legend: "(28-day average ± 3 bpm)"; [spoken] is TalkBack's
 * form, the unit in words.
 */
@Composable
fun usualBandLegend(spoken: Boolean = false): String {
    val days = GuideNumbers.baselineDays()
    val band = GuideNumbers.restingHrBand()
    return if (spoken) {
        spokenLabel(R.string.metric_legend_usual_band, days, band)
    } else {
        stringResource(R.string.metric_legend_usual_band, days, band)
    }
}
