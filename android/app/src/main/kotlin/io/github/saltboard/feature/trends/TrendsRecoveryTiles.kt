// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.MetricChange
import io.github.saltboard.core.metric.UsualBand
import io.github.saltboard.core.stats.Direction
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.GuideNumbers
import io.github.saltboard.core.ui.art.MetricGlyph
import io.github.saltboard.core.ui.chart.SmallLine
import io.github.saltboard.core.ui.chart.describeUsualRange
import io.github.saltboard.core.ui.components.CardSkeleton
import io.github.saltboard.core.ui.components.MetricTile
import io.github.saltboard.core.ui.components.MetricTilePair
import io.github.saltboard.core.ui.components.StatusLine
import io.github.saltboard.core.ui.components.TileRowScope
import io.github.saltboard.core.ui.components.WholeWordsText
import io.github.saltboard.core.ui.components.hrvStatusWord
import io.github.saltboard.core.ui.loadingText
import io.github.saltboard.core.ui.spokenBpm
import io.github.saltboard.core.ui.spokenList
import io.github.saltboard.core.ui.spokenParts
import io.github.saltboard.core.ui.spokenWhole
import io.github.saltboard.core.ui.theme.CardTone
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.Topic
import io.github.saltboard.core.ui.theme.tabularNumbers

/*
 * The recovery tiles (docs/ux-trends.md section 6): resting heart rate, HRV, Body Battery and
 * stress, each with a small line on the real days of the period over the person's usual range.
 */

/** The two rows of the recovery tiles. */
internal enum class RecoveryRow { Heart, Energy }

private enum class RecoveryTile(
    val input: TrendsInput,
    val metric: DetailMetric,
    @StringRes val label: Int,
    val topic: Topic,
    val glyph: MetricGlyph,
) {
    RestingHr(
        TrendsInput.Days,
        DetailMetric.HeartRate,
        R.string.today_vitals_rhr,
        Topic.Heart,
        MetricGlyph.HeartRate,
    ),
    Hrv(
        TrendsInput.Hrv,
        DetailMetric.Hrv,
        R.string.today_vitals_hrv,
        Topic.Heart,
        MetricGlyph.Hrv,
    ),
    BodyBattery(
        TrendsInput.Days,
        DetailMetric.BodyBattery,
        R.string.today_body_battery_title,
        Topic.Energy,
        MetricGlyph.BodyBattery,
    ),
    Stress(
        TrendsInput.Days,
        DetailMetric.Stress,
        R.string.today_vitals_stress,
        Topic.Energy,
        MetricGlyph.Stress,
    ),
}

private val RecoveryRow.tiles: List<RecoveryTile>
    get() = when (this) {
        RecoveryRow.Heart -> listOf(RecoveryTile.RestingHr, RecoveryTile.Hrv)
        RecoveryRow.Energy -> listOf(RecoveryTile.BodyBattery, RecoveryTile.Stress)
    }

/** One [row] of tiles; each shows its own skeleton while its own part loads. */
@Composable
internal fun RecoveryTiles(
    row: RecoveryRow,
    summary: TrendsSummary,
    modifier: Modifier = Modifier,
) {
    val usual = remember(summary) { TrendsUsual.recovery(summary) }
    MetricTilePair(row.tiles.map { stringResource(it.label) }, modifier) {
        row.tiles.forEach { tile ->
            if (summary.showsSkeleton(tile.input)) {
                CardSkeleton(loadingText(stringResource(tile.label)), tile.tone()) {
                    RecoveryTileOf(tile, usual, clickable = false)
                }
            } else {
                RecoveryTileOf(tile, summary, clickable = true)
            }
        }
    }
}

/** Body Battery is the one coloured block of the four (android/docs/design.md section 1). */
@Composable
private fun RecoveryTile.tone(): CardTone = when (this) {
    RecoveryTile.BodyBattery -> SaltboardTheme.topics.of(Topic.Energy).block
    else -> SaltboardTheme.topics.neutral
}

/**
 * What a tile shows.
 *
 * @property unit after the [number]; for Body Battery the low that belongs to the high.
 * @property lines what the number is and what it means.
 * @property band the usual range behind the line; it is named in words, never by the band alone.
 */
