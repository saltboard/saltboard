// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

import io.github.saltboard.core.stats.Change
import io.github.saltboard.core.stats.Polarity
import io.github.saltboard.core.stats.TrendMath
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.model.FitnessAge
import io.github.saltboard.data.model.MaxMetDay
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlin.math.floor

/*
 * Garmin's fitness estimates, VO2max and fitness age (docs/ux-fitness-metrics.md): the shared "Fitness" card of
 * Today and Trends and the pure logic of their detail screens. Unit-tested in FitnessMathTest.
 */

/** Which Garmin estimate a VO2max value is: `generic` (runs and walks) or `cycling` (rides with power). */
enum class Vo2Sport { Running, Cycling }

/**
 * One VO2max estimate. [precise] is `vo2MaxPreciseValue` (one decimal, for charts and changes); [rounded] is
 * Garmin's own integer `vo2MaxValue` (the number the watch shows, for heroes and tiles).
 */
data class Vo2Estimate(
    val date: LocalDate,
    val precise: Double,
    val rounded: Int,
    val sport: Vo2Sport,
)

/** The last change of Garmin's integer VO2max: [from] → [to] on [date]. */
data class Vo2Step(val from: Int, val to: Int, val date: LocalDate)

/**
 * How current the latest VO2max estimate on or before a date is (ux-fitness-metrics.md section 3):
 * its last integer change within [FitnessMath.LAST_CHANGE_DAYS] before the date [step], or, without
 * one, [unchangedSince] = the first estimate in those days (null when the latest estimate is older:
 * "No new estimate since" already names its date); [stale] = no new estimate for more than
 * [FitnessMath.STALE_DAYS] days.
 */
data class Vo2Status(
    val latest: Vo2Estimate,
    val step: Vo2Step?,
    val unchangedSince: LocalDate?,
    val stale: Boolean,
)

/** The VO2max tile of the Fitness card. */
data class Vo2Tile(
    val estimate: Vo2Estimate,
    /** Change of the precise value over [changeDays]; null when stale or when nothing older exists. */
    val change: Change?,
    val changeDays: Int,
    /**
     * True when the last estimate is more than [FitnessMath.STALE_DAYS] days before the shown date:
     * no change line, "No new estimate since ‹date›" instead.
     */
    val stale: Boolean,
)

/** The fitness-age tile of the Fitness card. Ages are rounded half up (ux-fitness-metrics.md section 5). */
data class FitnessAgeTile(
    val age: Int,
    val actualAge: Int?,
    val achievable: Int?,
    /**
     * The earlier day the value is from, when Garmin has none for the shown day (Me,
     * [FitnessMath.AGE_LOOK_BACK_DAYS]): the tile is muted and dated, so it never reads as that
     * day's. Null for the shown day's own value.
     */
    val from: LocalDate? = null,
)

/** The shared "Fitness" card; at least one tile is present (the card hides otherwise). */
data class FitnessCardModel(val vo2: Vo2Tile?, val fitnessAge: FitnessAgeTile?) {
    val isEmpty: Boolean get() = vo2 == null && fitnessAge == null
}

/** One row of "What Garmin looks at" (fitness-age detail), ordered by Garmin's priority. */
data class FitnessAgeFactor(
    val kind: Kind,
    val value: Double,
    /** Garmin's target; always null for body fat and BMI (health.md: body composition is never judged). */
    val target: Double?,
    /** Averaging window of the vigorous-activity inputs (weeks). */
    val weeks: Int?,
    /** Date of the body-fat / BMI reading. */
    val measuredOn: LocalDate?,
    val stale: Boolean,
) {
    /** The component keys Garmin sends; unknown keys are skipped. */
    enum class Kind(val key: String) {
        VigorousMinutes("vigorousMinutesAvg"),
        VigorousDays("vigorousDaysAvg"),
        RestingHr("rhr"),
        BodyFat("bodyFat"),
        Bmi("bmi"),
    }
}

object FitnessMath {
    /** health.md: a VO2max or fitness-age change below 1 is "about the same". */
    const val CHANGE_THRESHOLD = 1.0

    /** The Fitness card's VO2max change compares with the value 90 days earlier. */
    const val CHANGE_DAYS = 90

    /**
     * No new VO2max estimate for longer than this: the card's tile and the detail drop the change
     * line and say "No new estimate since ‹date›".
     */
    const val STALE_DAYS = 60

