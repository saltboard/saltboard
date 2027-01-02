// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.stats.Change
import io.github.saltboard.core.stats.Direction
import io.github.saltboard.core.ui.Bidi
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalUnitSystem
import io.github.saltboard.core.ui.components.ChangeLine
import io.github.saltboard.core.ui.components.LastWeighInLine
import io.github.saltboard.core.ui.components.SaltboardHintCard
import io.github.saltboard.core.ui.components.SaltboardHintTone
import io.github.saltboard.core.ui.components.SaltboardOpenGarminConnectButton
import io.github.saltboard.core.ui.formatValue
import io.github.saltboard.core.ui.haptics.linkOut
import io.github.saltboard.core.ui.openGarminConnectApp
import io.github.saltboard.core.ui.signed
import io.github.saltboard.core.ui.spokenDuration
import io.github.saltboard.core.ui.spokenList
import io.github.saltboard.core.ui.spokenParts
import io.github.saltboard.core.ui.titleRes
import io.github.saltboard.core.ui.unitOf
import io.github.saltboard.data.repository.WeighInSearch
import java.time.LocalDate
import kotlin.math.abs

/**
 * "Why is ‹metric› empty?" (docs/ux-empty-states.md section 6): a neutral, factual card for a
 * metric without any value in the shown year, with Open Garmin Connect. Never advice.
 */
@Composable
internal fun WhyEmptyCard(metric: DetailMetric) {
    val body = whyEmptyRes(metric) ?: return
    SaltboardHintCard(
        title = stringResource(R.string.metric_why_empty_title, stringResource(metric.titleRes())),
        body = stringResource(body),
        icon = Icons.Outlined.Info,
        tone = SaltboardHintTone.Neutral,
    ) { SaltboardOpenGarminConnectButton(linkOut { openGarminConnectApp(it) }) }
}

/** The body of the "why" card, or null for metrics without one. */
@StringRes
private fun whyEmptyRes(metric: DetailMetric): Int? = when (metric) {
    DetailMetric.Hrv -> R.string.metric_why_empty_hrv
    DetailMetric.Spo2 -> R.string.metric_why_empty_spo2
    DetailMetric.Sleep -> R.string.metric_why_empty_sleep
    DetailMetric.Weight -> R.string.metric_why_empty_weight
    DetailMetric.Vo2Max -> R.string.metric_why_empty_vo2max
    DetailMetric.FitnessAge -> R.string.metric_why_empty_fitness_age
    else -> null
}

/**
 * The head of a metric with one value a day ([DayHero]): the value with its unit, then the weigh-in
 * it is from or its two parts, why there is none, Garmin's word for it, or how it stands to the
 * usual.
 */
@Composable
internal fun DailyHero(state: MetricDetailUiState) {
    val metric = state.metric
    val hero = state.dayHero(LocalUnitSystem.current)
    val gap = hero.gap?.let { heroGapText(it) }
    val qualifier = hero.qualifier?.let { stringResource(it) }
    val usual = hero.usual?.let { usualLine(metric, it) }
    // Units as words for TalkBack ("80.4 kilograms", design.md 8), never the symbol. Without a
    // value and a reason for the gap the value is still loading.
    val spokenDay = hero.value?.let { state.spokenDay(it, hero.parts) } ?: spokenParts(
        state.spokenTitle(),
        gap ?: stringResource(R.string.metric_loading_value),
    )
    val spokenWeighIn = hero.weighIn?.let { weightHeroLines(it, state.today, spoken = true) }
    val spoken = listOf(spokenDay) +
        spokenWeighIn.orEmpty() + listOfNotNull(qualifier, usual?.spoken)
    DetailHero(spokenList(spoken)) {
        HeroValue(
            hero.value?.let { formatValue(metric, it) },
            unitOf(metric),
            muted = hero.weighIn?.outOfDate == true,
        )
        hero.weighIn?.let { WeighInLines(it, state.today) }
        PartsLines(metric, hero)
        when {
            state.weightHeroLine == WeightHeroLine.Loading -> WeighInLinePlaceholder()
            gap != null -> HeroNote(gap)
            qualifier != null -> HeroNote(qualifier)
            usual != null -> HeroUsual(usual)
        }
    }
}