private class RecoveryReading(
    val number: String,
    val unit: String?,
    val spokenNumber: String,
    val lines: List<String>,
    val values: List<Double?>,
    val band: ClosedFloatingPointRange<Double>?,
    /** The words about the usual wait for the 28 days before the period. */
    val usualPending: Boolean = false,
)

@Composable
private fun TileRowScope.RecoveryTileOf(
    tile: RecoveryTile,
    summary: TrendsSummary,
    clickable: Boolean,
) {
    val label = stringResource(tile.label)
    val open = LocalOpenMetric.current
    val onClick = open?.takeIf { clickable }?.let { { it(tile.metric) } }
    val failed = summary.failed.any(tile.input)
    val reading = if (failed) null else reading(tile, summary)
    if (reading == null) {
        val reason =
            if (failed) {
                stringResource(
                    R.string.trends_tile_failed,
                )
            } else {
                noReadingsText(summary.period)
            }
        MetricTile(
            topic = tile.topic,
            glyph = tile.glyph,
            label = label,
            value = stringResource(R.string.today_value_missing),
            unit = null,
            spoken = spokenParts(label, reason),
            onClick = onClick,
            muted = true,
            tone = tile.tone(),
        ) { StatusLine(reason) }
        return
    }
    val unitBelow = reading.unit?.takeIf { oneItemPerLine }
    val range = rangeText(tile, reading.values)
    MetricTile(
        topic = tile.topic,
        glyph = tile.glyph,
        label = label,
        value = reading.number,
        unit = reading.unit.takeIf { unitBelow == null },
        spoken = spokenReading(tile, label, reading, range, summary),
        onClick = onClick,
        tone = tile.tone(),
        footer = { RecoveryLine(tile, reading, range) },
    ) {
        (listOfNotNull(unitBelow) + reading.lines).forEach { StatusLine(it) }
        if (reading.usualPending) {
            // Keeps the place of the words about the usual; TalkBack never reads it.
            StatusLine(
                stringResource(R.string.today_vitals_about_usual),
                Modifier.alpha(0f).clearAndSetSemantics {},
            )
        }
    }
}

/** The number, its course with the lowest and highest value, and the usual range, for TalkBack. */
@Composable
private fun spokenReading(
    tile: RecoveryTile,
    label: String,
    reading: RecoveryReading,
    range: String?,
    summary: TrendsSummary,
): String {
    val name =
        if (tile == RecoveryTile.RestingHr) stringResource(R.string.fitness_factor_rhr) else label
    val days = spokenHighLow(summary.days, reading.values) { Format.integer(it) } ?: range
    val text = spokenList(listOf(name, reading.spokenNumber) + reading.lines + listOfNotNull(days))
    val band = reading.band ?: return text
    return describeUsualRange(text, Format.integer(band.start), Format.integer(band.endInclusive))
}

@Composable
private fun reading(tile: RecoveryTile, summary: TrendsSummary): RecoveryReading? = when (tile) {
    RecoveryTile.RestingHr -> dailyReading(
        summary.restingHr,
        tile.metric,
        unit = stringResource(R.string.unit_bpm),
        spoken = { spokenBpm(MetricChange.whole(it).toInt()) },
    )

    RecoveryTile.Stress -> dailyReading(summary.stress, tile.metric, unit = null) {
        Format.integer(it)
    }

    RecoveryTile.Hrv -> hrvReading(summary.hrv)

    RecoveryTile.BodyBattery -> bodyBatteryReading(summary.bodyBattery)
}

@Composable
private fun dailyReading(
    series: MeanSeries,
    metric: DetailMetric,
    unit: String?,
    spoken: @Composable (Double) -> String,
): RecoveryReading? {
    val headline = series.headline ?: return null
    return RecoveryReading(
        number = Format.integer(headline.value),
        unit = unit,
        spokenNumber = spoken(headline.value),
        lines = listOfNotNull(averageText(headline), usualText(series.againstUsual)),
        values = series.perDay,
        band = UsualBand.around(series.usual, metric.threshold),
        usualPending = series.usualPending,
    )
}

/** "average of 3 days", or "today so far" before the first completed day. */
@Composable
private fun averageText(headline: Headline): String = if (headline.soFar) {
    stringResource(R.string.trends_today_so_far)
} else {
    pluralStringResource(R.plurals.me_average_days, headline.days, Format.integer(headline.days))
}

