// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import io.github.saltboard.core.metric.outingTotals
import io.github.saltboard.core.metric.sessionNumbers
import io.github.saltboard.core.ui.session.SessionMetric
import io.github.saltboard.core.ui.session.SessionMetricKind
import io.github.saltboard.core.ui.session.sessionMetrics
import io.github.saltboard.core.ui.session.waveCount
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.fit.GarminProducts
import io.github.saltboard.data.model.ActivityRuns
import io.github.saltboard.data.model.ActivitySummary
import io.github.saltboard.data.model.GarminProductNames
import io.github.saltboard.data.repository.JoinedSession
import io.github.saltboard.data.repository.PartState
import io.github.saltboard.data.repository.SessionLoad

/*
 * The share image of joined sessions (docs/ux-activity-extras.md 3.5): the totals of the outing,
 * and one part per session. Pure logic, unit-tested.
 */

/**
 * One of the joined sessions on the image: its own values of the hero metric and of the time
 * ([metrics], at most two), and for the strip its [seconds] with the pauses and the
 * [breakSeconds] until the next part. Both null when not known.
 */
data class SharePart(
    val state: PartState,
    val metrics: List<SessionMetric> = emptyList(),
    val seconds: Double? = null,
    val breakSeconds: Double? = null,
)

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
        .map { ActivityRuns.swimUnit(it.activity.typeKey, it.fit, units) }.distinct()
    // While a part is missing, the others still say which totals the image will show.
    val counted = loaded.filterNotNull().let { all -> all.filter { it.complete }.ifEmpty { all } }
    val totals = sessionMetrics(
        first.typeKey,
        outingTotals(counted.map { sessionNumbers(it.activity, it.fit) }),
        pools.singleOrNull() ?: ActivityRuns.swimUnit(first.typeKey, null, units),
        units,
    )
    val complete = sessions.all { it.state == PartState.Ready }
    fun total(metric: SessionMetric) = if (complete) metric else metric.copy(number = NO_TOTAL)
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
        timeOfDay = shareLight(sessions.mapNotNull { it.shareTime }, outingPlace(loaded, ready)),
        parts = sessions.mapIndexed { i, session ->
            val next = sessions.getOrNull(i + 1)?.span
            SharePart(
                state = session.state,
                metrics = if (session.state == PartState.Ready) {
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

/** Where the outing began: the start of the first of the [loaded] sessions that has a position. */
private fun outingPlace(loaded: List<SessionLoad.Ready?>, ready: List<ShareContent>): LatLon? =
    loaded.filterNotNull().zip(ready).firstNotNullOfOrNull { (session, content) ->
        startPlace(session.activity.summaryDTO ?: ActivitySummary(), content.tracks.single())
    }

/** The value every part has in common; null when one differs or is not loaded. */
private fun shared(parts: List<ShareContent?>, value: (ShareContent) -> String?): String? =
    parts.map { it?.let(value) }.distinct().singleOrNull()

/**
 * A part's own value of the image's [hero] and the time that goes with it, so the parts add up to
 * the totals above them: the riding time beside waves, else the duration.
 */
private fun partMetrics(part: ShareContent, hero: SessionMetricKind?): List<SessionMetric> {
    val own = (listOfNotNull(part.hero) + part.metrics).associateBy { it.kind }
    val waves = hero == SessionMetricKind.Waves
    val main = own[hero] ?: if (waves) waveCount(0) else null
    val time = own[if (waves) SessionMetricKind.RidingTime else SessionMetricKind.Duration]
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