    /**
     * The last VO2max change counts only within this many days before the shown date (12 months),
     * so the answer does not depend on how much older history happens to be loaded.
     */
    const val LAST_CHANGE_DAYS = 365

    /**
     * Days before today that Me looks back for a fitness age when Garmin has none for the day
     * (`fitnessage` answers one day per request): newest first, stopping at the first
     * value, so it costs at most this many requests, each once (a settled day is cached for good,
     * a day without a value too).
     */
    const val AGE_LOOK_BACK_DAYS = 7

    /** The last 90 days and the 90 before, which Me compares ([Vo2Trend.HALF_DAYS] each). */
    const val AGE_COMPARED_DAYS = Vo2Trend.COMPARED_DAYS

    /**
     * Weeks between the fitness ages that Me compares. Garmin builds the value from averages over
     * weeks, so it moves slowly, and each one costs a request.
     */
    const val AGE_SAMPLE_WEEKS = 4

    /** VO2max estimates of [days] for [sport], oldest first, one per date; non-positive values are dropped. */
    fun vo2Estimates(days: List<MaxMetDay>, sport: Vo2Sport = Vo2Sport.Running): List<Vo2Estimate> =
        days.mapNotNull { day ->
            val value =
                (if (sport == Vo2Sport.Running) day.generic else day.cycling)
                    ?: return@mapNotNull null
            val date = TrendMath.parseDate(value.calendarDate) ?: return@mapNotNull null
            val precise =
                (value.vo2MaxPreciseValue ?: value.vo2MaxValue)?.takeIf { it > 0.0 }
                    ?: return@mapNotNull null
            val rounded = value.vo2MaxValue?.takeIf { it > 0.0 } ?: precise
            Vo2Estimate(date, precise, roundHalfUp(rounded), sport)
        }.distinctBy { it.date }.sortedBy { it.date }

    /** True when the estimate of [estimateDate] is more than [STALE_DAYS] days before [date]. */
    fun isStale(estimateDate: LocalDate, date: LocalDate): Boolean =
        ChronoUnit.DAYS.between(estimateDate, date) > STALE_DAYS

    /**
     * The status of the latest of [estimates] (one sport, oldest first) on or before [date]: the
     * last change of Garmin's integer value within [LAST_CHANGE_DAYS] before it, or the first
     * estimate of those days when there is none; null without an estimate.
     */
    fun vo2Status(estimates: List<Vo2Estimate>, date: LocalDate): Vo2Status? {
        val upTo = estimates.filter { !it.date.isAfter(date) }
        val latest = upTo.lastOrNull() ?: return null
        val from = date.minusDays(LAST_CHANGE_DAYS.toLong())
        val recent = upTo.filter { !it.date.isBefore(from) }
        val step = recent.zipWithNext()
            .lastOrNull { (before, after) -> before.rounded != after.rounded }
            ?.let { (before, after) -> Vo2Step(before.rounded, after.rounded, after.date) }
        return Vo2Status(
            latest = latest,
            step = step,
            unchangedSince = if (step == null) recent.firstOrNull()?.date else null,
            stale = isStale(latest.date, date),
        )
    }

    /** The newest estimate on or before [date]. */
    fun latestOnOrBefore(estimates: List<Vo2Estimate>, date: LocalDate): Vo2Estimate? =
        estimates.lastOrNull { !it.date.isAfter(date) }

    /**
     * Change of the latest estimate on or before [date] against the last estimate on or before [days] earlier
     * (ux-fitness-metrics.md section 2.1). Null when either is missing or they are the same estimate.
     */
    fun vo2Change(estimates: List<Vo2Estimate>, date: LocalDate, days: Int = CHANGE_DAYS): Change? {
        val latest = latestOnOrBefore(estimates, date) ?: return null
        val reference = latestOnOrBefore(estimates, date.minusDays(days.toLong()))
            ?.takeIf { it.date != latest.date } ?: return null
        return TrendMath.change(
            latest.precise,
            reference.precise,
            CHANGE_THRESHOLD,
            Polarity.HigherIsBetter,
        )
    }

    /** The VO2max tile for [date], or null when Garmin never produced an estimate up to then. */
    fun vo2Tile(
        estimates: List<Vo2Estimate>,
        date: LocalDate,
        changeDays: Int = CHANGE_DAYS,
    ): Vo2Tile? {
        val latest = latestOnOrBefore(estimates, date) ?: return null
        val stale = isStale(latest.date, date)
        return Vo2Tile(
            estimate = latest,
            change = if (stale) null else vo2Change(estimates, date, changeDays),
            changeDays = changeDays,
            stale = stale,
        )
    }