/** "about usual", "higher than usual"; null while the usual is not known. */
@Composable
private fun usualText(direction: Direction?): String? = when (direction) {
    null -> null
    Direction.Same -> stringResource(R.string.today_vitals_about_usual)
    Direction.Up -> stringResource(R.string.trends_higher_than_usual)
    Direction.Down -> stringResource(R.string.trends_lower_than_usual)
}

/**
 * Garmin's 7-day average with its word, which belongs to that average; without one the average of
 * the nights. Without a status Garmin is still learning the person's usual.
 */
@Composable
private fun hrvReading(hrv: HrvStats): RecoveryReading? {
    val value = hrv.weeklyAverage?.toDouble() ?: hrv.mean ?: return null
    val nights = hrv.perNight.count { it != null }
    val number = Format.integer(value)
    val status = when {
        hrv.weeklyAverage == null -> null
        hrv.status == null -> stringResource(R.string.today_vitals_hrv_learning)
        else -> hrvStatusWord(hrv.status)
    }
    return RecoveryReading(
        number = number,
        unit = stringResource(R.string.unit_ms),
        spokenNumber = spokenWhole(R.plurals.unit_spoken_ms, number),
        lines = listOfNotNull(
            if (hrv.weeklyAverage != null) {
                stringResource(R.string.trends_hrv_weekly_avg, GuideNumbers.hrvAverageDays())
            } else {
                pluralStringResource(R.plurals.me_average_nights, nights, Format.integer(nights))
            },
            status,
        ),
        values = hrv.perNight,
        band = hrv.balanced,
    )
}

/** The average high with the average low behind it; the high is what is compared with the usual. */
@Composable
private fun bodyBatteryReading(battery: BodyBatteryStats): RecoveryReading? {
    val high = battery.high.headline ?: return null
    val low = battery.low ?: return null
    val unit = stringResource(R.string.trends_bb_to, Format.integer(low.value))
    val number = Format.integer(high.value)
    return RecoveryReading(
        number = number,
        unit = unit,
        spokenNumber = "$number $unit",
        lines = listOfNotNull(
            if (high.soFar) {
                stringResource(R.string.trends_today_so_far)
            } else {
                stringResource(R.string.trends_bb_high_low)
            },
            usualText(battery.high.againstUsual),
        ),
        values = battery.high.perDay,
        band = UsualBand.around(battery.high.usual, DetailMetric.BodyBattery.threshold),
        usualPending = battery.high.usualPending,
    )
}

/** "high 55 · low 52" under the line, for Body Battery "daily high 73 to 85"; null for one day. */
@Composable
private fun rangeText(tile: RecoveryTile, values: List<Double?>): String? {
    val known = values.filterNotNull().takeIf { it.size > 1 } ?: return null
    val low = Format.integer(known.min())
    val high = Format.integer(known.max())
    return if (tile == RecoveryTile.BodyBattery) {
        stringResource(R.string.trends_bb_highs, low, high)
    } else {
        stringResource(R.string.today_bb_high_low, high, low)
    }
}

/** The line of the days over the usual range, with its lowest and highest value named under it. */
@Composable
private fun RecoveryLine(tile: RecoveryTile, reading: RecoveryReading, range: String?) {
    val tone = tile.tone()
    val accent = SaltboardTheme.topics.of(tile.topic).accent
    Column(
        Modifier.padding(horizontal = SaltboardSpacing.s).padding(bottom = SaltboardSpacing.s),
    ) {
        SmallLine(
            reading.values,
            minRange = 2 * tile.metric.threshold,
            color = accent,
            dot = tone.content,
            modifier = Modifier.padding(vertical = SaltboardSpacing.xxs).height(LINE_HEIGHT),
            band = reading.band,
            bandColor = lerp(tone.container, accent, BAND_STRENGTH),
        )
        if (range != null) {
            WholeWordsText(
                range,
                MaterialTheme.typography.labelMedium.tabularNumbers(),
                color = tone.secondaryContent,
            )
        }
    }
}

private val LINE_HEIGHT = 36.dp

/** How far the usual range goes from the card's colour to the accent. */
private const val BAND_STRENGTH = 0.2f
