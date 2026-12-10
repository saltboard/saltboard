// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.snapshot

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.metric.CompositionChange
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.MassDirection
import io.github.saltboard.core.time.SnapshotWindow
import io.github.saltboard.core.ui.CompactLayout
import io.github.saltboard.core.ui.DateSkeleton
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalUnitSystem
import io.github.saltboard.core.ui.Measure
import io.github.saltboard.core.ui.chart.SparkPoint
import io.github.saltboard.core.ui.chart.Sparkline
import io.github.saltboard.core.ui.components.AddWeighInHint
import io.github.saltboard.core.ui.components.AutoSizeNumber
import io.github.saltboard.core.ui.components.FailedCard
import io.github.saltboard.core.ui.components.HrvStatus
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.components.TrendChevron
import io.github.saltboard.core.ui.components.numberWithUnit
import io.github.saltboard.core.ui.components.viewTrendClickable
import io.github.saltboard.core.ui.currentFontScale
import io.github.saltboard.core.ui.is24HourClock
import io.github.saltboard.core.ui.spokenMeasure
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.metricNumber
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.core.ui.vibe.MetricGlyph
import io.github.saltboard.core.ui.vibe.MetricIcon
import io.github.saltboard.core.ui.windowWidthDp
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.repository.WeighInSearch
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * The Snapshot cards (docs/ux-snapshot-tab.md §1.2): Fitness, Sleep, Recovery, Weight.
 * Every tile is one merged TalkBack node made of its visible lines; sparklines are decorative.
 * Colour only on the arrow glyph, never on text or containers; weight never coloured.
 */

/** Font scale from which half tiles stack (§D.6.1). */
internal const val STACK_FONT_SCALE = 1.5f

/** How a direction is judged: the arrow's colour (health.md §6). */
internal enum class Tone { FAVOURABLE, ATTENTION, NEUTRAL }

/**
 * One text line of a tile, with an optional arrow ([direction]) coloured by [tone] or a decorative
 * 18 dp [icon] before it.
 */
internal data class TileLine(
    val text: String,
    val direction: DirectionKind? = null,
    val tone: Tone = Tone.NEUTRAL,
    val small: Boolean = false,
    val icon: ImageVector? = null,
)

/** Opens a metric's detail (1Y for Months, 90D for Weeks); null = tiles are not tappable. */
internal typealias OpenMetric = ((DetailMetric) -> Unit)?

/**
 * A Snapshot tile (§D.6.1 "trend tile"): glyph + title + chevron, the hero, up to a few lines,
 * a sparkline and its caption. [description] is the merged TalkBack text.
 */
