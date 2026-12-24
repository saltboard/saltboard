// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.metric.FitnessAgeTile
import io.github.saltboard.core.metric.FitnessCardModel
import io.github.saltboard.core.metric.HISTORY_YEARS
import io.github.saltboard.core.metric.Vo2Sport
import io.github.saltboard.core.metric.Vo2Tile
import io.github.saltboard.core.stats.Change
import io.github.saltboard.core.stats.Direction
import io.github.saltboard.core.stats.Tone
import io.github.saltboard.core.ui.DateSkeleton
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.art.MetricGlyph
import io.github.saltboard.core.ui.art.MetricIcon
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.metricNumber
import java.time.LocalDate
import kotlin.math.abs

/**
 * The shared "Fitness" card of Week and Month (docs/ux-fitness-metrics.md section 2.1):
 * Garmin's VO2max and fitness age as two tiles, each its own clickable that opens its detail. A missing tile
 * leaves the other the full width; callers hide the card when [FitnessCardModel.isEmpty]. A stale
 * VO2max estimate puts the [Vo2StaleInfoButton] in the card's title row.
 *
 * @param changeText the VO2max change line for a non-stale tile: the
 *   period comparison; `spoken` asks for TalkBack's form, with the arrow's direction
 *   in words. See [fitnessChangeText] and [fitnessChangeAmount].
 * @param onOpenVo2Max / [onOpenFitnessAge] open the details; null = the tile is not tappable.
 */
@Composable
fun FitnessCard(
    model: FitnessCardModel,
    changeText: @Composable (change: Change, spoken: Boolean) -> String,
    modifier: Modifier = Modifier,
    onOpenVo2Max: (() -> Unit)? = null,
    onOpenFitnessAge: (() -> Unit)? = null,
) {
    SaltboardCard(modifier = modifier) {
        Column(
            Modifier.padding(SaltboardSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CardHeading(Modifier.weight(1f))
                // Outside the tiles: a button inside a clickable tile would be a nested target.
                if (model.vo2?.stale == true) Vo2StaleInfoButton()
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
            ) {
                model.vo2?.let { Vo2TileContent(it, changeText, onOpenVo2Max, Modifier.weight(1f)) }
                model.fitnessAge?.let {
                    FitnessAgeTileContent(it, onOpenFitnessAge, Modifier.weight(1f))
                }
            }
        }
    }
}

