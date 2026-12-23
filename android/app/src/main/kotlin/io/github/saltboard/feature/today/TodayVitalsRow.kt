// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.GuideNumbers
import io.github.saltboard.core.ui.art.MetricGlyph
import io.github.saltboard.core.ui.components.MetricTile
import io.github.saltboard.core.ui.components.MetricTileRow
import io.github.saltboard.core.ui.components.MetricTileSkeleton
import io.github.saltboard.core.ui.components.StatusLine
import io.github.saltboard.core.ui.components.TileRowScope
import io.github.saltboard.core.ui.components.hrvStatusWord
import io.github.saltboard.core.ui.spokenBpm
import io.github.saltboard.core.ui.spokenWhole
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.Topic
import kotlin.math.abs

/**
 * Vitals row (docs/ux-home.md section 5.6): resting HR, HRV and stress as equal tiles, each its own
 * tap target with a verdict in words under the number. All three tiles always stay
 * (docs/ux-empty-states.md section 4): a missing value shows "—" with the [missing] reason, and
 * still opens its metric. [isToday] false names an earlier night "that night".
 *
 * @param insight what the three together say (docs/health.md section 4), in words under the row.
 */
@Composable
internal fun VitalsRow(
    vitals: VitalsModel,
    onOpen: (DetailMetric) -> Unit = {},
    missing: MissingReason = MissingReason.NoReading,
    isToday: Boolean = true,
    insight: Insight? = null,
) {
    // A part that failed reads "Not loaded" (or "Offline") instead of the day's reason.
    val failedReason = if (missing == MissingReason.Offline) missing else MissingReason.NotLoaded
    val reason = if (vitals.failed) failedReason else missing
    Column(verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs)) {
        MetricTileRow {
            VitalTile(
                topic = Topic.Heart,
                glyph = MetricGlyph.HeartRate,
                label = stringResource(R.string.today_vitals_rhr),
                reading = vitals.restingHr?.let { restingHrReading(it, vitals.restingHrTrend) },
                missing = reason,
                onClick = { onOpen(DetailMetric.HeartRate) },
            )
            VitalTile(
                topic = Topic.Heart,
                glyph = MetricGlyph.Hrv,
                label = stringResource(R.string.today_vitals_hrv),
                reading = vitals.hrv?.let { hrvReading(it, isToday) },
                missing = reason,
                onClick = { onOpen(DetailMetric.Hrv) },
            )
            VitalTile(
                topic = Topic.Energy,
                glyph = MetricGlyph.Stress,
                label = stringResource(R.string.today_vitals_stress),
                reading = vitals.stress?.let { stressReading(it) },
                missing = reason,
                onClick = { onOpen(DetailMetric.Stress) },
            )
        }
        if (insight != null) {
            StatusLine(
                insightText(insight),
                Modifier.padding(horizontal = SaltboardSpacing.m),
            )
        }
    }
}

/**
 * The vitals row while its parts load: the blocks take the lines of the row's usual words, so the
 * row keeps its height when the values arrive.
 */
@Composable
internal fun VitalsSkeleton(modifier: Modifier = Modifier) {
    MetricTileRow(modifier) {
        MetricTileSkeleton(
            stringResource(R.string.today_vitals_rhr),
            stringResource(R.string.unit_bpm),
            listOf(stringResource(R.string.today_vitals_about_usual)),
        )
        MetricTileSkeleton(
            stringResource(R.string.today_vitals_hrv),
            stringResource(R.string.unit_ms),
            listOf(
                stringResource(R.string.today_vitals_last_night),
                hrvStatusWord("BALANCED"),
            ),
        )
        MetricTileSkeleton(
            stringResource(R.string.today_vitals_stress),
            unit = null,
            listOf(
                stringResource(R.string.today_vitals_of_max, Format.integer(STRESS_MAX)),
                stressBandLabel(StressBand.Low),
            ),
        )
    }
}

/**
 * What a tile shows and says for a value.
 *
 * @property verdict the lines under the number, at most two; empty while nothing is known.
 * @property spoken [number], [unit] and [verdict] for TalkBack: units in words, and in full what
 *   the lines shorten.
 */