@Composable
internal fun TrendTile(
    title: String,
    glyph: MetricGlyph,
    description: String,
    modifier: Modifier = Modifier,
    hero: (@Composable () -> Unit)? = null,
    lines: List<TileLine> = emptyList(),
    chart: (@Composable () -> Unit)? = null,
    caption: String? = null,
    onClick: (() -> Unit)? = null,
) {
    TileFrame(
        modifier.semantics(mergeDescendants = true) { contentDescription = description },
        onClick,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
        ) {
            Placeholder {
                MetricIcon(glyph, size = 18.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Placeholder(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (onClick != null) TrendChevron(16.dp)
        }
        hero?.invoke()
        lines.forEach { Line(it) }
        chart?.let { Placeholder(Modifier.fillMaxWidth()) { it() } }
        caption?.let {
            Placeholder {
                Text(
                    it,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** The frame of a tile: the container, the touch target and the spacing of its rows. */
@Composable
private fun TileFrame(
    modifier: Modifier,
    onClick: (() -> Unit)?,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .viewTrendClickable(MaterialTheme.shapes.medium, onClick)
            .heightIn(min = 48.dp)
            .padding(SaltboardSpacing.s),
        verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.numberToLabel),
        content = content,
    )
}

@Composable
private fun Line(line: TileLine) {
    val style = lineStyle(line)
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    Placeholder {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
        ) {
            line.direction?.let {
                val tint = toneColor(line.tone)
                Icon(arrowOf(it), null, tint = tint, modifier = Modifier.size(14.dp))
            }
            line.icon?.let { Icon(it, null, tint = ink, modifier = Modifier.size(18.dp)) }
            Text(line.text, style = style, color = ink)
        }
    }
}

/** The text style of a tile line: small lines (notes, the last estimate) are a size smaller. */
@Composable
private fun lineStyle(line: TileLine): TextStyle = if (line.small) {
    MaterialTheme.typography.labelSmall
} else {
    MaterialTheme.typography.labelMedium
}.tabularNumbers()

private fun arrowOf(kind: DirectionKind) = when (kind) {
    DirectionKind.UP -> Icons.Filled.ArrowUpward
    DirectionKind.DOWN -> Icons.Filled.ArrowDownward
    DirectionKind.SAME -> Icons.Filled.Remove
}

@Composable
private fun toneColor(tone: Tone): Color = when (tone) {
    Tone.FAVOURABLE -> SaltboardTheme.colors.trendGood
    Tone.ATTENTION -> SaltboardTheme.colors.trendWarn
    Tone.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
}

/** Tone of [kind] for a metric where up is good ([upIsGood]) or bad; SAME is neutral. */
internal fun toneOf(kind: DirectionKind, upIsGood: Boolean): Tone = when {
    kind == DirectionKind.SAME -> Tone.NEUTRAL
    (kind == DirectionKind.UP) == upIsGood -> Tone.FAVOURABLE
    else -> Tone.ATTENTION
}

/** Card frame: a title (heading) with an optional info button, then the tiles. */
@Composable
internal fun SnapshotCard(
    title: String,
    modifier: Modifier = Modifier,
    onInfo: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    SaltboardCard(modifier) {
        Column(
            Modifier.padding(SaltboardSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                if (onInfo != null) {
                    Placeholder {
                        IconButton(
                            onClick = onInfo,
                            enabled = !LocalSkeleton.current,
                            shapes = IconButtonDefaults.shapes(),
                        ) {
                            Icon(Icons.Outlined.Info, stringResource(R.string.snapshot_info))
                        }
                    }
                }
            }
            content()
        }
    }
}

/**
 * Two half tiles side by side, or stacked at a large font (earlier on a narrow phone,
 * [CompactLayout.stackTilePair]) or when one is missing (§D.6.1).
 */
@Composable
internal fun TileRow(
    first: (@Composable (Modifier) -> Unit)?,
    second: (@Composable (Modifier) -> Unit)?,
) {
    val stack = CompactLayout.stackTilePair(windowWidthDp(), currentFontScale(), STACK_FONT_SCALE)
    val tiles = listOfNotNull(first, second)
    if (stack || tiles.size < 2) {
        Column(verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs)) {
            tiles.forEach { it(Modifier.fillMaxWidth()) }
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs)) {
            tiles.forEach { it(Modifier.weight(1f)) }
        }
    }
}

// ---------------------------------------------------------------- shared texts

/** `6 Dec`: the short date of every Snapshot line. */
internal fun shortDate(date: LocalDate): String = Format.date(date, DateSkeleton.DAY_MONTH)

/** The chart caption: "12 weeks", "12 months" or "90 days" (constrained network). */
@Composable
internal fun chartCaption(span: ChartSpan): String = stringResource(
    when (span) {
        ChartSpan.WEEKS_12 -> R.string.snapshot_chart_12_weeks
        ChartSpan.MONTHS_12 -> R.string.snapshot_chart_12_months
        ChartSpan.DAYS_90 -> R.string.snapshot_chart_90_days
    },
)

/** Sparkline points of [series]: one slot per week or month of the 12, left to right. */
internal fun sparkPoints(
    series: ChartSeries,
    window: SnapshotWindow,
    today: LocalDate,
): List<SparkPoint> {
    val start = window.chartStart(today)
    val last = (SnapshotWindow.CHART_POINTS - 1).toFloat()
    return series.points.map { p ->
        val slot = when (window) {
            SnapshotWindow.WEEKS -> ChronoUnit.WEEKS.between(start, p.date)
            SnapshotWindow.MONTHS -> ChronoUnit.MONTHS.between(start, p.date)
        }
        SparkPoint(slot / last, p.value, p.partial)
    }
}

/** "‹x› higher than the 28 days before" and its siblings: a direction vs the window's baseline. */
@Composable
internal fun vsDaysText(direction: Direction, window: SnapshotWindow, amount: String): String {
    val weeks = window == SnapshotWindow.WEEKS
    return when (direction.kind) {
        DirectionKind.UP -> stringResource(
            if (weeks) R.string.snapshot_higher_than_28_days else R.string.snapshot_higher_than_90_days,
            amount,
        )

        DirectionKind.DOWN -> stringResource(
            if (weeks) R.string.snapshot_lower_than_28_days else R.string.snapshot_lower_than_90_days,
            amount,
        )

        DirectionKind.SAME -> stringResource(
            if (weeks) R.string.snapshot_same_as_28_days else R.string.snapshot_same_as_90_days,
        )
    }
}

/** The "Building your usual · 9 of 14 days/nights" or "Not enough …" line of an invalid window. */
@Composable
internal fun validityLine(validity: Validity, window: SnapshotWindow, nights: Boolean): String? =
    when (validity.state) {
        ValidityState.OK -> null

        ValidityState.BUILDING -> stringResource(
            R.string.snapshot_building,
            pluralStringResource(
                if (nights) R.plurals.trends_coverage_nights else R.plurals.trends_coverage_days,
                validity.neededDays,
                validity.validDays,
                validity.neededDays,
            ),
        )

        ValidityState.TOO_FEW -> stringResource(
            when {
                nights && window == SnapshotWindow.WEEKS -> R.string.snapshot_too_few_nights_7
                nights -> R.string.snapshot_too_few_nights_30
                window == SnapshotWindow.WEEKS -> R.string.snapshot_too_few_days_7
                else -> R.string.snapshot_too_few_days_30
            },
        )
    }

// ---------------------------------------------------------------- 1 fitness

@Composable
internal fun SnapshotFitnessCard(model: SnapshotModel, today: LocalDate, open: OpenMetric) {
    val row = model.fitness.cardOrNull ?: return
    SnapshotCard(stringResource(R.string.fitness_card_title)) {
        val vo2Tile = row.vo2
        val vo2: (@Composable (Modifier) -> Unit)? = when {
            vo2Tile != null -> {
                { m -> Vo2Tile(vo2Tile, model, today, open, m) }
            }

            row.vo2Never -> {
                { m -> Vo2NeverTile(m) }
            }

            else -> null
        }
        val ageTile = row.fitnessAge
        val age: (@Composable (Modifier) -> Unit)? =
            if (ageTile != null) {
                { m -> AgeTile(ageTile, open, m) }
            } else {
                null
            }
        TileRow(vo2, age)
    }
}

@Composable
private fun Vo2Tile(
    tile: Vo2MaxTile,
    model: SnapshotModel,
    today: LocalDate,
    open: OpenMetric,
    modifier: Modifier,
) {
    val title = stringResource(R.string.fitness_vo2max)
    val unit = stringResource(R.string.unit_vo2max)
    val value = Format.integer(tile.latest)
    val stepLine = tile.step?.let {
        stringResource(
            R.string.snapshot_vo2_step,
            Format.integer(it.from),
            Format.integer(it.to),
            shortDate(it.date),
        )
    }
        ?: tile.unchangedSince?.let {
            stringResource(R.string.snapshot_no_change_since, shortDate(it))
        }
    val sport =
        stringResource(
            if (tile.fromRun) R.string.fitness_sport_run else R.string.fitness_sport_ride,
        )
    val lastLine = if (tile.stale) {
        stringResource(R.string.snapshot_vo2_stale, shortDate(tile.latestDate))
    } else {
        stringResource(R.string.snapshot_vo2_last, shortDate(tile.latestDate), sport)
    }
    val directionLine = tile.direction?.let { d ->
        val amount = Format.integer(abs(d.delta).roundToInt())
        val since = shortDate(tile.directionSince)
        TileLine(
            stringResource(
                if (d.kind ==
                    DirectionKind.UP
                ) {
                    R.string.snapshot_up_since
                } else {
                    R.string.snapshot_down_since
                },
                amount,
                since,
            ),
            d.kind,
            toneOf(d.kind, upIsGood = true),
        )
    }
    val info = if (tile.stale) stringResource(R.string.snapshot_vo2_info) else null
    val lines = listOfNotNull(
        stepLine?.let { TileLine(it) },
        TileLine(lastLine, small = true),
        directionLine,
        info?.let { TileLine(it, small = true) },
    )
    val caption = chartCaption(model.chartSpan)
    TrendTile(
        title = title,
        glyph = MetricGlyph.Vo2Max,
        description = listOf(
            "$title, $value $unit",
            *lines.map {
                it.text
            }.toTypedArray(),
        ).joinToString(". "),
        modifier = modifier,
        hero = { Hero(value, unit, muted = tile.stale) },
        lines = lines,
        chart = { Sparkline(sparkPoints(tile.chart, model.window, today), band = tile.chart.band) },
        caption = caption,
        onClick = open?.let { { it(DetailMetric.Vo2Max) } },
    )
}

@Composable
private fun Vo2NeverTile(modifier: Modifier) {
    val title = stringResource(R.string.fitness_vo2max)
    val never = stringResource(R.string.snapshot_vo2_never)
    val info = stringResource(R.string.snapshot_vo2_info)
    TrendTile(
        title = title,
        glyph = MetricGlyph.Vo2Max,
        description = listOf(title, never, info).joinToString(". "),
        modifier = modifier,
        lines = listOf(TileLine(never), TileLine(info, small = true)),
    )
}

@Composable
private fun AgeTile(tile: FitnessAgeTile, open: OpenMetric, modifier: Modifier) {
    val title = stringResource(R.string.fitness_age)
    val unit = stringResource(R.string.fitness_unit_years)
    val value = Format.integer(tile.age)
    val since = shortDate(tile.startDate)
    val change = if (tile.startAge != null && tile.startAge != tile.age) {
        stringResource(
            R.string.snapshot_fitness_age_change,
            Format.integer(tile.startAge),
            value,
            since,
        )
    } else {
        stringResource(R.string.snapshot_same_since, since)
    }
    val lines = listOfNotNull(
        TileLine(change),
        tile.actualAge?.let {
            TileLine(stringResource(R.string.fitness_actual_age, it), small = true)
        },
    )
    TrendTile(
        title = title,
        glyph = MetricGlyph.FitnessAge,
        description = listOf(
            "$title, $value $unit",
            *lines.map {
                it.text
            }.toTypedArray(),
        ).joinToString(". "),
        modifier = modifier,
        hero = { Hero(value, unit) },
        lines = lines,
        onClick = open?.let { { it(DetailMetric.FitnessAge) } },
    )
}

@Composable
private fun Hero(value: String, unit: String?, muted: Boolean = false) {
    val style = MaterialTheme.typography.headlineMedium.metricNumber()
    val color = if (muted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
    Placeholder {
        AutoSizeNumber(
            numberWithUnit(value, unit, style, unitStyle = MaterialTheme.typography.labelLarge),
            style = style.copy(color = color),
        )
    }
}

// ---------------------------------------------------------------- 2 sleep

@Composable
internal fun SnapshotSleepCard(model: SnapshotModel, today: LocalDate, open: OpenMetric) {
    val card = model.sleep.cardOrNull ?: return
    val window = model.window
    val is24Hour = is24HourClock()
    val title = stringResource(R.string.snapshot_sleep_title)
    val hero = card.meanSeconds?.let { Format.duration(it) }
    val captionLine = hero?.let {
        stringResource(
            if (window ==
                SnapshotWindow.WEEKS
            ) {
                R.string.snapshot_sleep_average_7
            } else {
                R.string.snapshot_sleep_average_30
            },
        )
    }
    val direction = card.direction?.let { d ->
        val amount = Format.duration(abs(d.delta))
        val weeks = window == SnapshotWindow.WEEKS
        val text = when (d.kind) {
            DirectionKind.UP -> stringResource(
                if (weeks) R.string.snapshot_sleep_more_28 else R.string.snapshot_sleep_more_90,
                amount,
            )

            DirectionKind.DOWN -> stringResource(
                if (weeks) R.string.snapshot_sleep_less_28 else R.string.snapshot_sleep_less_90,
                amount,
            )

            DirectionKind.SAME -> stringResource(
                if (weeks) R.string.snapshot_sleep_same_28 else R.string.snapshot_sleep_same_90,
            )
        }
        // Longer sleep is favourable up to 9 h, neutral above (health.md).
        val upIsGood = (card.meanSeconds ?: 0.0) <= NINE_HOURS_SECONDS
        val tone = if (d.kind == DirectionKind.UP &&
            !upIsGood
        ) {
            Tone.NEUTRAL
        } else {
            toneOf(d.kind, upIsGood = true)
        }
        TileLine(text, d.kind, tone)
    }
    val longNights = TileLine(
        stringResource(
            R.string.snapshot_sleep_long_nights,
            Format.integer(card.longNights),
            Format.integer(window.recentDays),
        ),
    )
    val score = card.scoreMean?.let { mean ->
        val value = Format.integer(mean.roundToInt())
        val d = card.scoreDirection
        val text = when (d?.kind) {
            DirectionKind.UP -> stringResource(
                R.string.snapshot_sleep_score_higher,
                value,
                Format.integer(abs(d.delta).roundToInt()),
            )

            DirectionKind.DOWN -> stringResource(
                R.string.snapshot_sleep_score_lower,
                value,
                Format.integer(abs(d.delta).roundToInt()),
            )

            DirectionKind.SAME -> stringResource(R.string.snapshot_sleep_score_same, value)

            null -> stringResource(R.string.snapshot_sleep_score, value)
        }
        TileLine(
            text,
            d?.kind?.takeIf { it != DirectionKind.SAME },
            d?.let { toneOf(it.kind, upIsGood = true) } ?: Tone.NEUTRAL,
        )
    }
    val timing = card.timing?.let {
        TileLine(
            stringResource(
                R.string.snapshot_sleep_timing,
                Format.timeWindow(it.start, it.end, is24Hour),
                Format.duration(it.variationMinutes * 60),
            ),
        )
    }
    val validity = validityLine(card.validity, window, nights = true)
    val hot = if (card.hotSeasonNote) {
        TileLine(
            stringResource(R.string.snapshot_sleep_hot),
            small = true,
        )
    } else {
        null
    }
    val lines = listOfNotNull(
        captionLine?.let { TileLine(it, small = true) },
        validity?.let { TileLine(it) },
        direction,
        longNights.takeIf { hero != null },
        score,
        timing,
        hot,
    )
    SnapshotCard(title) {
        TrendTile(
            title = title,
            glyph = MetricGlyph.Sleep,
            description = listOfNotNull(
                title,
                hero,
                *lines.map {
                    it.text
                }.toTypedArray(),
            ).joinToString(". "),
            modifier = Modifier.fillMaxWidth(),
            hero = if (hero != null) {
                { Hero(hero, null) }
            } else {
                null
            },
            lines = lines,
            chart = {
                Sparkline(
                    sparkPoints(card.chart, window, today),
                    band = card.chart.band,
                    reference = card.chart.reference,
                )
            },
            caption = chartCaption(model.chartSpan),
            onClick = open?.let { { it(DetailMetric.Sleep) } },
        )
    }
}

private const val NINE_HOURS_SECONDS = 9 * 3600.0

// ---------------------------------------------------------------- 3 recovery

@Composable
internal fun SnapshotRecoveryCard(
    model: SnapshotModel,
    today: LocalDate,
    open: OpenMetric,
    onInfo: () -> Unit,
) {
    val row = model.recovery.cardOrNull ?: return
    SnapshotCard(stringResource(R.string.snapshot_recovery_title), onInfo = onInfo) {
        val rhrTile = row.restingHr
        val hrvTile = row.hrv
        val rhr: (@Composable (Modifier) -> Unit)? =
            if (rhrTile != null) {
                { m -> RhrTile(rhrTile, model, today, open, m) }
            } else {
                null
            }
        val hrv: (@Composable (Modifier) -> Unit)? =
            if (hrvTile != null) {
                { m -> HrvView(hrvTile, model, today, open, m) }
            } else {
                null
            }
        TileRow(rhr, hrv)
    }
}

@Composable
private fun RhrTile(
    tile: RestingHrTile,
    model: SnapshotModel,
    today: LocalDate,
    open: OpenMetric,
    modifier: Modifier,
) {
    val title = stringResource(R.string.snapshot_rhr)
    val bpm = Format.bpmSymbol()
    val hero = tile.meanBpm?.let { Format.integer(it.roundToInt()) }
    val direction = tile.direction?.let { d ->
        TileLine(
            vsDaysText(d, model.window, "${Format.integer(abs(d.delta).roundToInt())} $bpm"),
            d.kind,
            toneOf(d.kind, upIsGood = false),
        )
    }
    val since = tile.direction?.since?.let {
        TileLine(stringResource(R.string.snapshot_since, shortDate(it)))
    }
    val validity = validityLine(tile.validity, model.window, nights = false)?.let { TileLine(it) }
    val hot = if (tile.hotSeasonNote) {
        TileLine(
            stringResource(R.string.snapshot_rhr_hot),
            small = true,
        )
    } else {
        null
    }
    val lines = listOfNotNull(validity, direction, since, hot)
    TrendTile(
        title = title,
        glyph = MetricGlyph.HeartRate,
        description = listOfNotNull(
            title,
            hero?.let {
                "$it $bpm"
            },
            *lines.map { it.text }.toTypedArray(),
        ).joinToString(". "),
        modifier = modifier,
        hero = if (hero != null) {
            { Hero(hero, bpm) }
        } else {
            null
        },
        lines = lines,
        chart = { Sparkline(sparkPoints(tile.chart, model.window, today), band = tile.chart.band) },
        caption = chartCaption(model.chartSpan),
        onClick = open?.let { { it(DetailMetric.HeartRate) } },
    )
}

@Composable
private fun HrvView(
    tile: HrvTile,
    model: SnapshotModel,
    today: LocalDate,
    open: OpenMetric,
    modifier: Modifier,
) {
    val title = stringResource(R.string.snapshot_hrv)
    val ms = stringResource(R.string.unit_ms)
    val value = Format.integer(tile.weeklyAvg)
    val statusWord = hrvStatusWord(tile.status)
    val lines = if (tile.status == null) {
        listOf(TileLine(stringResource(R.string.snapshot_hrv_needs_weeks)))
    } else {
        listOfNotNull(
            tile.statusSince?.let {
                TileLine(stringResource(R.string.snapshot_status_since, statusWord, shortDate(it)))
            },
            TileLine(
                stringResource(
                    R.string.snapshot_hrv_share,
                    statusWord,
                    pluralStringResource(
                        R.plurals.trends_coverage_days,
                        tile.windowDays,
                        tile.statusDays,
                        tile.windowDays,
                    ),
                ),
                small = true,
            ),
        )
    }
    TrendTile(
        title = title,
        glyph = MetricGlyph.Hrv,
        description = listOf(
            "$title, $value $ms",
            *lines.map {
                it.text
            }.toTypedArray(),
        ).joinToString(". "),
        modifier = modifier,
        hero = {
            Hero(value, ms)
            if (tile.status != null) Placeholder { HrvStatus(tile.status) }
        },
        lines = lines,
        chart = { Sparkline(sparkPoints(tile.chart, model.window, today), band = tile.chart.band) },
        caption = chartCaption(model.chartSpan),
        onClick = open?.let { { it(DetailMetric.Hrv) } },
    )
}

/** Garmin's HRV status code as a translated word (never the raw code). */
@Composable
private fun hrvStatusWord(status: String?): String = stringResource(
    when (status?.uppercase()) {
        "BALANCED" -> R.string.hrv_balanced
        "UNBALANCED" -> R.string.hrv_unbalanced
        "LOW" -> R.string.hrv_low
        "POOR" -> R.string.hrv_poor
        else -> R.string.hrv_building
    },
)

// ---------------------------------------------------------------- 4 weight

/** "today", "3 days ago", "5 weeks ago", "10 months ago", "2 years ago" (plurals). */
@Composable
internal fun relativeAge(date: LocalDate, today: LocalDate): String {
    val days = ChronoUnit.DAYS.between(date, today).toInt().coerceAtLeast(0)
    val months = ChronoUnit.MONTHS.between(date, today).toInt()
    val years = ChronoUnit.YEARS.between(date, today).toInt()
    return when {
        days == 0 -> stringResource(R.string.snapshot_ago_today)
        days < 14 -> pluralStringResource(R.plurals.snapshot_ago_days, days, days)
        months < 2 -> pluralStringResource(R.plurals.snapshot_ago_weeks, days / 7, days / 7)
        years < 2 -> pluralStringResource(R.plurals.snapshot_ago_months, months, months)
        else -> pluralStringResource(R.plurals.snapshot_ago_years, years, years)
    }
}

/**
 * The Weight card (§D.6.2 4) in its loaded states; its Failed state ("Couldn't load weigh-ins",
 * hero `—`) has an inline Retry ([onRetry]) that reloads only this card.
 */
@Composable
internal fun SnapshotWeightCard(
    model: SnapshotModel,
    today: LocalDate,
    open: OpenMetric,
    onAddWeighIn: () -> Unit,
    onRetry: () -> Unit,
) {
    val card = model.weight ?: return
    val units = LocalUnitSystem.current
    val title = stringResource(R.string.today_weight_title)
    val shown = card.latest?.let { Format.weightMeasure(it.kg, units) }
    val chart = weightChart(card, model.window, today)
    SnapshotCard(title) {
        TrendTile(
            title = title,
            glyph = MetricGlyph.Weight,
            description = weightDescription(card, model.window, today, title, shown),
            modifier = Modifier.fillMaxWidth(),
            hero = weightHero(card, shown),
            lines = weightLines(card, model.window, today) { weightAmount(it, units) },
            chart = chart,
            caption = chart?.let { chartCaption(model.chartSpan) },
            onClick = if (card.latest != null) open?.let { { it(DetailMetric.Weight) } } else null,
        )
        if (card.hint) {
            Placeholder { AddWeighInHint(onAddWeighIn, enabled = !LocalSkeleton.current) }
        }
        if (card.state == WeightState.Failed) {
            TextButton(onClick = onRetry, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(R.string.action_retry))
            }
        }
    }
}

/** A weight change of [kg] in the user's unit. */
private fun weightMeasure(kg: Double, units: UnitSystem) =
    Measure(Format.decimal(units.weight(abs(kg))), units.weightUnit)

/** "0.6 kg": a weight change of [kg] with its unit symbol, as the screen shows it. */
private fun weightAmount(kg: Double, units: UnitSystem): String =
    weightMeasure(kg, units).let { "${it.number} ${it.unit.symbol}" }

/**
 * The Weight card's one merged TalkBack node, amounts with unit words: "Weight, 80.4 kilograms.
 * Weighed 14 Jan · 10 months ago. …"; failed: "Weight, Couldn't load weigh-ins".
 */
@Composable
private fun weightDescription(
    card: WeightCard,
    window: SnapshotWindow,
    today: LocalDate,
    title: String,
    shown: Measure?,
): String {
    if (card.state == WeightState.Failed) {
        return "$title, ${stringResource(R.string.snapshot_weight_failed)}"
    }
    val units = LocalUnitSystem.current
    val spoken = weightLines(card, window, today) { spokenMeasure(weightMeasure(it, units)) }
    val head = listOfNotNull(title, shown?.let { spokenMeasure(it) }).joinToString(", ")
    return (listOf(head) + spoken.map { it.text }).joinToString(". ")
}

/**
 * The Weight card's hero: the latest weigh-in (muted when out of date), or `—` in the number
 * style without a unit when the load failed (unknown, not none: ux-empty-states.md).
 */
private fun weightHero(card: WeightCard, shown: Measure?): (@Composable () -> Unit)? = when {
    shown != null -> {
        { Hero(shown.number, shown.unit.symbol, muted = card.outOfDate) }
    }

    card.state == WeightState.Failed -> {
        { Hero(stringResource(R.string.today_value_missing), null, muted = true) }
    }

    else -> null
}

/** The Weight card's chart: single weigh-ins as points, none without any in the chart span. */
private fun weightChart(
    card: WeightCard,
    window: SnapshotWindow,
    today: LocalDate,
): (@Composable () -> Unit)? = if (card.points.isEmpty()) {
    null
} else {
    { WeightPoints(card, window, today) }
}

/**
 * The Weight card's lines under the hero, with amounts written by [amount] (symbols on screen,
 * unit words for TalkBack). Out of date: the history icon and the date (with its year when not
 * this year), body fat, and no direction or composition line.
 */
@Composable
private fun weightLines(
    card: WeightCard,
    window: SnapshotWindow,
    today: LocalDate,
    amount: @Composable (Double) -> String,
): List<TileLine> = buildList {
    val latest = card.latest
    val state = card.state
    when {
        state == WeightState.None -> add(
            TileLine(
                pluralStringResource(
                    R.plurals.snapshot_weight_none_years,
                    WeighInSearch.LOOK_BACK_YEARS,
                    WeighInSearch.LOOK_BACK_YEARS,
                ),
            ),
        )

        latest == null -> add(TileLine(stringResource(R.string.snapshot_weight_failed)))

        else -> add(
            TileLine(
                stringResource(
                    R.string.snapshot_weighed,
                    Format.weighInDate(latest.date, today),
                    relativeAge(latest.date, today),
                ),
                icon = if (card.outOfDate) Icons.Outlined.History else null,
            ),
        )
    }
    when (state) {
        WeightState.Loading, WeightState.None, WeightState.Failed, WeightState.OutOfDate -> Unit

        is WeightState.PreviousOnly -> state.previous?.let { prev ->
            val delta = latest!!.kg - prev.kg
            val kind = SnapshotAggregation.kindOf(delta, SnapshotAggregation.WEIGHT_THRESHOLD_KG)
            val day = shortDate(prev.date)
            val text = when (kind) {
                DirectionKind.UP -> stringResource(
                    R.string.snapshot_weight_higher_on,
                    amount(delta),
                    day,
                )

                DirectionKind.DOWN -> stringResource(
                    R.string.snapshot_weight_lower_on,
                    amount(delta),
                    day,
                )

                DirectionKind.SAME -> stringResource(R.string.trends_change_same_on, day)
            }
            add(TileLine(text, kind, Tone.NEUTRAL))
        }

        is WeightState.Windowed -> {
            val d = state.direction
            add(TileLine(vsDaysText(d, window, amount(d.delta)), d.kind, Tone.NEUTRAL))
        }
    }
    card.bodyFatPercent?.let {
        add(
            TileLine(
                stringResource(R.string.today_weight_body_fat, Format.decimal(it)),
                small = true,
            ),
        )
    }
    card.composition?.let { add(TileLine(compositionLine(it, amount), small = true)) }
}

// ---------------------------------------------------------------- skeletons

/**
 * True while a card is laid out as its own skeleton: every [Placeholder] in it is a block of its
 * content's size, its content laid out but not drawn.
 */
private val LocalSkeleton = staticCompositionLocalOf { false }

/**
 * [content] as it is, or inside a [CardSkeleton] a `surfaceContainerHighest` block of exactly its
 * size: the content is laid out (so text wraps at the same width and grows with the font) but not
 * drawn.
 */
@Composable
private fun Placeholder(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    if (!LocalSkeleton.current) {
        Box(modifier) { content() }
        return
    }
    Box(
        modifier
            .clip(MaterialTheme.shapes.extraSmall)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
        Box(Modifier.alpha(0f)) { content() }
    }
}

/**
 * One Snapshot [card] in its own state (android/docs/architecture.md §3 "Per-card loading"): its
 * skeleton while it loads, its failure with an inline Retry ([onRetry] reloads only this card),
 * or the card itself.
 */
@Composable
internal fun SnapshotCardSlot(
    card: SnapshotCardKind,
    model: SnapshotModel,
    today: LocalDate,
    open: OpenMetric,
    onRetry: () -> Unit,
    onInfo: () -> Unit = {},
    onAddWeighIn: () -> Unit = {},
) {
    val window = model.window
    when (card) {
        SnapshotCardKind.FITNESS -> LoadSlot(
            model.fitness,
            stringResource(R.string.fitness_card_title),
            stringResource(R.string.snapshot_fitness_loading),
            onRetry,
            skeleton = {
                val sample = CardLoad.Ready(SnapshotSamples.fitness(window, today))
                SnapshotFitnessCard(model.copy(fitness = sample), today, null)
            },
        ) { SnapshotFitnessCard(model, today, open) }

        SnapshotCardKind.SLEEP -> LoadSlot(
            model.sleep,
            stringResource(R.string.snapshot_sleep_title),
            stringResource(R.string.snapshot_sleep_loading),
            onRetry,
            skeleton = {
                val sample = CardLoad.Ready(SnapshotSamples.sleep(window, today))
                SnapshotSleepCard(model.copy(sleep = sample), today, null)
            },
        ) { SnapshotSleepCard(model, today, open) }

        SnapshotCardKind.RECOVERY -> LoadSlot(
            model.recovery,
            stringResource(R.string.snapshot_recovery_title),
            stringResource(R.string.snapshot_recovery_loading),
            onRetry,
            skeleton = {
                val sample = CardLoad.Ready(SnapshotSamples.recovery(window, today))
                SnapshotRecoveryCard(model.copy(recovery = sample), today, null, onInfo = {})
            },
        ) { SnapshotRecoveryCard(model, today, open, onInfo) }

        SnapshotCardKind.WEIGHT -> if (model.weight?.state == WeightState.Loading) {
            // Its own load (with the backwards search) has not answered.
            CardSkeleton(stringResource(R.string.snapshot_weight_loading)) {
                val sample = model.copy(weight = SnapshotSamples.weight(today))
                SnapshotWeightCard(sample, today, null, onAddWeighIn = {}, onRetry = {})
            }
        } else {
            SnapshotWeightCard(model, today, open, onAddWeighIn, onRetry)
        }
    }
}

/** A card's [load]: [skeleton] while it loads, [FailedCard] when it failed, else [card]. */
@Composable
private fun LoadSlot(
    load: CardLoad<*>,
    title: String,
    loading: String,
    onRetry: () -> Unit,
    skeleton: @Composable () -> Unit,
    card: @Composable () -> Unit,
) {
    when (load) {
        CardLoad.Loading -> CardSkeleton(loading, skeleton)
        is CardLoad.Failed -> FailedCard(title, onRetry)
        is CardLoad.Ready<*> -> card()
    }
}

/**
 * A card's skeleton while its own sources load and nothing is cached (docs/ux-empty-states.md §2):
 * [card] is the real card drawn with [SnapshotSamples] values, its texts, icons and charts as
 * blocks, so the skeleton has the card's layout, wraps like it and follows the font scale. Card
 * titles stay. TalkBack reads it as one node, [loading] ("Loading sleep"); SnapshotScreen replaces
 * the nodes with one screen node while every card is loading.
 */
@Composable
private fun CardSkeleton(loading: String, card: @Composable () -> Unit) {
    CompositionLocalProvider(LocalSkeleton provides true) {
        Box(
            Modifier
                .clearAndSetSemantics { contentDescription = loading }
                // Laid out, never used: no touch reaches the invisible card (its buttons are
                // disabled in a skeleton, so no keyboard, D-pad or Switch Access stop either).
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent(PointerEventPass.Initial)
                                .changes
                                .forEach { it.consume() }
                        }
                    }
                },
        ) { card() }
    }
}

