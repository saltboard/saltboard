// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.joined

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.chart.ChartLabel
import io.github.saltboard.core.ui.chart.ChartPart
import io.github.saltboard.core.ui.chart.PartsLineChart
import io.github.saltboard.core.ui.components.ChartSkeleton
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.components.saltboardButtonShapes
import io.github.saltboard.core.ui.is24HourClock
import io.github.saltboard.core.ui.map.TrackMap
import io.github.saltboard.core.ui.map.TrackMapDefaults
import io.github.saltboard.core.ui.map.TrackPart
import io.github.saltboard.core.ui.session.PartLabel
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.data.repository.PartState
import java.time.LocalTime

/** Height of the map card. */
private val MAP_HEIGHT = 260.dp

/**
 * Every part's track on one map ([TrackMap] with parts), the others muted while the part at
 * [selected] is chosen; under it the parts without GPS by name. Keeps its place while the tracks
 * load; nothing without GPS.
 */
@Composable
internal fun MapCard(ui: JoinedUi, selected: Int?) {
    if (!ui.hasTrack && !ui.trackPending) return
    val colors = SaltboardTheme.parts
    val parts = remember(ui.parts, colors) {
        ui.parts.mapIndexed { i, part -> TrackPart(i, part.points, colors.of(i)) }
    }
    val drawn = parts.count { it.hasLine }
    val label = when {
        !ui.hasTrack -> stringResource(R.string.act_loading_map)

        selected != null && parts[selected].hasLine ->
            stringResource(R.string.joined_map_part, Format.integer(selected + 1))

        else -> pluralStringResource(
            R.plurals.joined_map_description,
            drawn,
            Format.integer(drawn),
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs)) {
        val frame = Modifier
            .fillMaxWidth()
            .height(MAP_HEIGHT)
            .clip(MaterialTheme.shapes.large)
            .semantics { contentDescription = label }
        if (ui.hasTrack) {
            TrackMap(
                track = emptyList(),
                lineColor = colors.of(0),
                modifier = frame,
                cameraPadding = TrackMapDefaults.cameraPadding(),
                parts = parts,
                selectedPart = selected,
            )
        } else {
            Box(frame.background(MaterialTheme.colorScheme.surfaceContainerHigh))
        }
        ui.parts.forEachIndexed { i, part ->
            if (part.state == PartState.Ready && !parts[i].hasLine) {
                Text(
                    stringResource(R.string.joined_part_no_gps, Format.integer(i + 1)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * The heart rate over the clock time, one line per part and a gap for each break; the parts other
 * than [selected] are muted. Nothing when no part has a heart rate.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HeartRateCard(ui: JoinedUi, selected: Int?) {
    val chart = remember(ui.parts) { joinedHeartRate(ui.parts) }
    if (chart == null && ui.parts.none { it.state == PartState.Loading }) return
    SaltboardCard {
        Column(
            Modifier.padding(SaltboardSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
        ) {
            Text(
                stringResource(R.string.act_chart_heart_rate),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            if (ActivityGroup.fromTypeKey(ui.typeKey) == ActivityGroup.WaterSports) {
                Text(
                    stringResource(R.string.act_water_hr_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = SaltboardTheme.topics.neutral.secondaryContent,
                )
            }
            // The chart's own description says how many parts there are.
            FlowRow(
                Modifier.clearAndSetSemantics {},
                horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.m),
            ) {
                ui.parts.indices.forEach { PartLabel(it) }
            }
            if (chart == null) ChartSkeleton() else HeartRateChart(ui, chart, selected)
        }
    }
}

@Composable
private fun HeartRateChart(ui: JoinedUi, chart: JoinedHeartRate, selected: Int?) {
    val is24Hour = is24HourClock()
    val colors = SaltboardTheme.parts
    val muted = MaterialTheme.colorScheme.outline
    val pause = stringResource(R.string.joined_break)
    fun time(part: ChartPart, x: Double): LocalTime? = ui.parts[part.index].start
        ?.plusSeconds(((x - part.range.start) * SECONDS_PER_MINUTE).toLong())?.toLocalTime()
    val labels = chart.parts.flatMap { part ->
        listOf(part.range.start, part.range.endInclusive).mapNotNull { x ->
            time(part, x)?.let { ChartLabel(x, Format.timeOfDay(it, is24Hour)) }
        }
    }
    val drawn = chart.parts.filter { it.y.isNotEmpty() }
    val all = drawn.flatMap { it.y }
    val description = pluralStringResource(
        R.plurals.joined_hr_description,
        drawn.size,
        Format.integer(drawn.size),
        Format.integer(ui.totals.averageHr ?: all.average()),
        Format.integer(maxOf(ui.totals.maxHr ?: 0.0, all.maxOrNull() ?: 0.0)),
    )
    PartsLineChart(
        parts = chart.parts,
        pauses = chart.pauses,
        length = chart.length,
        color = { if (selected == null || selected == it) colors.of(it) else muted },
        xLabels = labels,
        pauseLabel = { "$pause\n${clock(it.seconds)}" },
        tooltip = { part, point ->
            listOfNotNull(
                time(part, part.x[point])?.let { Format.timeOfDay(it, is24Hour) },
                Format.bpm(part.y[point]),
            ).joinToString(" · ")
        },
        contentDescription = description,
    )
}

private const val SECONDS_PER_MINUTE = 60

/** Names the part at [index] that could not be loaded, with Retry. */
@Composable
internal fun MissingPartCard(index: Int, onRetry: () -> Unit) {
    SaltboardCard {
        Column(Modifier.padding(SaltboardSpacing.cardPadding)) {
            Text(
                stringResource(R.string.joined_part_missing, Format.integer(index + 1)),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            TextButton(onClick = onRetry, shapes = saltboardButtonShapes()) {
                Text(stringResource(R.string.action_retry))
            }
        }
    }
}