    /**
     * The fitness-age tile, or null without a positive fitness age. [from] is the earlier day
     * the value is from ([FitnessAgeTile.from]).
     */
    fun fitnessAgeTile(age: FitnessAge?, from: LocalDate? = null): FitnessAgeTile? {
        val value = age?.fitnessAge?.takeIf { it > 0.0 } ?: return null
        return FitnessAgeTile(
            age = roundHalfUp(value),
            actualAge = age.chronologicalAge?.takeIf { it > 0 },
            achievable = age.achievableFitnessAge?.takeIf { it > 0.0 }?.let(::roundHalfUp),
            from = from,
        )
    }

    /**
     * The Fitness card for [date] with Garmin's fitness [age] of that day; null when both tiles are
     * missing (the card hides).
     */
    fun card(estimates: List<Vo2Estimate>, age: FitnessAge?, date: LocalDate): FitnessCardModel? =
        FitnessCardModel(
            vo2Tile(estimates, date),
            fitnessAgeTile(age),
        ).takeUnless { it.isEmpty }

    /**
     * Dates of the weekly fitness-age samples of [window], newest first: its last day, then every Sunday back to
     * its start (ux-fitness-metrics.md section 1). Past days are cached forever, so a range is fetched once.
     */
    fun weeklySampleDates(window: DateRange): List<LocalDate> {
        val out = mutableListOf(window.endInclusive)
        var sunday = window.endInclusive.minusDays(
            1,
        ).with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY))
        while (!sunday.isBefore(window.start)) {
            out += sunday
            sunday = sunday.minusWeeks(1)
        }
        return out
    }

    /**
     * The days whose fitness ages Me compares, newest first: every [AGE_SAMPLE_WEEKS]th Sunday of
     * the last [AGE_COMPARED_DAYS] days before [today], three or four in each half. They are fixed
     * days, so a new one comes every four weeks and the others are never read again, and the
     * detail reads the same Sundays.
     */
    fun comparedSampleDates(today: LocalDate): List<LocalDate> =
        weeklySampleDates(DateRange.lastDays(today, AGE_COMPARED_DAYS)).drop(1)
            .filter { sunday -> sunday.toEpochDay() / DAYS_A_WEEK % AGE_SAMPLE_WEEKS == 0L }

    /**
     * Fitness-age change of the newest sample against the first sample of the range (detail hero). Lower is
     * better. Null with fewer than two samples.
     */
    fun fitnessAgeChange(samples: Map<LocalDate, Double>): Change? {
        if (samples.size < 2) return null
        val first = samples.minBy { it.key }.value
        val last = samples.maxBy { it.key }.value
        return TrendMath.change(last, first, CHANGE_THRESHOLD, Polarity.LowerIsBetter)
    }

    /**
     * "What Garmin looks at": the known components of [age], ordered by Garmin's priority (missing last, then a
     * fixed order). Body fat and BMI never carry a target, and are left out without [showWeight]
     * (the "Show weight" setting).
     */
    fun factors(age: FitnessAge?, showWeight: Boolean): List<FitnessAgeFactor> {
        val components = age?.components.orEmpty()
        return FitnessAgeFactor.Kind.entries.mapNotNull { kind ->
            val bodyComposition =
                kind == FitnessAgeFactor.Kind.BodyFat || kind == FitnessAgeFactor.Kind.Bmi
            if (bodyComposition && !showWeight) return@mapNotNull null
            val c = components[kind.key] ?: return@mapNotNull null
            val value = c.value ?: return@mapNotNull null
            val vigorous =
                kind == FitnessAgeFactor.Kind.VigorousMinutes ||
                    kind == FitnessAgeFactor.Kind.VigorousDays
            FitnessAgeFactor(
                kind = kind,
                value = value,
                target = if (vigorous) c.targetValue else null,
                weeks = if (vigorous) c.numOfWeeksForIm else null,
                measuredOn = if (bodyComposition) {
                    TrendMath.parseDate(
                        c.lastMeasurementDate,
                    )
                } else {
                    null
                },
                stale = c.stale == true,
            ) to (c.priority ?: Int.MAX_VALUE)
        }.sortedBy { it.second }.map { it.first }
    }

    private const val DAYS_A_WEEK = 7

    /** Round half up (34.5 -> 35), the rounding the spec asks for; [Math.round] would do the same for positives. */
    fun roundHalfUp(value: Double): Int = floor(value + 0.5).toInt()
}