/** A metric in two parts: both of the day, and that a running day has only some of them so far. */
@Composable
private fun PartsLines(metric: DetailMetric, hero: DayHero) {
    hero.parts?.let { HeroNote(partsText(metric, it)) }
    if (hero.soFar) HeroNote(stringResource(R.string.trends_today_so_far))
}

/** Weight: the weigh-in's own date, never implying it is the selected day, and its composition. */
@Composable
private fun WeighInLines(weighIn: HeroWeighIn, today: LocalDate) {
    weightHeroLines(weighIn, today).forEachIndexed { i, line ->
        // The history icon marks an out-of-date weigh-in on its date line only.
        LastWeighInLine(line, i == 0 && weighIn.outOfDate, MaterialTheme.typography.labelLarge)
    }
}

/**
 * [Usual] in words and, with hours in words, as TalkBack reads it ([spoken]); [change] draws its
 * arrow, null while the usual is still being learned.
 */
internal class UsualLine(val text: String, val spoken: String, val change: Change?)

/** The words of [usual] for a value of [metric]. */
@Composable
internal fun usualLine(metric: DetailMetric, usual: Usual): UsualLine = when (usual) {
    is Usual.Known -> UsualLine(
        text = changeVsUsualText(usual) { formatValue(metric, it) },
        spoken = changeVsUsualText(usual, spoken = true) {
            if (metric == DetailMetric.Sleep) spokenDuration(it * 3600) else formatValue(metric, it)
        },
        change = usual.change,
    )

    Usual.Learning -> stringResource(R.string.metric_building_baseline).let {
        UsualLine(it, it, change = null)
    }
}

/** [line] under the number, with the arrow of its change. */
@Composable
internal fun HeroUsual(line: UsualLine) {
    if (line.change != null) ChangeLine(line.change, line.text) else HeroNote(line.text)
}

/** The reason line under a "—" hero (docs/ux-empty-states.md section 6). */
@Composable
internal fun heroGapText(gap: HeroGap): String = when (gap) {
    HeroGap.NotSyncedYet -> stringResource(R.string.metric_gap_not_synced)

    HeroGap.NoReadingDay -> stringResource(R.string.metric_gap_no_reading_day)

    HeroGap.NoReadingNight -> stringResource(R.string.metric_gap_no_reading_night)

    HeroGap.Offline -> stringResource(R.string.metric_gap_offline)

    HeroGap.NotLoaded -> stringResource(R.string.reason_not_loaded)

    HeroGap.NoWeighIns -> pluralStringResource(
        R.plurals.weight_none_years,
        WeighInSearch.LOOK_BACK_YEARS,
        WeighInSearch.LOOK_BACK_YEARS,
    )

    HeroGap.WeighInsNotLoaded -> stringResource(R.string.weight_load_failed)
}

/**
 * "+8 · higher than your usual (50)", or only the words when it is the same as usual; [write]
 * writes a value of the metric. [spoken] writes it for TalkBack: "8, higher than your usual (50)",
 * without the sign, which the words say.
 */
@Composable
private fun changeVsUsualText(
    usual: Usual.Known,
    spoken: Boolean = false,
    write: @Composable (Double) -> String,
): String {
    val change = usual.change
    val usualText = write(usual.mean).let { if (spoken) it else Bidi.inSentence(it) }
    val word = when (change.direction) {
        Direction.Up -> stringResource(R.string.metric_above_usual, usualText)
        Direction.Down -> stringResource(R.string.metric_below_usual, usualText)
        Direction.Same -> stringResource(R.string.metric_same_as_usual, usualText)
    }
    val size = abs(change.delta)
    val number = if (change.isPercent) Format.integer(size) + "%" else write(size)
    return when {
        change.direction == Direction.Same -> word
        spoken -> spokenParts(number, word)
        else -> "${Bidi.inSentence(signed(change.delta, number))} · $word"
    }
}
