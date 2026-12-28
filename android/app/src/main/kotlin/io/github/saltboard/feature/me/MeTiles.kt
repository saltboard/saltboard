// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.me

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.metric.FitnessAgeTile
import io.github.saltboard.core.metric.UsualBand
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.DateSkeleton
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalAppClock
import io.github.saltboard.core.ui.Section
import io.github.saltboard.core.ui.art.MetricGlyph
import io.github.saltboard.core.ui.chart.PlotSpan
import io.github.saltboard.core.ui.chart.SmallBars
import io.github.saltboard.core.ui.chart.SmallLine
import io.github.saltboard.core.ui.components.AutoSizeNumber
import io.github.saltboard.core.ui.components.CardSkeleton
import io.github.saltboard.core.ui.components.FailedCard
import io.github.saltboard.core.ui.components.MetricTile
import io.github.saltboard.core.ui.components.MetricTilePair
import io.github.saltboard.core.ui.components.StatusLine
import io.github.saltboard.core.ui.components.TileRowScope
import io.github.saltboard.core.ui.components.TopicTile
import io.github.saltboard.core.ui.components.durationText
import io.github.saltboard.core.ui.components.fitnessAgeDateLine
import io.github.saltboard.core.ui.components.fitnessAgeLines
import io.github.saltboard.core.ui.components.fitnessAgeSpoken
import io.github.saltboard.core.ui.components.moving
import io.github.saltboard.core.ui.formatValue
import io.github.saltboard.core.ui.loadingText
import io.github.saltboard.core.ui.spokenDuration
import io.github.saltboard.core.ui.spokenList
import io.github.saltboard.core.ui.spokenMetricValue
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.Topic
import io.github.saltboard.core.ui.theme.metricNumber
import io.github.saltboard.core.ui.theme.tabularNumbers
import java.time.LocalDate
import kotlin.math.abs

/*
 * The tiles under the strong card of Me (docs/ux-me.md section 4): fitness age and resting heart
 * rate, or resting heart rate and sleep in the first weeks.
 */

private enum class MeTile(val metric: DetailMetric) {
    FitnessAge(DetailMetric.FitnessAge),
    RestingHr(DetailMetric.HeartRate),
    Sleep(DetailMetric.Sleep),
}

/** The tiles that have or wait for a value, two in a row; one that failed has a row of its own. */
internal fun LazyListScope.tiles(model: MeModel, actions: MeActions) {
    val sections = mapOf(
        MeTile.FitnessAge to model.fitnessAge,
        MeTile.RestingHr to model.restingHr,
        MeTile.Sleep to model.sleep,
    )
    val drawn = sections.filterValues { it is Section.Shown || it is Section.Loading }.keys.toList()
    drawn.chunked(2).forEachIndexed { row, pair ->
        item(key = "tiles-$row") {
            val labels = pair.map { tileLabel(it) }
            MetricTilePair(labels, Modifier.moving(this)) {
                pair.forEach { MeTileOf(it, model, actions.open) }
            }
        }
    }
    sections.filterValues { it is Section.Failed }.keys.forEach { tile ->
        item(key = "failed-${tile.name}") {
            Box(Modifier.moving(this)) { FailedCard(tileLabel(tile), actions.refresh) }
        }
    }
}

@Composable
private fun tileLabel(tile: MeTile): String = stringResource(
    when (tile) {
        MeTile.FitnessAge -> R.string.fitness_age
        MeTile.RestingHr -> R.string.today_vitals_rhr
        MeTile.Sleep -> R.string.today_sleep_title
    },
)

/** [tile] with its value, or its skeleton in the size of a usual one. */
@Composable
private fun TileRowScope.MeTileOf(
    tile: MeTile,
    model: MeModel,
    onOpen: (DetailMetric, DetailRange) -> Unit,
) {
    val open = { onOpen(tile.metric, tile.metric.defaultRange) }
    val days = DateRange.lastDays(LocalAppClock.current.today(), MeModelBuilder.DAYS)
    fun usual(value: Double) = DailyAverage(value, days, List(days.dayCount) { value })
    when (tile) {
        MeTile.FitnessAge -> ValueOrSkeleton(
            tile,
            model.fitnessAge.valueOrNull,
            FitnessAgeTile(age = 40.0, actualAge = 40, achievable = 40.0),
            open,
        ) { age, click -> FitnessAgeTileCard(age, click) }

        MeTile.RestingHr ->
            ValueOrSkeleton(tile, model.restingHr.valueOrNull, usual(50.0), open) { hr, click ->
                RestingHrTile(hr, click)
            }

        MeTile.Sleep -> ValueOrSkeleton(
            tile,
            model.sleep.valueOrNull,
            usual(USUAL_SLEEP_SECONDS),
            open,
        ) { sleep, click -> SleepTile(sleep, click) }
    }
}

