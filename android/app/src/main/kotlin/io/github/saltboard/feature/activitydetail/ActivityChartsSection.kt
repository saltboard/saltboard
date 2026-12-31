// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.ui.Bidi
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalUnitSystem
import io.github.saltboard.core.ui.besideUnit
import io.github.saltboard.core.ui.chart.ChartLabel
import io.github.saltboard.core.ui.chart.SaltboardColumnChart
import io.github.saltboard.core.ui.chart.SaltboardLineChart
import io.github.saltboard.core.ui.chart.chartAxisNumber
import io.github.saltboard.core.ui.chart.niceTicks
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.readInWords
import io.github.saltboard.core.ui.session.pagePart
import io.github.saltboard.core.ui.spokenBpm
import io.github.saltboard.core.ui.spokenLabel
import io.github.saltboard.core.ui.spokenNoMinutes
import io.github.saltboard.core.ui.spokenSentences
import io.github.saltboard.core.ui.spokenValue
import io.github.saltboard.core.ui.spokenWhole
import io.github.saltboard.core.ui.theme.SaltboardSizes
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.core.ui.unbroken
import io.github.saltboard.core.ui.withSentence
import io.github.saltboard.data.model.HrZoneSource
import kotlin.math.ceil
import kotlin.math.roundToInt

/*
 * Activity charts and time in heart-rate zones from the FIT file (docs/ux-activity-extras.md 5):
 * the open charts first, then the zones, then the folded charts. Every chart goes through
 * core/ui/chart; the models are built in ActivityChartsModel.kt.
 */

/** Lap shading on the charts: the activity color at 8 %, lighter than the wakesurf run bands. */
private const val LAP_BAND_ALPHA = 0.08f

/** Zone bars from zone 1 to 5: the activity color, stronger with the zone (an ordered ramp). */
private val ZONE_ALPHAS = listOf(0.35f, 0.5f, 0.65f, 0.82f, 1f)

private const val SECONDS_PER_MINUTE = 60.0

/**
 * The FIT charts and the zones card of one scope. [waterHrNote] = the wrist-HR-in-water caveat
 * goes on the zones card.
 */
@Composable
internal fun ActivityChartsSection(charts: ActivityChartsUi, color: Color, waterHrNote: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.cardGap)) {
        val (open, folded) = charts.charts.partition { it.expanded }
        open.forEach { ActivityChartCard(it, charts, color) }
        charts.zones?.let { HrZonesCard(it, color, waterHrNote) }
        folded.forEach { ActivityChartCard(it, charts, color) }
        if (charts.elevationHidden) {
            Text(
                stringResource(R.string.act_chart_elevation_hidden),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = SaltboardSpacing.xs),
            )
        }
    }
}

/** Title of [metric]'s chart. */
@Composable
private fun chartTitle(metric: ChartMetric): String = stringResource(
    when (metric) {
        ChartMetric.Pace -> R.string.act_chart_pace
        ChartMetric.Speed -> R.string.act_chart_speed
        ChartMetric.Elevation -> R.string.act_chart_elevation
        ChartMetric.HeartRate -> R.string.act_chart_heart_rate
        ChartMetric.Cadence -> R.string.act_chart_cadence
    },
)

/** The unit symbol drawn after values of [metric] ("/km", "km/h", "m", "bpm", "spm"). */
@Composable
private fun unitSymbol(metric: ChartMetric, footCadence: Boolean): String {
    val units = LocalUnitSystem.current
    return when (metric) {
        ChartMetric.Pace -> units.paceUnit.symbol

        ChartMetric.Speed -> units.speedUnit.symbol

        ChartMetric.Elevation -> units.shortUnit.symbol

        ChartMetric.HeartRate -> stringResource(R.string.unit_bpm)

        ChartMetric.Cadence -> stringResource(
            if (footCadence) R.string.unit_spm else R.string.unit_rpm,
        )
    }
}

/** A value of [metric] as text, without unit: `5:32` (pace), `27.4`, `312`, `158`. */
private fun valueText(metric: ChartMetric, value: Double): String = when (metric) {
    ChartMetric.Pace -> ActivityFormat.minutesSeconds(value * 60)
    ChartMetric.Speed -> Format.decimal(value)
    else -> Format.integer(value)
}

