// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.ui.activityTypeLabel
import io.github.saltboard.core.ui.session.HERO_VALUES
import io.github.saltboard.core.ui.session.HeroScope
import io.github.saltboard.core.ui.session.HeroValue
import io.github.saltboard.core.ui.session.SessionHero
import io.github.saltboard.core.ui.session.SessionMetric
import io.github.saltboard.core.ui.session.SessionMetricKind
import io.github.saltboard.core.ui.session.heroMetrics
import io.github.saltboard.core.ui.session.label
import io.github.saltboard.core.ui.session.labelWith
import io.github.saltboard.core.ui.session.metricUnit
import io.github.saltboard.core.ui.session.spokenMetric
import io.github.saltboard.core.ui.spokenParts

/**
 * The numbers of the strong card and those of the card at the end: together every number of the
 * whole activity or of one lap, wave or interval, each once.
 *
 * @property metrics the strong card of the whole activity: what the share image chooses.
 * @property shown the strong card of one entry, which the share image does not know: its first
 *   stats.
 * @property rest the other stats.
 */
data class DetailNumbers(
    val metrics: List<SessionMetric>,
    val shown: List<StatItem>,
    val rest: List<StatItem>,
)

/** The numbers of [scope]; null = the whole activity. */
fun ActivityDetailUi.detailNumbers(scope: RunScope?): DetailNumbers {
    if (scope != null) {
        val first = 1 + HERO_VALUES
        return DetailNumbers(emptyList(), scope.stats.take(first), scope.stats.drop(first))
    }
    val hero = metrics.heroMetrics()
    val waves = hero.any { it.kind == SessionMetricKind.Waves }
    val covered = hero.flatMap { it.kind.statLabels(waves) }.toSet()
    return DetailNumbers(
        metrics = hero,
        shown = emptyList(),
        rest = stats.filter { it.label !in covered } + runs?.totals.orEmpty(),
    )
}

/**
 * The stats that say the same as this number of the strong card. With [waves] its speed is the best
 * one on a wave: the top speed of the whole recording, often the boat's, is a number of its own.
 */
private fun SessionMetricKind.statLabels(waves: Boolean): Set<Int> = when (this) {
    SessionMetricKind.Distance -> setOf(
        R.string.act_stat_distance,
        R.string.act_stat_distance_approx,
    )

    SessionMetricKind.Duration -> setOf(R.string.act_stat_duration, R.string.act_stat_session_time)

    SessionMetricKind.AvgPace, SessionMetricKind.Pace100 -> setOf(R.string.act_stat_avg_pace)

    SessionMetricKind.MaxSpeed -> if (waves) emptySet() else setOf(R.string.act_stat_max_speed)

    SessionMetricKind.Pace500,
    SessionMetricKind.AvgSpeed,
    SessionMetricKind.AvgHr,
    SessionMetricKind.MaxHr,
    SessionMetricKind.ElevGain,
    SessionMetricKind.Calories,
    SessionMetricKind.MovingTime,
    -> setOf(label)

    SessionMetricKind.Intervals,
    SessionMetricKind.Waves,
    SessionMetricKind.LongestWave,
    SessionMetricKind.RidingTime,
    -> emptySet()
}

/**
 * The strong card of the activity, or of the entry of [scopes] that is [selected]. A number that
 * has an explanation (a heart rate in water, a climb in palms) opens it. Nothing for an activity
 * without any number.
 */
@Composable
internal fun DetailHero(
    ui: ActivityDetailUi,
    scopes: ScopeSet?,
    selected: RunScope?,
    surfArt: Boolean,
    modifier: Modifier = Modifier,
) {
    val numbers = ui.detailNumbers(selected)
    var explained by rememberSaveable { mutableStateOf<Int?>(null) }
    val explain: (StatItem) -> (() -> Unit)? = { item ->
        { explained = item.label }.takeIf { item.hasInfoSheet(surfArt) }
    }
    val waves = numbers.metrics.any { it.kind == SessionMetricKind.Waves }
    val values = numbers.metrics.map { metric ->
        val same = metric.kind.statLabels(waves)
        val stat = ui.stats.firstOrNull { it.label in same }
        metricValue(ui, metric, stat, waves, stat?.let(explain))
    } + numbers.shown.map { item ->
        val label = stringResource(item.label)
        HeroValue(
            label = label,
            number = item.value.number,
            unit = item.value.unit,
            spoken = spokenTile(item),
            onInfo = explain(item),
        )
    }
    if (values.isEmpty()) return
    SessionHero(
        typeKey = ui.typeKey,
        scope = heroScope(ui, scopes, selected),
        values = values,
        modifier = modifier,
    )
    explained?.let { label ->
        val item = (selected?.stats ?: ui.stats).firstOrNull { it.label == label }
        item?.let { StatInfoSheet(it, surfArt) { explained = null } }
    }
}

@Composable
private fun metricValue(
    ui: ActivityDetailUi,
    metric: SessionMetric,
    stat: StatItem?,
    waves: Boolean,
    onInfo: (() -> Unit)?,
): HeroValue {
    val label = stringResource(heroLabel(metric.kind, stat, waves))
    val spoken = spokenMetric(metric, ui.numbers)
    val count = metric.kind == SessionMetricKind.Waves
    val caveat = stat?.let { statCaveat(it) }
    return HeroValue(
        label = label.takeUnless { count },
        number = metric.number,
        unit = metricUnit(metric),
        spoken = spokenParts(label.takeUnless { count }, spoken, caveat),
        onInfo = onInfo,
    )
}

/** The label of a number: the stat's own where there is one ("Distance (approx.)"). */
@StringRes
private fun heroLabel(kind: SessionMetricKind, stat: StatItem?, waves: Boolean): Int = when {
    kind == SessionMetricKind.MaxSpeed -> kind.labelWith(waves)
    kind == SessionMetricKind.LongestWave -> R.string.joined_longest_wave
    kind == SessionMetricKind.Duration -> R.string.act_stat_duration
    else -> stat?.label ?: kind.label
}

/**
 * The first lines of the strong card: the sport with "Whole run · 9 laps" under it, or "Lap 3 of 9
 * · Fastest" with its time of day. Both have two lines, so choosing moves nothing.
 */
@Composable
private fun heroScope(ui: ActivityDetailUi, scopes: ScopeSet?, selected: RunScope?): HeroScope {
    val sport = activityTypeLabel(ui.typeKey)
    if (scopes == null) return HeroScope(sport, detail = null, spoken = sport)
    val text = scopeText(scopes, selected)
    return if (selected == null) {
        HeroScope(sport, text.title, spoken = spokenParts(sport, text.spoken))
    } else {
        HeroScope(text.title, text.detail.orEmpty(), text.spoken)
    }
}
