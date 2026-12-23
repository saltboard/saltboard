// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import io.github.saltboard.core.metric.SessionSpan
import io.github.saltboard.core.metric.outingTotals
import io.github.saltboard.core.metric.span
import io.github.saltboard.core.units.LengthUnit
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.fit.GarminProductNames
import io.github.saltboard.data.fit.GarminProducts
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivityRuns

/*
 * The share image of joined sessions (docs/ux-activity-extras.md 3.5): the totals of the outing,
 * and one part per session. Pure logic, unit-tested.
 */

/** What a part of the image shows; a part that is not [Ready] stops the image from being shared. */
enum class SharePartState { Ready, Loading, Missing }

/**
 * One of the joined sessions on the image: its own values of the hero metric and of the time
 * ([metrics], at most two), and for the strip its [seconds] with the pauses and the
 * [breakSeconds] until the next part. Both null when not known.
 */
data class SharePart(
    val state: SharePartState,
    val metrics: List<ShareMetric> = emptyList(),
    val seconds: Double? = null,
    val breakSeconds: Double? = null,
)

/** A joined session: how far it has [load]ed, and its row in the day's activity list, if known. */
data class JoinedSession(val load: SessionLoad, val listed: ActivityListItem? = null) {
    val span: SessionSpan?
        get() = (load as? SessionLoad.Ready)?.activity?.summaryDTO?.span ?: listed?.span

    val state: SharePartState
        get() = when {
            load == SessionLoad.Loading -> SharePartState.Loading
            load is SessionLoad.Ready && load.complete -> SharePartState.Ready
            else -> SharePartState.Missing
        }
}

/** Stands for a total that waits for a part, so a smaller number never passes as the total. */
private const val NO_TOTAL = "–"

/**
 * The content of one image for [sessions], in the order they were recorded; at least one has to be
 * loaded. What cannot be said of all of them (name, place, watch model) is left out.
 */
fun joinedShareContent(
    sessions: List<JoinedSession>,
    units: UnitSystem = UnitSystem.Metric,
    productNames: GarminProductNames = GarminProducts,
): ShareContent {
    val loaded = sessions.map { it.load as? SessionLoad.Ready }
    val each = loaded.map { s ->
        s?.let { buildShareContent(it.activity, it.details, it.fit, units, productNames) }
    }
    val ready = each.filterNotNull()
    val first = ready.first()
    val pools = loaded.filterNotNull()
        .map { ActivityRuns.swimUnit(it.activity.typeKey, it.fit) }.distinct()
    // While a part is missing, the others still say which totals the image will show.
    val counted = loaded.filterNotNull().let { all -> all.filter { it.complete }.ifEmpty { all } }
    val totals = shareMetrics(
        first.typeKey,
        outingTotals(counted.map { sessionNumbers(it.activity, it.fit) }),
        pools.singleOrNull() ?: LengthUnit.Meters,
        units,
    )
    val complete = sessions.all { it.state == SharePartState.Ready }
    fun total(metric: ShareMetric) = if (complete) metric else metric.copy(number = NO_TOTAL)
    return first.copy(
        name = shared(each) { it.name },
        place = shared(each) { it.place },
        hero = totals.hero?.let(::total),
        metrics = totals.others.map(::total),
        tracks = each.map { it?.tracks?.single().orEmpty() },
        runStarts = emptyList(),
        deviceModel = shared(each) { it.deviceModel },
        notFromGarmin = ready.any { it.notFromGarmin },
        sweatMl = null,
        parts = sessions.mapIndexed { i, session ->
            val next = sessions.getOrNull(i + 1)?.span
            SharePart(
                state = session.state,
                metrics = if (session.state == SharePartState.Ready) {
                    partMetrics(checkNotNull(each[i]), totals.hero?.kind)
                } else {
                    emptyList()
                },
                seconds = session.span?.elapsedSeconds,
                breakSeconds = next?.let { session.span?.breakBefore(it) },
            )
        },
    )
}

/** The value every part has in common; null when one differs or is not loaded. */
private fun shared(parts: List<ShareContent?>, value: (ShareContent) -> String?): String? =
    parts.map { it?.let(value) }.distinct().singleOrNull()

/**
 * A part's own value of the image's [hero] and the time that goes with it, so the parts add up to
 * the totals above them: the time on the water beside waves, else the duration.
 */
private fun partMetrics(part: ShareContent, hero: ShareMetricKind?): List<ShareMetric> {
    val own = (listOfNotNull(part.hero) + part.metrics).associateBy { it.kind }
    val waves = hero == ShareMetricKind.Waves
    val main = own[hero] ?: if (waves) waveCount(0) else null
    val time = own[if (waves) ShareMetricKind.OnTheWater else ShareMetricKind.Duration]
    return listOfNotNull(main, time).distinct()
}

/** Shortest part and shortest break of the strip, as shares of the longest part. */
private const val MIN_PART_SHARE = 0.2
private const val MIN_BREAK_SHARE = 0.12

/**
 * The strip under the metrics as widths: part, break, part, …, relative to the longest part (1).
 * True to scale, except that a short part or break stays visible and a long break (sessions
 * joined by hand can be hours apart) is never wider than the longest part.
 */
fun shareStrip(parts: List<SharePart>): List<Float> {
    val longest = parts.maxOfOrNull { it.seconds ?: 0.0 }?.takeIf { it > 0.0 }
    return parts.flatMapIndexed { i, part ->
        val length = if (longest == null) 1.0 else (part.seconds ?: longest) / longest
        val pause = if (longest == null) 0.0 else (part.breakSeconds ?: 0.0) / longest
        listOfNotNull(
            length.coerceIn(MIN_PART_SHARE, 1.0).toFloat(),
            pause.coerceIn(MIN_BREAK_SHARE, 1.0).toFloat().takeIf { i < parts.lastIndex },
        )
    }
}