/** A value with its unit for screen readers ("5:32 per kilometer", "158 beats per minute"). */
@Composable
private fun spokenChartValue(
    metric: ChartMetric,
    value: Double,
    symbol: String,
    footCadence: Boolean,
): String {
    val number = valueText(metric, value)
    return when (metric) {
        ChartMetric.HeartRate -> spokenBpm(value)

        ChartMetric.Cadence -> spokenWhole(
            if (footCadence) R.plurals.unit_spoken_steps_per_minute else R.plurals.unit_spoken_rpm,
            number,
        )

        else -> spokenValue(number, symbol)
    }
}

/**
 * One chart card: a header row (title, the avg/low/high line and a chevron) that folds the chart
 * away or opens it, and the line chart with lap shading. The open state survives rotation.
 */
@Composable
private fun ActivityChartCard(chart: ActivityChart, charts: ActivityChartsUi, color: Color) {
    val metric = chart.metric
    val footCadence = charts.footCadence
    val symbol = unitSymbol(metric, footCadence)
    var expanded by rememberSaveable(metric) { mutableStateOf(chart.expanded) }
    val title = chartTitle(metric)
    val pace = metric == ChartMetric.Pace
    val summary = stringResource(
        if (pace) R.string.act_chart_summary_pace else R.string.act_chart_summary,
        unbroken("${valueText(metric, chart.avg)} $symbol"),
        valueText(metric, chart.min),
        valueText(metric, chart.max),
    )
    val over = if (charts.axis == ChartXAxis.Distance) {
        R.string.act_chart_over_distance
    } else {
        R.string.act_chart_over_time
    }
    val spoken = stringResource(
        if (pace) R.string.act_chart_description_pace else R.string.act_chart_description,
        title,
        stringResource(over),
        spokenChartValue(metric, chart.avg, symbol, footCadence),
        spokenChartValue(metric, chart.min, symbol, footCadence),
        spokenChartValue(metric, chart.max, symbol, footCadence),
    )
    val lapsSpoken = stringResource(R.string.act_chart_laps_description)
    val description = spoken.withSentence(lapsSpoken.takeIf { charts.lapBands.isNotEmpty() })
    val motion = MaterialTheme.motionScheme
    val toggleLabel =
        stringResource(if (expanded) R.string.act_chart_collapse else R.string.act_chart_expand)
    val stateText =
        stringResource(if (expanded) R.string.act_chart_expanded else R.string.act_chart_collapsed)
    val toggle = { expanded = !expanded }
    SaltboardCard {
        Column(Modifier.padding(vertical = SaltboardSpacing.xs)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clickable(onClickLabel = toggleLabel, role = Role.Button, onClick = toggle)
                    .padding(
                        horizontal = SaltboardSpacing.cardPadding,
                        vertical = SaltboardSpacing.xs,
                    )
                    .semantics(mergeDescendants = true) { stateDescription = stateText },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Folded, the header says what the chart would; open, the chart says it itself.
                val header = if (expanded) title else spoken
                Column(
                    Modifier.weight(1f).clearAndSetSemantics { contentDescription = header },
                ) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        summary,
                        style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp),
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter =
                    fadeIn(motion.defaultEffectsSpec()) +
                        expandVertically(motion.defaultSpatialSpec()),
                exit =
                    fadeOut(motion.defaultEffectsSpec()) +
                        shrinkVertically(motion.defaultSpatialSpec()),
            ) {
                Column(
                    Modifier
                        .padding(horizontal = SaltboardSpacing.cardPadding)
                        .padding(bottom = SaltboardSpacing.s),
                    verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
                ) {
                    LineFor(chart, charts, color, symbol, description)
                    if (charts.lapBands.isNotEmpty()) {
                        Text(
                            stringResource(R.string.act_chart_laps_legend),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LineFor(
    chart: ActivityChart,
    charts: ActivityChartsUi,
    color: Color,
    symbol: String,
    description: String,
) {
    val units = LocalUnitSystem.current
    val distance = charts.axis == ChartXAxis.Distance
    val xLabels = if (distance) {
        val unit = units.distanceUnit.symbol
        remember(charts.xMax, unit) { xAxisLabels(charts.xMax, unit) }
    } else {
        timeAxisLabels(charts.xMax)
    }
    val metric = chart.metric
    val x = chart.series.x
    val y = chart.series.y
    SaltboardLineChart(
        x = x,
        y = y,
        height = SaltboardSizes.chartOnDetail,
        color = color,
        areaFill = metric == ChartMetric.HeartRate || metric == ChartMetric.Elevation,
        xRange = 0.0..charts.xMax.coerceAtLeast(x.lastOrNull() ?: 0.0),
        xLabels = xLabels,
        yFormatter = { valueText(metric, it) },
        unit = symbol,
        gapThreshold = chart.gapThreshold,
        tooltip = { i ->
            val where = if (distance) {
                Bidi.inSentence("${Format.decimal(x[i], 2)} ${units.distanceUnit.symbol}")
            } else {
                Format.clock(x[i] * 60)
            }
            "$where · ${Bidi.inSentence("${valueText(metric, y[i])} $symbol")}"
        },
        contentDescription = description,
        xBands = charts.lapBands,
        xBandColor = color.copy(alpha = LAP_BAND_ALPHA),
        yTicks = chart.yTicks,
        invertY = chart.invertY,
    )
}

/**
 * The labels of a time axis of [minutes] ([xAxisLabels]); in hours from [HOURS_FROM_MINUTES] on.
 */
@Composable
internal fun timeAxisLabels(minutes: Double): List<ChartLabel> {
    val inHours = minutes >= HOURS_FROM_MINUTES
    val unit = stringResource(if (inHours) R.string.unit_h else R.string.act_chart_time_axis)
    return remember(minutes, unit) {
        if (inHours) hourLabels(minutes, unit) else xAxisLabels(minutes, unit)
    }
}

/** Three to five labels at whole hours of an axis in minutes: 0, 2, 4, 6 h and never 2.5 h. */
private fun hourLabels(minutes: Double, unit: String): List<ChartLabel> {
    val hours = minutes / MINUTES_PER_HOUR
    val step = HOUR_STEPS.firstOrNull { hours / it <= MAX_HOUR_STEPS }
        ?: (HOUR_STEPS.last() * ceil(hours / (HOUR_STEPS.last() * MAX_HOUR_STEPS)).toInt())
    val count = (hours / step).toInt()
    return (0..count).map {
        val number = chartAxisNumber((it * step).toDouble())
        val label = if (it == count) besideUnit(number, unit) else number
        ChartLabel(it * step * MINUTES_PER_HOUR, label)
    }
}

/** Steps of an axis in hours that fit the day. */
private val HOUR_STEPS = listOf(1, 2, 3, 6, 12, 24)
private const val MAX_HOUR_STEPS = 4

private const val MINUTES_PER_HOUR = 60.0

/** Four hours: "1.6k min" says nothing, "24 h" does. */
private const val HOURS_FROM_MINUTES = 240.0

/** About 4 clean X labels from 0 to [xMax]; the last one carries the [unit] ("6 km", "40 min"). */
internal fun xAxisLabels(xMax: Double, unit: String): List<ChartLabel> {
    if (xMax <= 0.0) return emptyList()
    val ticks = niceTicks(0.0, xMax, count = 4, includeZero = true).filter { it <= xMax + 1e-9 }
    return ticks.mapIndexed { i, v ->
        val number = chartAxisNumber(v)
        ChartLabel(v, if (i == ticks.lastIndex && i > 0) besideUnit(number, unit) else number)
    }
}

/**
 * Time in heart-rate zones: a column per zone (minutes, an ordered ramp of the activity color),
 * then a row per zone with its bpm range, time and share, and where the zones come from.
 */
@Composable
private fun HrZonesCard(zones: HrZonesUi, color: Color, waterHrNote: Boolean) {
    val rows = zones.rows
    val top = rows.maxByOrNull { it.seconds } ?: return
    val labels = rows.map { stringResource(R.string.act_zone_short, it.zone) }
    val tooltips = rows.map {
        stringResource(
            R.string.act_zone_tooltip,
            it.zone,
            Format.clock(it.seconds),
            percent(it.fraction),
        )
    }
    val description =
        stringResource(R.string.act_zones_chart_description, top.zone, spokenMinutes(top.seconds))
    val maxBpm = zones.maxBpm?.let(Format::integer).orEmpty()
    val (source, spokenSource) = when (zones.source) {
        HrZoneSource.Watch -> stringResource(R.string.act_zones_source_watch).let { it to it }

        HrZoneSource.MaxHrDefault ->
            stringResource(R.string.act_zones_source_default, maxBpm) to
                spokenLabel(R.string.act_zones_source_default, maxBpm)
    }
    val notes = listOfNotNull(
        if (!zones.fromWatchTotals) stringResource(R.string.act_zones_counted) else null,
        if (waterHrNote) stringResource(R.string.act_water_hr_note) else null,
    )
    val shownNotes = (listOf(source) + notes).joinToString(" · ")
    SaltboardCard(Modifier.pagePart("zones")) {
        Column(
            Modifier.padding(SaltboardSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
        ) {
            Text(
                stringResource(R.string.act_zones_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                shownNotes,
                Modifier.readInWords(shownNotes, spokenSentences(listOf(spokenSource) + notes)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SaltboardColumnChart(
                values = rows.map { it.seconds / SECONDS_PER_MINUTE },
                labels = labels,
                color = color,
                barColors = ZONE_ALPHAS.map { color.copy(alpha = it) },
                unit = stringResource(R.string.act_chart_time_axis),
                tooltip = { i -> tooltips[i] },
                contentDescription = description,
            )
            rows.asReversed().forEach { ZoneRow(it) }
            if (zones.belowSeconds >= SECONDS_PER_MINUTE) {
                Text(
                    stringResource(
                        R.string.act_zones_below,
                        Format.clock(zones.belowSeconds),
                        Format.integer(1),
                    ),
                    style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** "Zone 4 · 152–167 bpm ····· 12:30 · 28 %", read as one sentence by TalkBack. */
@Composable
private fun ZoneRow(row: HrZoneRow) {
    val range = row.highBpm?.let { stringResource(R.string.act_zone_range, row.lowBpm, it) }
        ?: stringResource(R.string.act_zone_range_open, row.lowBpm)
    val spokenRange =
        row.highBpm?.let { stringResource(R.string.act_zone_range_spoken, row.lowBpm, it) }
            ?: stringResource(R.string.act_zone_range_open_spoken, spokenBpm(row.lowBpm))
    val spoken = stringResource(
        R.string.act_zone_row_spoken,
        row.zone,
        spokenRange,
        spokenMinutes(row.seconds),
        percent(row.fraction),
    )
    val style = MaterialTheme.typography.bodyMedium.tabularNumbers()
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 32.dp)
            .clearAndSetSemantics { contentDescription = spoken },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
    ) {
        Text(
            stringResource(R.string.act_zone_name, row.zone),
            style = style,
            modifier = Modifier.weight(0.9f),
        )
        Text(
            range,
            style = style,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1.4f),
        )
        Text(
            Format.clock(row.seconds),
            style = style,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.9f),
        )
        Text(
            stringResource(R.string.act_zone_percent, percent(row.fraction)),
            style = style,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.6f),
        )
    }
}

/** A share 0..1 as a whole percent. */
private fun percent(fraction: Double): Int = (fraction * 100).roundToInt()

/**
 * "12 minutes", rounded to whole minutes; "under a minute" or "no time" when that is 0
 * ([spokenNoMinutes]).
 */
@Composable
internal fun spokenMinutes(seconds: Double): String {
    val minutes = (seconds / SECONDS_PER_MINUTE).roundToInt()
    return if (minutes == 0) {
        spokenNoMinutes(seconds)
    } else {
        pluralStringResource(R.plurals.unit_spoken_minutes, minutes, minutes)
    }
}