/** "↗ Fitness  Garmin estimates", one TalkBack heading; it wraps at large font sizes. */
@Composable
private fun CardHeading(modifier: Modifier) {
    Row(
        modifier.semantics(mergeDescendants = true) { heading() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
    ) {
        Icon(
            Icons.AutoMirrored.Rounded.TrendingUp,
            contentDescription = null,
            tint = SaltboardTheme.colors.seriesSteps,
            modifier = Modifier.size(18.dp),
        )
        Text(
            stringResource(R.string.fitness_card_title),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            stringResource(R.string.fitness_card_subtitle),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Vo2TileContent(
    tile: Vo2Tile,
    changeText: @Composable (change: Change, spoken: Boolean) -> String,
    onClick: (() -> Unit)?,
    modifier: Modifier,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val change = tile.change
    val changeLine = change?.let { changeText(it, false) }
    val spokenChange = change?.let { changeText(it, true) }
    // The estimate's own day: short on screen, the month spelled out for TalkBack.
    val dateLine = vo2DateLine(tile, DateSkeleton.DAY_MONTH)
    val description = vo2Spoken(tile, spokenChange)
    FitnessTile(
        label = stringResource(R.string.fitness_vo2max),
        glyph = MetricGlyph.Vo2Max,
        description = description,
        onClick = onClick,
        modifier = modifier,
    ) {
        val style = MaterialTheme.typography.headlineMedium.metricNumber()
        AutoSizeNumber(
            numberWithUnit(
                Format.integer(tile.estimate.rounded),
                stringResource(R.string.unit_vo2max),
                style,
                unitStyle = MaterialTheme.typography.labelLarge,
            ),
            style = style.copy(
                color = if (tile.stale) muted else MaterialTheme.colorScheme.onSurface,
            ),
        )
        if (tile.stale) {
            TileLine(dateLine)
        } else {
            if (change != null && changeLine != null) FitnessChangeLine(change, changeLine)
            TileLine(dateLine, small = true)
        }
    }
}

/** What TalkBack reads for [tile] with its change line [spokenChange]: value, change, whole date. */
@Composable
internal fun vo2Spoken(tile: Vo2Tile, spokenChange: String?): String = stringResource(
    R.string.fitness_vo2_a11y,
    Format.integer(tile.estimate.rounded),
    listOfNotNull(
        spokenChange.takeIf { !tile.stale },
        vo2DateLine(tile, DateSkeleton.DAY_MONTH_LONG),
    ).joinToString(". "),
)

/** The actual and the achievable age, each where Garmin gives it. */
@Composable
internal fun fitnessAgeLines(tile: FitnessAgeTile): List<String> = listOfNotNull(
    tile.actualAge?.let { stringResource(R.string.fitness_actual_age, it) },
    tile.achievable?.let { stringResource(R.string.fitness_achievable, it) },
)

/** What TalkBack reads for [tile]: the value, its [fitnessAgeLines], and an earlier day whole. */
@Composable
internal fun fitnessAgeSpoken(tile: FitnessAgeTile): String {
    val date = tile.from?.let { fitnessAgeDateLine(it, DateSkeleton.DAY_MONTH_LONG) }
    return pluralStringResource(
        R.plurals.fitness_age_a11y,
        tile.age,
        tile.age,
        (fitnessAgeLines(tile) + listOfNotNull(date)).joinToString(". "),
    )
}

@Composable
private fun FitnessAgeTileContent(
    tile: FitnessAgeTile,
    onClick: (() -> Unit)?,
    modifier: Modifier,
) {
    val lines = fitnessAgeLines(tile)
    // A value of an earlier day: its day, short on screen and with the month spelled out for
    // TalkBack, so it never reads as the shown day's.
    val dateLine = tile.from?.let { fitnessAgeDateLine(it, DateSkeleton.DAY_MONTH) }
    FitnessTile(
        label = stringResource(R.string.fitness_age),
        glyph = MetricGlyph.FitnessAge,
        description = fitnessAgeSpoken(tile),
        onClick = onClick,
        modifier = modifier,
    ) {
        val style = MaterialTheme.typography.headlineMedium.metricNumber()
        AutoSizeNumber(
            numberWithUnit(
                Format.integer(tile.age),
                stringResource(R.string.fitness_unit_years),
                style,
                unitStyle = MaterialTheme.typography.labelLarge,
            ),
            style = if (dateLine != null) {
                style.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                style
            },
        )
        // No colour: the comparison with the actual age is a fact, not a grade (ux-fitness-metrics.md 2.1).
        lines.forEachIndexed { i, line -> TileLine(line, small = i > 0) }
        dateLine?.let { TileLine(it, small = true) }
    }
}

/** "Updated 26 Nov": the day an earlier fitness age is from, written by [skeleton]. */
@Composable
internal fun fitnessAgeDateLine(day: LocalDate, skeleton: String): String =
    stringResource(R.string.fitness_age_updated, Format.date(day, skeleton))

@Composable
private fun FitnessTile(
    label: String,
    glyph: MetricGlyph,
    description: String,
    onClick: (() -> Unit)?,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    Column(
        modifier
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .viewTrendClickable(MaterialTheme.shapes.medium, onClick)
            .heightIn(min = 48.dp)
            .padding(SaltboardSpacing.s)
            // After the click, which it would clear: the visible unit symbol is never read.
            .clearAndSetSemantics { contentDescription = description },
        verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.numberToLabel),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
        ) {
            // The metric icon (design.md 10.1), decorative next to the label.
            MetricIcon(glyph, size = 18.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            if (onClick != null) TrendChevron(16.dp)
        }
        content()
    }
}

@Composable
private fun TileLine(text: String, small: Boolean = false) {
    Text(
        text,
        style = if (small) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * A fitness change as arrow + text in the trend colour ([Tone.Good] green, [Tone.Attention] amber, neutral grey);
 * the text always carries the number and the period, so colour is never the only cue.
 */
@Composable
fun FitnessChangeLine(change: Change, text: String, modifier: Modifier = Modifier) {
    val color = when (change.tone) {
        Tone.Good -> SaltboardTheme.colors.trendGood
        Tone.Attention -> SaltboardTheme.colors.trendWarn
        Tone.Neutral -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val direction = when (change.direction) {
        Direction.Up -> ChangeDirection.Up
        Direction.Down -> ChangeDirection.Down
        Direction.Same -> ChangeDirection.Same
    }
    ChangeIndicator(direction, text, color, modifier)
}

/**
 * The period a fitness change or chart covers: "30 days" (7D and 30D: fitness metrics change
 * slowly), "90 days", "a year" or "3 years", with the number through [Format].
 */
@Composable
fun fitnessPeriodText(range: DetailRange): String = when (range) {
    DetailRange.D7, DetailRange.D30 ->
        stringResource(R.string.fitness_period_30d, Format.integer(DetailRange.D30.days))

    DetailRange.D90 ->
        stringResource(R.string.fitness_period_90d, Format.integer(DetailRange.D90.days))

    DetailRange.Y1 -> stringResource(R.string.fitness_period_1y)

    DetailRange.All ->
        stringResource(R.string.fitness_period_all, Format.integer(HISTORY_YEARS))
}

/**
 * "1.7 in 90 days" / "About the same over 90 days" for a change over [range] (one decimal, the arrow is drawn by
 * [FitnessChangeLine]). [spoken] writes it for TalkBack: "1.7 higher in 90 days".
 */
@Composable
fun fitnessChangeText(change: Change, range: DetailRange, spoken: Boolean = false): String {
    val period = fitnessPeriodText(range)
    return if (change.direction == Direction.Same) {
        stringResource(R.string.fitness_change_same, period)
    } else {
        stringResource(R.string.fitness_change, fitnessChangeAmount(change, spoken), period)
    }
}

/**
 * How much a fitness value changed: "1.7" next to the drawn arrow, or, [spoken], with the arrow's
 * direction in words, "1.7 higher" or "1.7 lower".
 */
@Composable
fun fitnessChangeAmount(change: Change, spoken: Boolean): String {
    val amount = Format.decimal(abs(change.delta))
    return when {
        !spoken || change.direction == Direction.Same -> amount
        change.direction == Direction.Up -> stringResource(R.string.change_higher, amount)
        else -> stringResource(R.string.change_lower, amount)
    }
}

/**
 * The VO2max tile's date line with the estimate's day written by [skeleton]: "Updated 26 Nov ·
 * run", or "No new estimate since 26 Sep" when it is stale (the VO2max detail's wording).
 */
@Composable
internal fun vo2DateLine(tile: Vo2Tile, skeleton: String): String {
    val day = Format.date(tile.estimate.date, skeleton)
    if (tile.stale) return stringResource(R.string.fitness_vo2_stale, day)
    val sport = when (tile.estimate.sport) {
        Vo2Sport.Running -> R.string.fitness_sport_run
        Vo2Sport.Cycling -> R.string.fitness_sport_ride
    }
    return stringResource(R.string.fitness_updated, day, stringResource(sport))
}
