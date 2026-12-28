// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.joined

import io.github.saltboard.core.metric.OutingBests
import io.github.saltboard.core.metric.SessionNumbers
import io.github.saltboard.core.metric.SessionSpan
import io.github.saltboard.core.metric.SessionSport
import io.github.saltboard.core.metric.numbers
import io.github.saltboard.core.metric.outingBests
import io.github.saltboard.core.metric.outingTotals
import io.github.saltboard.core.metric.sessionNumbers
import io.github.saltboard.core.ui.map.TrackGeometry
import io.github.saltboard.core.ui.session.HERO_VALUES
import io.github.saltboard.core.ui.session.SessionMetric
import io.github.saltboard.core.ui.session.SessionMetricKind
import io.github.saltboard.core.ui.session.SessionMetrics
import io.github.saltboard.core.ui.session.isMaximum
import io.github.saltboard.core.ui.session.sessionMetrics
import io.github.saltboard.core.ui.session.waveCount
import io.github.saltboard.core.units.LengthUnit
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.fit.GarminProducts
import io.github.saltboard.data.model.ActivityRuns
import io.github.saltboard.data.model.GarminProductNames
import io.github.saltboard.data.repository.JoinedSession
import io.github.saltboard.data.repository.PartState
import io.github.saltboard.data.repository.SessionLoad
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

/*
 * What the joined view shows (docs/ux-activity-extras.md 3.6). Pure logic, unit-tested. The totals
 * and the choice of numbers are those of the share image (core/metric, core/ui/session).
 */

/** Stands for a number that is not known, or not yet: a smaller total never passes as the total. */
internal const val NO_VALUE = "–"

/** One joined session: its [numbers], and what the view says about them. */
data class JoinedPart(
    val id: Long,
    val state: PartState,
    val typeKey: String,
    val name: String?,
    /** Start and end on the clock of the place. */
    val start: LocalDateTime?,
    val end: LocalDateTime?,
    val span: SessionSpan?,
    val numbers: SessionNumbers,
    val metrics: SessionMetrics,
    /** Valid GPS points; empty without any. */
    val points: List<Pair<Double, Double>>,
    /** The summary promises a track. */
    val hasGps: Boolean,
    val heartRate: PartHeartRate,
    val deviceModel: String?,
    val notFromGarmin: Boolean,
    val swimUnit: LengthUnit?,
)

/**
 * A number of the whole or of one part: the [metric] as written, the [numbers] TalkBack reads it
 * from, and for a maximum of the whole the [part] (index) it comes from.
 */
data class JoinedValue(
    val metric: SessionMetric,
    val numbers: SessionNumbers,
    val part: Int? = null,
) {
    val known: Boolean get() = metric.number != NO_VALUE
}

/** A break between two parts: how long, and its start and end on the clock of the place. */
data class JoinedBreak(val seconds: Double, val from: LocalDateTime?, val to: LocalDateTime?)

/** Everything the joined view shows. */
data class JoinedUi(
    val typeKey: String,
    /** The activities' name when all have the same one, else the sport is shown. */
    val name: String?,
    val date: LocalDate?,
    val deviceModel: String?,
    val viaConnectOnly: Boolean,
    val parts: List<JoinedPart>,
    val totals: SessionNumbers,
    /** The numbers of the whole: the large one first. */
    val whole: List<JoinedValue>,
    val rows: List<JoinedRow>,
    val breaks: List<JoinedBreak>,
    /** From the first start to the last end (s); null while a time is missing. */
    val elapsedSeconds: Double?,
    /** Null without a heart rate in any part. */
    val heartRate: JoinedHeartRate?,
) {
    /** The speed is the best one on a wave ([joinedLabel]). */
    val hasWaves: Boolean get() = whole.any { it.metric.kind == SessionMetricKind.Waves }

    /** The index of the first part that could not be loaded. */
    val missingPart: Int?
        get() = parts.indexOfFirst { it.state == PartState.Missing }.takeIf { it >= 0 }

    val hasTrack: Boolean get() = parts.any { it.points.size >= 2 }

    /** A track can still arrive, so the map keeps its place. */
    val trackPending: Boolean
        get() = !hasTrack && parts.any { it.state == PartState.Loading && it.hasGps }

    /** The numbers of the part at [index], in the places of [whole]; of the whole without one. */
    fun values(index: Int?): List<JoinedValue> {
        val part = index?.let { parts.getOrNull(it) } ?: return whole
        return whole.map { JoinedValue(part.metric(it.metric, hasWaves), part.numbers) }
    }
}

/**
 * This part's own value of the kind of [like]; [NO_VALUE] without one. In sessions with [waves] a
 * part without any has no speed: it would be the boat's, above the best one of the whole. A part
 * without a stop moved for its whole duration.
 */
internal fun JoinedPart.metric(like: SessionMetric, waves: Boolean): SessionMetric {
    val boat = waves && like.kind == SessionMetricKind.MaxSpeed && (numbers.waves ?: 0) == 0
    return metrics[like.kind]?.takeUnless { boat }
        ?: waveCount(0).takeIf { like.kind == SessionMetricKind.Waves && numbers.waves == 0 }
        ?: metrics[SessionMetricKind.Duration]
            ?.takeIf { like.kind == SessionMetricKind.MovingTime && numbers.movingSeconds != null }
            ?.copy(kind = like.kind)
        ?: like.copy(number = NO_VALUE)
}

