// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.ui.GuideNumbers
import io.github.saltboard.core.ui.components.ChartSkeleton
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.components.SkeletonLine
import io.github.saltboard.core.ui.components.SkeletonText
import io.github.saltboard.core.ui.theme.SaltboardSizes
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.usualBandLegend
import java.time.LocalDate

/*
 * Week/Month cards while their own parts load (docs/ux-empty-states.md section 2): grey blocks
 * in the layout of the loaded card (the same paddings, gaps, text styles and chart height), so
 * nothing shifts when the data arrives. Each skeleton has the lines its card shows when every
 * part has data; TrendsSkeletonRenderTest measures each against its card. The callers give each
 * one its TalkBack node ("Loading sleep").
 */

/** The lines a metric card ([TrendCard]) has besides its title, hero and chart. */
internal data class CardShape(
    /** The change line under the hero, and the one of the "usual" lines. */
    val change: Boolean = true,
    /** The metric belongs to the night (sleep, HRV): the night ending today is compared too. */
    val ofNight: Boolean = false,
    /** A [SummaryLine] under the hero (HRV's status share). */
    val heroSummary: Boolean = false,
    /** A "label  value" line under the hero (HRV's nightly mean). */
    val statLine: Boolean = false,
    /** The label before a second change line under the first (the sleep score's). */
    @StringRes val secondChange: Int? = null,
    /** The [HotSeasonNote] under the change lines (resting HR, sleep); its text sets the height. */
    @StringRes val hotSeasonNote: Int? = null,
    /** A [SummaryLine] under the change lines (sleep's usual times). */
    val changeSummary: Boolean = false,
    /** The two "usual (28 days)" lines under the chart (steps, resting HR, stress). */
    val usual: Boolean = false,
    /** The legend under the chart (sleep, HRV). */
    val legend: TrendsLegend? = null,
    /** The usual band's legend under the "usual" lines (resting HR), when the band can show. */
    val bandLegend: TrendsLegend? = null,
    /** The overnight charge's "label  value" and change lines under the chart (Body Battery). */
    val chargeLines: Boolean = false,
) {
    /**
     * This shape without the summary lines [summary]'s period cannot show yet (too few days so
     * far), without the change line of a day metric (and the hot-season note that explains it)
     * before the first completed day, and without that note when the period shows none, so the
     * card loads without a jump; the band legend only where the period can have a valid baseline
     * ([restingHrBandFits]).
     */
    fun fitting(summary: TrendsSummary): CardShape = copy(
        change = change && (ofNight || summary.comparesDays),
        heroSummary = heroSummary && summary.statusShareFits,
        hotSeasonNote = hotSeasonNote?.takeIf {
            summary.hotSeasonNote && (ofNight || summary.comparesDays)
        },
        changeSummary = changeSummary && summary.usualTimesFit,
        bandLegend = bandLegend?.takeIf { summary.restingHrBandFits },
    )

    companion object {
        val Steps = CardShape(usual = true)
        val Sleep = CardShape(
            ofNight = true,
            secondChange = R.string.metric_sleep_score,
            hotSeasonNote = R.string.trends_sleep_hot_season,
            changeSummary = true,
            legend = TrendsLegend.Sleep,
        )
        val RestingHr = CardShape(
            hotSeasonNote = R.string.trends_rhr_hot_season,
            usual = true,
            bandLegend = TrendsLegend.RestingHrBand,
        )
        val Hrv = CardShape(
            ofNight = true,
            heroSummary = true,
            statLine = true,
            legend = TrendsLegend.HrvBand,
        )
        val BodyBattery = CardShape(chargeLines = true)
        val Stress = CardShape(usual = true)
    }
}

/**
 * A metric card ([TrendCard]) while it loads: the title, the big number and its label, the
 * change line against [reference], the chart and the extra lines of [shape], in the card's order.
 */
@Composable
internal fun TrendCardSkeleton(
    shape: CardShape,
    reference: Reference,
    modifier: Modifier = Modifier,
) {
    val block = MaterialTheme.colorScheme.surfaceContainerHighest
    val typography = MaterialTheme.typography
    SkeletonCard(modifier) {
        SkeletonLine(block, typography.titleMedium, 104.dp)
        HeroSkeleton(block, large = true, label = true)
        if (shape.heroSummary) SkeletonLine(block, typography.labelMedium, 160.dp)
        if (shape.statLine) SkeletonLine(block, typography.bodyMedium, 200.dp)
        if (shape.change) ChangeLinePlaceholder(reference)
        shape.secondChange?.let { ScoreChangePlaceholder(it, reference) }
        shape.hotSeasonNote?.let { SkeletonText(stringResource(it), typography.labelSmall) }
        if (shape.changeSummary) SkeletonLine(block, typography.labelMedium, 240.dp)
        ChartSkeleton(height = SaltboardSizes.chartInCard)
        if (shape.chargeLines) {
            SkeletonLine(block, typography.bodyMedium, 200.dp)
            ChangeLinePlaceholder(reference)
        }
        if (shape.usual) UsualLinePlaceholder(compares = shape.change)
        shape.bandLegend?.let { SkeletonText(it.text(), typography.labelSmall) }
        shape.legend?.let { SkeletonText(it.text(), typography.labelSmall) }
    }
}

/** The placeholder of a score's change line, which shares its row, so its width, with a [label]. */
@Composable
private fun ScoreChangePlaceholder(@StringRes label: Int, reference: Reference) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
    ) {
        SkeletonText(stringResource(label), MaterialTheme.typography.labelMedium)
        ChangeLinePlaceholder(reference, sample = signedInt(SAMPLE_SCORE_POINTS))
    }
}