/** The [card] of [value], or while there is none its skeleton with the size of [usual]. */
@Composable
private fun <T : Any> TileRowScope.ValueOrSkeleton(
    tile: MeTile,
    value: T?,
    usual: T,
    onOpen: () -> Unit,
    card: @Composable TileRowScope.(T, (() -> Unit)?) -> Unit,
) {
    if (value != null) {
        card(value, onOpen)
        return
    }
    val tone = when (tile) {
        MeTile.FitnessAge -> SaltboardTheme.topics.of(Topic.Fitness).block
        MeTile.RestingHr -> SaltboardTheme.topics.neutral
        MeTile.Sleep -> SaltboardTheme.topics.of(Topic.Sleep).block
    }
    CardSkeleton(loadingText(tileLabel(tile)), tone) { card(usual, null) }
}

/**
 * Garmin's fitness age with the achievable and the actual age on one scale: where it lies between
 * the two is a fact, not a grade. One of an earlier day is muted and dated.
 */
@Composable
private fun TileRowScope.FitnessAgeTileCard(tile: FitnessAgeTile, onOpen: (() -> Unit)?) {
    MetricTile(
        topic = Topic.Fitness,
        glyph = MetricGlyph.FitnessAge,
        label = tileLabel(MeTile.FitnessAge),
        value = formatValue(DetailMetric.FitnessAge, tile.age),
        unit = stringResource(R.string.fitness_unit_years),
        spoken = fitnessAgeSpoken(tile),
        onClick = onOpen,
        muted = tile.from != null,
        tone = SaltboardTheme.topics.of(Topic.Fitness).block,
    ) {
        AgeScale(tile)
        fitnessAgeLines(tile).forEach { StatusLine(it) }
        tile.from?.let { StatusLine(fitnessAgeDateLine(it, DateSkeleton.DAY_MONTH)) }
    }
}

/**
 * The three ages on one line, younger at the start: a ring for the achievable, a large dot for the
 * fitness age, a dark dot for the actual one. Nothing without both ends.
 */
@Composable
private fun AgeScale(tile: FitnessAgeTile) {
    val actual = tile.actualAge?.toDouble() ?: return
    val achievable = tile.achievable ?: return
    val fitness = SaltboardTheme.topics.of(Topic.Fitness)
    val card = fitness.block
    val track = lerp(card.container, fitness.accent, SCALE_TRACK_STRENGTH)
    val ages = listOf(actual, achievable, tile.age)
    val low = ages.min() - 1
    val range = ages.max() + 1 - low
    Canvas(
        Modifier.fillMaxWidth().padding(vertical = SaltboardSpacing.xs).height(SCALE_HEIGHT),
    ) {
        val large = SCALE_HEIGHT.toPx() / 2
        val span = PlotSpan(large, size.width - large, layoutDirection == LayoutDirection.Rtl)
        fun at(age: Double) = Offset(span.xAt(((age - low) / range).toFloat()), size.height / 2)
        val thick = 6.dp.toPx()
        drawLine(track, at(low), at(low + range), strokeWidth = thick, cap = StrokeCap.Round)
        // The small marks lie on the large one, so ages that are close all stay visible.
        drawCircle(fitness.accent, large, at(tile.age))
        val ring = 4.dp.toPx()
        drawCircle(card.container, ring, at(achievable))
        drawCircle(fitness.accent, ring, at(achievable), style = Stroke(2.dp.toPx()))
        val covered = abs(at(actual).x - at(achievable).x) < ring
        drawCircle(card.content, if (covered) ring / 2 else ring, at(actual))
    }
}