/** The joined view of [sessions], in the order they were recorded. */
fun joinedUi(
    sessions: List<JoinedSession>,
    units: UnitSystem,
    productNames: GarminProductNames = GarminProducts,
): JoinedUi {
    val typeKey = sessions.firstNotNullOfOrNull { it.typeKey } ?: "other"
    val parts = sessions.map { joinedPart(it, typeKey, units, productNames) }
    val unit = parts.mapNotNull { it.swimUnit }.distinct().singleOrNull()
        ?: ActivityRuns.swimUnit(typeKey, null, units)
    val totals = outingTotals(parts.map { it.numbers })
    // While a part is missing, the others say which numbers the whole will have.
    val counted = parts.filter { it.state == PartState.Ready }.ifEmpty { parts }
    val expected = sessionMetrics(typeKey, outingTotals(counted.map { it.numbers }), unit, units)
    val known = sessionMetrics(typeKey, totals, unit, units)
    val bests = outingBests(parts.map { it.numbers })
    val all = (listOfNotNull(expected.hero) + expected.others).mapNotNull { metric ->
        val everyPart = parts.all { it.state == PartState.Ready || it.metrics[metric.kind] != null }
        val shown = if (everyPart) known[metric.kind] else metric.copy(number = NO_VALUE)
        shown?.let { JoinedValue(it, totals, bests.partOf(it.kind).takeIf { everyPart }) }
    }
    return JoinedUi(
        typeKey = typeKey,
        name = parts.map { it.name }.distinct().singleOrNull(),
        date = parts.firstNotNullOfOrNull { it.start }?.toLocalDate(),
        deviceModel = parts.map { it.deviceModel }.distinct().singleOrNull(),
        viaConnectOnly = parts.any { it.notFromGarmin },
        parts = parts,
        totals = totals,
        // Sums and averages first, then the maxima, which also name their part.
        whole = all.take(1) + all.drop(1).take(HERO_VALUES).sortedBy { it.metric.kind.isMaximum },
        rows = joinedRows(all, parts, totals),
        breaks = breaks(parts),
        elapsedSeconds = elapsed(parts),
        heartRate = joinedHeartRate(parts),
    )
}

private val JoinedSession.typeKey: String?
    get() = (load as? SessionLoad.Ready)?.activity?.typeKey ?: listed?.typeKey

private fun joinedPart(
    session: JoinedSession,
    typeKey: String,
    units: UnitSystem,
    productNames: GarminProductNames,
): JoinedPart {
    val ready = session.load as? SessionLoad.Ready
    val summary = ready?.activity?.summaryDTO
    val numbers = numbersOf(session, typeKey)
    val swimUnit = ready?.let { ActivityRuns.swimUnit(typeKey, it.fit, units) }
    val start = summary?.startLocalDateTime ?: session.listed?.startLocalDateTime
    val notFromGarmin = ready?.activity?.metadataDTO?.manufacturer
        ?.let { !it.equals("GARMIN", ignoreCase = true) } ?: false
    val track = ready?.let { ActivityRuns.trackOf(it.details, it.fit) }.orEmpty()
    return JoinedPart(
        id = session.id,
        state = session.state,
        typeKey = typeKey,
        name = (ready?.activity?.activityName ?: session.listed?.activityName)
            ?.trim()?.ifEmpty { null },
        start = start,
        end = session.span?.let { start?.plusSeconds(it.elapsedSeconds.toLong()) },
        span = session.span,
        numbers = numbers,
        metrics = sessionMetrics(
            typeKey,
            numbers,
            swimUnit ?: ActivityRuns.swimUnit(typeKey, null, units),
            units,
        ),
        points = TrackGeometry.of(track).points,
        hasGps = summary?.startLatitude != null || session.listed?.startLatitude != null,
        heartRate = PartHeartRate.of(ready),
        deviceModel = ready?.fit?.device?.modelName(productNames).takeIf { !notFromGarmin },
        notFromGarmin = notFromGarmin,
        swimUnit = swimUnit,
    )
}

/**
 * What is known of a session: its own data, else its row in the day's list. The top speed of a
 * water sport waits for the file: until then it can be the boat's.
 */
private fun numbersOf(session: JoinedSession, typeKey: String): SessionNumbers {
    val ready = session.load as? SessionLoad.Ready
    val numbers = ready?.let { sessionNumbers(it.activity, it.fit) }
        ?: session.listed?.numbers
        ?: return SessionNumbers()
    val water = SessionSport.of(typeKey) == SessionSport.WaterSport
    val waits = water && ready?.fit == null && session.state != PartState.Ready
    return if (waits) numbers.copy(maxSpeedMps = null) else numbers
}

private fun OutingBests.partOf(kind: SessionMetricKind): Int? = when (kind) {
    SessionMetricKind.MaxSpeed -> maxSpeed
    SessionMetricKind.MaxHr -> maxHr
    SessionMetricKind.LongestWave -> longestWave
    else -> null
}

private fun breaks(parts: List<JoinedPart>): List<JoinedBreak> =
    parts.zipWithNext().mapNotNull { (before, after) ->
        val next = after.span ?: return@mapNotNull null
        val seconds = before.span?.breakBefore(next)?.takeIf { it > 0.0 }
        seconds?.let { JoinedBreak(it, before.end, after.start) }
    }

private fun elapsed(parts: List<JoinedPart>): Double? {
    val spans = parts.map { it.span ?: return null }
    val first = spans.minOfOrNull { it.start } ?: return null
    return spans.maxOf {
        Duration.between(first, it.start).toMillis() / MILLIS_PER_SECOND + it.elapsedSeconds
    }
}

private const val MILLIS_PER_SECOND = 1_000.0
