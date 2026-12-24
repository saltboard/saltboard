// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.stats.Change
import io.github.saltboard.core.stats.Direction
import io.github.saltboard.core.stats.Tone
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalUnitSystem
import io.github.saltboard.core.ui.art.MetricIcon
import io.github.saltboard.core.ui.art.glyph
import io.github.saltboard.core.ui.components.LastWeighInLine
import io.github.saltboard.core.ui.components.SaltboardHintCard
import io.github.saltboard.core.ui.components.SaltboardHintTone
import io.github.saltboard.core.ui.components.SaltboardOpenGarminConnectButton
import io.github.saltboard.core.ui.components.SaltboardShape
import io.github.saltboard.core.ui.components.saltboardShape
import io.github.saltboard.core.ui.formatValue
import io.github.saltboard.core.ui.openGarminConnectApp
import io.github.saltboard.core.ui.signed
import io.github.saltboard.core.ui.spokenDuration
import io.github.saltboard.core.ui.spokenMetricValue
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.metricNumber
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.core.ui.titleRes
import io.github.saltboard.core.ui.unitOf
import io.github.saltboard.data.error.GarminException
import kotlin.math.abs

/**
 * "Why is ‹metric› empty?" (docs/ux-empty-states.md section 6): a neutral, factual card for a
 * metric without any value in the shown year, with Open Garmin Connect. Never advice.
 */
@Composable
internal fun WhyEmptyCard(metric: DetailMetric) {
    val body = whyEmptyRes(metric) ?: return
    val context = LocalContext.current
    SaltboardHintCard(
        title = stringResource(R.string.metric_why_empty_title, stringResource(metric.titleRes())),
        body = stringResource(body),
        icon = Icons.Outlined.Info,
        tone = SaltboardHintTone.Neutral,
    ) { SaltboardOpenGarminConnectButton({ openGarminConnectApp(context) }) }
}

/** The body of the "why" card, or null for metrics every Garmin watch records. */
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

// ---------------------------------------------------------------- hero

/**
 * The metric's icon (design.md 10.1) at the start of the hero: the duo-tone glyph in
 * `onSecondaryContainer` on a 48 dp `Cookie9Sided` in `secondaryContainer`, like the activity
 * glyph. Decorative: the hero's own description names the metric.
 */
@Composable
private fun HeroGlyph(metric: DetailMetric) {
    Box(
        Modifier
            .size(48.dp)
            .clip(saltboardShape(SaltboardShape.Cookie9))
            .background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        MetricIcon(metric.glyph, tint = MaterialTheme.colorScheme.onSecondaryContainer, duo = true)
    }
}

/**
 * The hero row: the metric's glyph, the selected day's value with its lines and, when the Weight
 * hero's backwards search failed, its Retry ([onRetryWeighIn]) at the end. Retry is its own
 * button beside the hero's merged node, and no taller than the hero, so the hero keeps its height.
 */
@Composable
internal fun HeroRow(state: MetricDetailUiState, onRetryWeighIn: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.m),
    ) {
        HeroGlyph(state.metric)
        Box(Modifier.weight(1f)) { Hero(state) }
        if (state.weightHeroLine == WeightHeroLine.Failed) WeighInRetryButton(onRetryWeighIn)
    }
}