/**
 * The mean resting heart rate of the last full days with its course, whose first and last day are
 * written under it with their values.
 */
@Composable
private fun TileRowScope.RestingHrTile(average: DailyAverage, onOpen: (() -> Unit)?) {
    val days = pluralStringResource(
        R.plurals.me_average_days,
        average.count,
        Format.integer(average.count),
    )
    fun end(point: Pair<LocalDate, Double>, skeleton: String) =
        Format.integer(point.second) to Format.date(point.first, skeleton)
    val (firstBpm, firstDay) = end(average.first, DateSkeleton.DAY_MONTH_LONG)
    val (lastBpm, lastDay) = end(average.last, DateSkeleton.DAY_MONTH_LONG)
    val course = stringResource(R.string.me_course, firstBpm, firstDay, lastBpm, lastDay)
        .takeIf { average.count > 1 }
    val neutral = SaltboardTheme.topics.neutral
    MetricTile(
        topic = Topic.Heart,
        glyph = MetricGlyph.HeartRate,
        label = tileLabel(MeTile.RestingHr),
        value = Format.integer(average.mean),
        unit = stringResource(R.string.unit_bpm),
        spoken = spokenList(
            listOfNotNull(
                stringResource(R.string.fitness_factor_rhr),
                spokenMetricValue(DetailMetric.HeartRate, average.mean),
                days,
                course,
            ),
        ),
        onClick = onOpen,
        footer = if (course == null) {
            null
        } else {
            {
                Column(
                    Modifier.padding(horizontal = sidePadding)
                        .padding(bottom = SaltboardSpacing.s),
                ) {
                    SmallLine(
                        average.values,
                        minRange = 2 * UsualBand.RESTING_HR_BPM,
                        color = SaltboardTheme.topics.of(Topic.Heart).accent,
                        dot = neutral.content,
                        modifier = Modifier
                            .padding(vertical = SaltboardSpacing.xxs)
                            .height(SMALL_CHART_HEIGHT),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs)) {
                        listOf(average.first to TextAlign.Start, average.last to TextAlign.End)
                            .forEach { (point, align) ->
                                val (bpm, day) = end(point, DateSkeleton.DAY_MONTH)
                                Text(
                                    "$bpm\n$day",
                                    style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                                    color = neutral.secondaryContent,
                                    textAlign = align,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                    }
                }
            }
        },
    ) {
        StatusLine(days)
    }
}

/** The mean sleep of the last nights, with a bar for each. */
@Composable
private fun TileRowScope.SleepTile(average: DailyAverage, onOpen: (() -> Unit)?) {
    val sleep = SaltboardTheme.topics.of(Topic.Sleep)
    val label = tileLabel(MeTile.Sleep)
    val nights = pluralStringResource(
        R.plurals.me_average_nights,
        average.count,
        Format.integer(average.count),
    )
    TopicTile(
        topic = Topic.Sleep,
        glyph = MetricGlyph.Sleep,
        label = label,
        spoken = spokenList(listOf(label, spokenDuration(average.mean), nights)),
        onClick = onOpen,
        tone = sleep.block,
        footer = {
            SmallBars(
                average.values,
                sleep.accent,
                Modifier
                    .padding(horizontal = sidePadding)
                    .padding(top = SaltboardSpacing.xxs, bottom = SaltboardSpacing.s)
                    .height(SMALL_CHART_HEIGHT),
            )
        },
    ) {
        val style = MaterialTheme.typography.displaySmall.metricNumber()
        AutoSizeNumber(
            durationText(average.mean, style, MaterialTheme.typography.bodyLarge),
            style = style.copy(color = sleep.block.content),
        )
        StatusLine(nights)
    }
}

/** "average of 14 full days". */
@Composable
internal fun averageOfFullDays(count: Int): String =
    pluralStringResource(R.plurals.me_average_full_days, count, Format.integer(count))

/** The night of a loading tile, for its size alone. */
private const val USUAL_SLEEP_SECONDS = 7.2 * 3_600

/** How far the scale of the ages goes from the card's colour to the accent. */
private const val SCALE_TRACK_STRENGTH = 0.3f

private val SCALE_HEIGHT = 14.dp
private val SMALL_CHART_HEIGHT = 36.dp
