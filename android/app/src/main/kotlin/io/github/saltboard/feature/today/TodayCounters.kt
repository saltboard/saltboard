// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import io.github.saltboard.core.stats.TrendMath
import io.github.saltboard.core.ui.chart.DayPoint
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.repository.Part
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * The models of the steps, intensity and Body Battery cards: extensions of [TodayModelBuilder],
 * whose `build` calls them with the rest of the day. Unit-tested in TodayCountersTest.
 */

/** The cards that are always drawn and so say "loading" with a flag ([TodayModel.loading]). */
enum class DayTile { Steps, BodyBattery, Intensity, Calories, Vitals }

/**
 * The tiles whose parts have not all settled. On a day without watch data the counters also wait for
 * the parts of the hint ([TodayModel.hintReady]): the reason of a missing value follows the day's
 * state.
 */
internal fun TodayModelBuilder.loadingTiles(parts: TodayParts, undecided: Boolean): Set<DayTile> {
    val goalKnown = (parts.summary?.valueOrNull?.dailyStepGoal ?: 0) > 0
    val settled = mapOf(
        DayTile.Steps to
            (parts.settled(DayPart.Summary) && (goalKnown || parts.settled(DayPart.Context))),
        DayTile.BodyBattery to parts.settled(DayPart.Summary, DayPart.BodyBattery),
        DayTile.Intensity to parts.settled(DayPart.Summary, DayPart.Context),
        DayTile.Calories to parts.settled(DayPart.Summary),
    )
    val vitals =
        parts.settled(DayPart.Summary, DayPart.Hrv, DayPart.HeartRate, DayPart.Context)
    return settled.filterValues { undecided || !it }.keys +
        setOfNotNull(DayTile.Vitals.takeUnless { vitals })
}

/** Steps, goal and distance; the goal falls back to the latest one of the [context] days. */
internal fun TodayModelBuilder.steps(
    parts: TodayParts,
    context: Map<LocalDate, DailySummaryV2>,
): StepsModel {
    val summary = parts.summary?.valueOrNull
    val loaded = parts.summary is Part.Loaded
    val latestGoal = (1..Baselines.WINDOW_DAYS).firstNotNullOfOrNull { back ->
        context[parts.date.minusDays(back.toLong())]?.movement?.steps?.goal?.roundToInt()
            ?.takeIf { it > 0 }
    }
    return StepsModel(
        count = summary?.totalSteps ?: if (loaded) 0 else null,
        goal = summary?.dailyStepGoal?.takeIf { it > 0 } ?: latestGoal,
        distanceMeters = summary?.totalDistanceMeters?.toDouble() ?: if (loaded) 0.0 else null,
    )
}

/**
 * The intensity minutes from Monday to the day; without the [context] (null: its request failed)
 * those of the day alone.
 */
internal fun TodayModelBuilder.intensity(
    parts: TodayParts,
    context: Map<LocalDate, DailySummaryV2>?,
): IntensityModel {
    val summary = parts.summary?.valueOrNull
    val loaded = parts.summary is Part.Loaded
    val day = summary?.intensityMinutes ?: context?.get(parts.date)?.intensityMinutes?.total
    val monday = parts.date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val earlier = context?.let { days ->
        generateSequence(monday) { it.plusDays(1) }.takeWhile { it.isBefore(parts.date) }
            .sumOf { days[it]?.intensityMinutes?.total ?: 0 }
    }
    val week = earlier?.let { it + (day ?: 0) }?.takeIf { day != null || loaded }
    return IntensityModel(
        minutes = week ?: summary?.intensityMinutes ?: if (loaded) 0 else null,
        goal = summary?.intensityMinutesGoal?.takeIf { it > 0 }
            ?: TrendMath.WHO_WEEKLY_INTENSITY_MINUTES,
        isWeekly = week != null,
    )
}

/**
 * Body Battery of the day. Garmin's list of the day holds only a few points (its turns), and the
 * last can be hours older than the level itself, so the level is dated by how far the summary's data
 * reaches ([StepsSyncCheck.coveredUntil]), and the curve ends there. An end after [nowMillis] is not
 * a time of a measurement and is ignored.
 */
internal fun TodayModelBuilder.bodyBattery(
    parts: TodayParts,
    zone: ZoneId,
    nowMillis: Long,
): BodyBatteryModel {
    val summary = parts.summary?.valueOrNull
    val day = parts.bodyBattery?.valueOrNull
    val midnight = parts.date.atStartOfDay(zone).toInstant()
    fun hours(at: Instant): Double = Duration.between(midnight, at).toMillis() / MILLIS_PER_HOUR
    val samples = day?.samples().orEmpty()
        .map { DayPoint(hours(Instant.ofEpochMilli(it.timestampMs)), it.value) }
        .filter { it.hours in 0.0..HOURS_PER_DAY && it.level >= 0 }
        .sortedBy { it.hours }
    val level = summary?.bodyBatteryMostRecentValue?.takeIf { it >= 0 }
    val covered = summary?.let(StepsSyncCheck::coveredUntil)
        ?.takeIf { it.toEpochMilli() <= nowMillis }
        ?.let { hours(it).coerceAtMost(HOURS_PER_DAY) }
        ?.takeIf { it >= 0 }
    val levelAt = listOfNotNull(covered, samples.lastOrNull()?.hours).maxOrNull()
    val latest = if (level != null && levelAt != null) DayPoint(levelAt, level.toDouble()) else null
    val curve = samples.filter { latest == null || it.hours < latest.hours } + listOfNotNull(latest)
    val high = summary?.bodyBatteryHighestValue?.takeIf { it >= 0 } ?: day?.highest
    val low = summary?.bodyBatteryLowestValue?.takeIf { it >= 0 } ?: day?.lowest

    // The first of the points nearest to the value: a point one level away is still that extreme.
    fun timeOf(value: Int?): Double? = value?.let {
        curve.filter { point -> abs(point.level - it) <= 1 }
            .minByOrNull { point -> abs(point.level - it) }?.hours
    }
    return BodyBatteryModel(
        level = level,
        levelAt = levelAt.takeIf { level != null },
        high = high,
        highAt = timeOf(high),
        low = low,
        lowAt = timeOf(low),
        charged = summary?.bodyBatteryChargedValue ?: day?.charged,
        drained = summary?.bodyBatteryDrainedValue ?: day?.drained,
        curve = curve.takeIf { samples.isNotEmpty() && it.size >= 2 }.orEmpty(),
    )
}

private const val MILLIS_PER_HOUR = 3_600_000.0
private const val HOURS_PER_DAY = 24.0