@Composable
private fun Hero(state: MetricDetailUiState) {
    if (state.metric.isFitnessEstimate) {
        FitnessHero(state)
        return
    }
    val metric = state.metric
    // Counters show 0 for a day Garmin answered for; measurements show "—" and say why
    // (docs/ux-empty-states.md section 6).
    val dayLoaded = !state.historyLoading && state.failedChunks == 0 && state.error == null
    // Weight: the latest weigh-in on or before the selected day (LatestWeighIn).
    val weighIn = if (metric == DetailMetric.Weight) {
        MetricDetailMath.heroWeighIn(
            state.weighIns,
            state.date,
            metric.displayFactor(LocalUnitSystem.current),
        )
    } else {
        null
    }
    val value = MetricEmptyRules.heroValue(metric, heroValue(state, weighIn), dayLoaded)
    val outOfDate = weighIn?.outOfDate == true
    val baseline = MetricDetailMath.baseline(state.history.primary, state.date)
    val qualifier = qualifierText(state, value)
    // Weight: what stands under the value when there is no weigh-in (loading, none, failed).
    val weightLine = state.weightHeroLine
    val gap = heroGapLine(state, value, weightLine)
    // Weight: the weigh-in's own date (never implying it is the selected day) and its composition.
    val weightLines = if (weighIn != null && value != null) {
        weightHeroLines(weighIn, state.today)
    } else {
        emptyList()
    }
    // Units as words for TalkBack ("80.4 kilograms", design.md 8), never the symbol. Without a
    // value and a reason for the gap the value is still loading ([heroGapLine]).
    val spokenValue = value?.let { spokenMetricValue(metric, it) }
        ?: gap ?: stringResource(R.string.metric_loading_value)
    // The line under the value when there is no word of Garmin's: against the usual, or why not.
    val change = MetricDetailMath.changeVsUsual(metric, value, baseline)
        .takeIf { gap == null && qualifier == null && value != null }
    val usualLine = when {
        gap != null || qualifier != null || value == null -> null

        change != null && baseline != null ->
            changeVsUsualText(change, baseline.mean) { formatValue(metric, it) }

        usesBaseline(metric) -> stringResource(R.string.metric_building_baseline)

        else -> null
    }
    // The same line for TalkBack: hours in words where the usual is a duration.
    val spokenUsualLine =
        if (metric == DetailMetric.Sleep && change != null && baseline != null) {
            changeVsUsualText(change, baseline.mean) { spokenDuration(it * 3600) }
        } else {
            usualLine
        }
    val spokenWeightLines = if (weighIn != null && value != null) {
        weightHeroLines(weighIn, state.today, spoken = true)
    } else {
        emptyList()
    }
    val description = buildList {
        add(stringResource(metric.titleRes()))
        add(spokenValue)
        addAll(spokenWeightLines)
        qualifier?.let { add(it) }
        spokenUsualLine?.let { add(it) }
    }.joinToString(", ")
    Column(
        // One text with everything the hero shows: its children's symbols are never read (#278).
        modifier = Modifier.fillMaxWidth().clearAndSetSemantics {
            liveRegion = LiveRegionMode.Polite
            contentDescription = description
        },
        verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.numberToLabel),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs)) {
            Text(
                value?.let { formatValue(metric, it) }
                    ?: stringResource(R.string.today_value_missing),
                style = MaterialTheme.typography.displaySmall.metricNumber(),
                // Unknown (`—`) or an out-of-date weigh-in: muted, never a value of today.
                color = if (value == null || outOfDate) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.alignByBaseline(),
            )
            unitOf(metric)?.takeIf { value != null }?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.alignByBaseline(),
                )
            }
        }
        weightLines.forEachIndexed { i, line ->
            // The history icon marks an out-of-date weigh-in on its date line only.
            LastWeighInLine(line, i == 0 && outOfDate, MaterialTheme.typography.labelLarge)
        }
        if (weightLine == WeightHeroLine.Loading) {
            WeighInLinePlaceholder()
        } else if (gap != null) {
            Text(
                gap,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else if (qualifier != null) {
            Text(
                qualifier,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else if (usualLine != null) {
            if (change != null) {
                ChangeVsUsual(change, usualLine)
            } else {
                Text(
                    usualLine,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * The line under a "—" hero: the Weight hero's own words ([weightGapText]) when its search found
 * none or failed, else the usual reason (docs/ux-empty-states.md section 6); none while the value
 * loads or when there is a value.
 */
@Composable
private fun heroGapLine(
    state: MetricDetailUiState,
    value: Double?,
    weight: WeightHeroLine?,
): String? = when {
    weight == WeightHeroLine.None || weight == WeightHeroLine.Failed -> weightGapText(weight)

    value != null || state.historyLoading || weight == WeightHeroLine.Loading -> null

    else -> heroGapText(
        MetricEmptyRules.heroGap(
            state.metric,
            state.date,
            state.today,
            offline = state.error is GarminException.Network,
        ),
    )
}

/** The reason line under a "—" hero (docs/ux-empty-states.md section 6). */
@Composable
private fun heroGapText(gap: HeroGap): String = stringResource(
    when (gap) {
        HeroGap.NotSyncedYet -> R.string.metric_gap_not_synced
        HeroGap.NoReadingDay -> R.string.metric_gap_no_reading_day
        HeroGap.NoReadingNight -> R.string.metric_gap_no_reading_night
        HeroGap.Offline -> R.string.metric_gap_offline
    },
)

private fun heroValue(state: MetricDetailUiState, weighIn: HeroWeighIn?): Double? =
    when (state.metric) {
        DetailMetric.Weight -> weighIn?.weight
        else -> state.history.primary[state.date]
    }

internal fun usesBaseline(metric: DetailMetric) = metric !in setOf(
    DetailMetric.Hrv,
    DetailMetric.Sleep,
    DetailMetric.Stress,
    DetailMetric.Weight,
) &&
    !metric.isFitnessEstimate

/** Garmin's own word where one exists (health.md: trust Garmin's classifications). */
@Composable
private fun qualifierText(state: MetricDetailUiState, value: Double?): String? =
    when (state.metric) {
        DetailMetric.Hrv -> when (state.history.labels[state.date]?.uppercase()) {
            "BALANCED" -> stringResource(R.string.hrv_balanced)
            "UNBALANCED" -> stringResource(R.string.hrv_unbalanced)
            "LOW" -> stringResource(R.string.hrv_low)
            "POOR" -> stringResource(R.string.hrv_poor)
            else -> if (value != null) stringResource(R.string.hrv_building) else null
        }

        DetailMetric.Sleep -> when (state.history.labels[state.date]?.uppercase()) {
            "EXCELLENT" -> stringResource(R.string.metric_sleep_excellent)
            "GOOD" -> stringResource(R.string.metric_sleep_good)
            "FAIR" -> stringResource(R.string.metric_sleep_fair)
            "POOR" -> stringResource(R.string.metric_sleep_poor)
            else -> null
        }

        DetailMetric.Stress -> value?.let {
            stringResource(
                when {
                    it <= 25 -> R.string.trends_stress_rest
                    it <= 50 -> R.string.trends_stress_low
                    it <= 75 -> R.string.trends_stress_medium
                    else -> R.string.trends_stress_high
                },
            )
        }

        else -> null
    }

/**
 * "+8 · higher than your usual (50)", or only the words when it is the same as usual; [write]
 * writes a value of the metric.
 */
@Composable
private fun changeVsUsualText(
    change: Change,
    usual: Double,
    write: @Composable (Double) -> String,
): String {
    val usualText = write(usual)
    val word = when (change.direction) {
        Direction.Up -> stringResource(R.string.metric_above_usual, usualText)
        Direction.Down -> stringResource(R.string.metric_below_usual, usualText)
        Direction.Same -> stringResource(R.string.metric_same_as_usual, usualText)
    }
    val number = if (change.isPercent) {
        signed(
            change.delta,
            Format.integer(abs(change.delta)) + "%",
        )
    } else {
        signed(change.delta, write(abs(change.delta)))
    }
    return if (change.direction == Direction.Same) word else "$number · $word"
}

/** The arrow and the [text] ([changeVsUsualText]) of [change], in its tone's colour. */
@Composable
private fun ChangeVsUsual(change: Change, text: String) {
    val color = when (change.tone) {
        Tone.Good -> SaltboardTheme.colors.trendGood
        Tone.Attention -> SaltboardTheme.colors.trendWarn
        Tone.Neutral -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
    ) {
        Icon(
            when (change.direction) {
                Direction.Up -> Icons.Filled.ArrowUpward
                Direction.Down -> Icons.Filled.ArrowDownward
                Direction.Same -> Icons.Filled.Remove
            },
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text,
            style = MaterialTheme.typography.labelLarge.tabularNumbers(),
            color = color,
        )
    }
}

// ---------------------------------------------------------------- day chart