/**
 * "Fat mass 1.2 kg lower · muscle 0.4 kg higher since 2 Sep" (ux-snapshot-tab.md §2): words and
 * amounts, never a colour; the muscle part only when every compared weigh-in had muscle mass.
 */
@Composable
private fun compositionLine(
    change: CompositionChange,
    amount: @Composable (Double) -> String,
): String {
    val fat = when (change.fatMass.direction) {
        MassDirection.UP -> stringResource(
            R.string.snapshot_fat_mass_higher,
            amount(change.fatMass.deltaKg),
        )

        MassDirection.DOWN -> stringResource(
            R.string.snapshot_fat_mass_lower,
            amount(change.fatMass.deltaKg),
        )

        MassDirection.SAME -> stringResource(R.string.snapshot_fat_mass_same)
    }
    val muscle = change.muscle?.let {
        when (it.direction) {
            MassDirection.UP -> stringResource(R.string.snapshot_muscle_higher, amount(it.deltaKg))
            MassDirection.DOWN -> stringResource(R.string.snapshot_muscle_lower, amount(it.deltaKg))
            MassDirection.SAME -> stringResource(R.string.snapshot_muscle_same)
        }
    }
    return stringResource(
        R.string.snapshot_composition_since,
        listOfNotNull(fat, muscle).joinToString(" · "),
        shortDate(change.from),
    )
}

/** Single weigh-ins over the chart span: points only, no line, no band, never coloured. */
@Composable
private fun WeightPoints(card: WeightCard, window: SnapshotWindow, today: LocalDate) {
    val start = window.chartStart(today)
    val total = ChronoUnit.DAYS.between(start, today).toFloat().coerceAtLeast(1f)
    val points = card.points.map {
        SparkPoint(ChronoUnit.DAYS.between(start, it.date) / total, it.value)
    }
    Sparkline(points, connect = false)
}