/**
 * The totals card while it loads, laid out like [TotalsCard] with every tile of a period with
 * data: steps, distance, calories, intensity and activity time, two per row, each with its change
 * line where [summary] will show one (none before the first completed day; a running week has no
 * intensity change, a running period no activity-time change).
 */
@Composable
internal fun TotalsSkeleton(summary: TrendsSummary, modifier: Modifier = Modifier) {
    val block = MaterialTheme.colorScheme.surfaceContainerHighest
    val days = summary.comparesDays
    val intensity = days && (summary.period == TrendsPeriod.Month || summary.isComplete)
    val tiles = listOf(
        TileShape(change = days),
        TileShape(change = days),
        TileShape(change = days),
        TileShape(change = intensity, bar = true),
        TileShape(change = summary.isComplete),
    )
    SkeletonCard(modifier) {
        SkeletonLine(
            block,
            MaterialTheme.typography.titleMedium,
            88.dp,
            Modifier.padding(bottom = SaltboardSpacing.xxs),
        )
        tiles.chunked(2).forEach { row ->
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
            ) {
                row.forEach { tile ->
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(MaterialTheme.shapes.medium)
                            .background(MaterialTheme.colorScheme.surfaceContainer),
                    ) { TileSkeleton(block, tile, summary.previousReference()) }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** What a totals tile shows: a [change] line, and the intensity tile's goal [bar]. */
private data class TileShape(val change: Boolean, val bar: Boolean = false)

/** One totals tile, laid out like `TotalTile` and `IntensityTile`. */
@Composable
private fun TileSkeleton(block: Color, tile: TileShape, reference: Reference) {
    val typography = MaterialTheme.typography
    Column(
        Modifier
            .fillMaxSize()
            .heightIn(min = 48.dp)
            .padding(SaltboardSpacing.s),
        verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.numberToLabel),
    ) {
        SkeletonLine(block, typography.labelMedium, 72.dp)
        HeroSkeleton(block, large = false, label = false)
        SkeletonLine(block, typography.bodySmall, 80.dp)
        if (tile.bar) {
            Box(
                Modifier
                    .padding(vertical = SaltboardSpacing.xxs)
                    .fillMaxWidth()
                    .height(SHARE_BAR_HEIGHT)
                    .clip(MaterialTheme.shapes.small)
                    .background(block),
            )
        }
        if (tile.change) ChangeLinePlaceholder(reference)
    }
}

/**
 * The Month calendar while it loads: its title, the weekday row, one 48 dp row per week of
 * [days] and the legend, laid out like [HeatGridCard].
 */
@Composable
internal fun CalendarSkeleton(days: List<LocalDate>, modifier: Modifier = Modifier) {
    val block = MaterialTheme.colorScheme.surfaceContainerHighest
    val leading = days.firstOrNull()?.dayOfWeek?.value?.minus(1) ?: 0
    val weeks = (leading + days.size + DAYS_PER_WEEK - 1) / DAYS_PER_WEEK
    SkeletonCard(modifier) {
        SkeletonLine(block, MaterialTheme.typography.titleMedium, 104.dp)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SkeletonLine(block, MaterialTheme.typography.labelSmall, 160.dp)
            repeat(weeks) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(MaterialTheme.shapes.small)
                        .background(block),
                )
            }
        }
        // The legend row's dot is shorter than its text: the text sets the height.
        SkeletonText(
            stringResource(R.string.trends_calendar_legend),
            MaterialTheme.typography.labelSmall,
            Modifier.padding(start = 6.dp + SaltboardSpacing.xs),
        )
    }
}

/**
 * The insights card while its parts load: the same container as [InsightsCard] with one insight
 * row (icon and two lines of text).
 */
@Composable
internal fun InsightsSkeleton(modifier: Modifier = Modifier) {
    val block = MaterialTheme.colorScheme.surfaceContainerHighest
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
        ),
    ) {
        Row(
            Modifier.padding(SaltboardSpacing.cardPadding),
            horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
        ) {
            Box(Modifier.size(20.dp).clip(MaterialTheme.shapes.small).background(block))
            Column {
                SkeletonLine(block, MaterialTheme.typography.bodyMedium, 220.dp)
                SkeletonLine(block, MaterialTheme.typography.bodyMedium, 160.dp)
            }
        }
    }
}

/** A card with [TrendCard]'s container, padding and gaps. */
@Composable
private fun SkeletonCard(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    SaltboardCard(modifier = modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(SaltboardSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
            content = content,
        )
    }
}

/** [HeroValue] while it loads: the number line and, with [label], its label line. */
@Composable
private fun HeroSkeleton(block: Color, large: Boolean, label: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.numberToLabel)) {
        SkeletonLine(block, heroStyle(large), if (large) 120.dp else 64.dp)
        if (label) SkeletonLine(block, MaterialTheme.typography.labelMedium, 96.dp)
    }
}

/** Height of the intensity tile's goal bar (`ShareBar`). */
private val SHARE_BAR_HEIGHT = 8.dp

private const val DAYS_PER_WEEK = 7

/** A legend line under a Trends chart, the same text in the card and in its skeleton. */
internal enum class TrendsLegend {
    /** Sleep: what the bar shades and the 7-hour line mean. */
    Sleep,

    /** HRV: Garmin's balanced range. */
    HrvBand,

    /** Resting HR: the usual band (28-day average ± 3 bpm). */
    RestingHrBand,
    ;

    @Composable
    fun text(): String = when (this) {
        Sleep -> stringResource(R.string.trends_sleep_legend, GuideNumbers.sleepHours())
        HrvBand -> stringResource(R.string.trends_hrv_band_legend)
        RestingHrBand -> usualBandLegend()
    }
}