private class Reading(
    val number: String,
    val unit: String?,
    val verdict: List<String>,
    val spoken: List<String>,
)

/** One tile of the row; a null [reading] shows "—" with the [missing] reason under it. */
@Composable
private fun TileRowScope.VitalTile(
    topic: Topic,
    glyph: MetricGlyph,
    label: String,
    reading: Reading?,
    missing: MissingReason,
    onClick: () -> Unit,
) {
    val statements = reading?.verdict ?: listOf(reasonText(missing))
    val read = reading?.spoken ?: listOf(spokenReasonText(missing))
    MetricTile(
        topic = topic,
        glyph = glyph,
        label = label,
        value = reading?.number ?: stringResource(R.string.today_value_missing),
        unit = reading?.unit,
        spoken = read.fold(label) { spoken, next ->
            stringResource(R.string.today_a11y_join, spoken, next)
        },
        onClick = onClick,
        muted = reading == null,
    ) {
        statements.forEach { StatusLine(it) }
    }
}

/** `53 bpm`, "about usual" or "3 below usual" (docs/health.md section 2). */
@Composable
private fun restingHrReading(bpm: Int, trend: Trend?): Reading {
    val verdict = trend?.let {
        val amount = Format.integer(abs(it.delta))
        when (it.direction) {
            TrendDirection.Up -> stringResource(R.string.today_vitals_above_usual, amount)
            TrendDirection.Down -> stringResource(R.string.today_vitals_below_usual, amount)
            TrendDirection.Same -> stringResource(R.string.today_vitals_about_usual)
        }
    }
    return Reading(
        number = Format.integer(bpm),
        unit = stringResource(R.string.unit_bpm),
        verdict = listOfNotNull(verdict),
        spoken = listOfNotNull(spokenBpm(bpm), verdict),
    )
}

/**
 * Last night's HRV, else Garmin's 7-day average; null when Garmin has neither. The first line names
 * which of the two the number is, the second is Garmin's status. The status speaks of the 7-day
 * average, not of the night: TalkBack says so, the tile has no room for it. Without a status Garmin
 * is still learning the person's usual.
 */
@Composable
private fun hrvReading(hrv: HrvTile, isToday: Boolean): Reading? {
    val number = (hrv.lastNight ?: hrv.weeklyAvg)?.let { Format.integer(it) } ?: return null
    val days = GuideNumbers.hrvAverageDays()
    val night = stringResource(
        if (isToday) R.string.today_vitals_last_night else R.string.today_vitals_that_night,
    ).takeIf { hrv.lastNight != null }
    val status = hrvStatusWord(hrv.status)
    val average = stringResource(R.string.today_vitals_hrv_average, days, status)
    val learning = status == stringResource(R.string.hrv_building)
    return Reading(
        number = number,
        unit = stringResource(R.string.unit_ms),
        verdict = listOf(
            night ?: stringResource(R.string.today_vitals_seven_days, days),
            if (learning) stringResource(R.string.today_vitals_hrv_learning) else status,
        ),
        spoken = listOfNotNull(
            spokenWhole(R.plurals.unit_spoken_ms, number),
            night,
            if (learning && night != null) status else average,
        ),
    )
}

/** `23`, "of 100" and Garmin's word for the band. */
@Composable
private fun stressReading(stress: StressTile): Reading {
    val average = Format.integer(stress.average)
    val max = Format.integer(STRESS_MAX)
    val band = stressBandLabel(stress.band)
    return Reading(
        number = average,
        unit = null,
        verdict = listOf(stringResource(R.string.today_vitals_of_max, max), band),
        spoken = listOf(stringResource(R.string.today_vitals_of_max_spoken, average, max), band),
    )
}

@Composable
private fun stressBandLabel(band: StressBand): String = stringResource(
    when (band) {
        StressBand.Rest -> R.string.today_stress_rest
        StressBand.Low -> R.string.today_stress_low
        StressBand.Medium -> R.string.today_stress_medium
        StressBand.High -> R.string.today_stress_high
    },
)

/** Top of Garmin's stress scale. */
private const val STRESS_MAX = 100
