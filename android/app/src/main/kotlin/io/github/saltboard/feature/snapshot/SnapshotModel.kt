// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.snapshot

import io.github.saltboard.core.metric.CompositionChange
import io.github.saltboard.core.time.SnapshotWindow
import io.github.saltboard.data.network.GarminException
import java.time.LocalDate
import java.time.LocalTime

/*
 * The Snapshot tab's model (docs/ux-snapshot-tab.md §1 model contract). Pure
 * Kotlin, built by SnapshotAggregation from the raw data and drawn by SnapshotScreen. A null
 * card or tile is hidden.
 */

/**
 * Which way a value moved against its baseline. Inside the threshold it is [SAME] (no arrow
 * colour).
 */
enum class DirectionKind { UP, DOWN, SAME }

/**
 * A direction against the baseline. [delta] is recent − baseline in the card's unit (bpm, seconds,
 * score points, kg, ml/kg/min), compared before rounding. [since] is the first day of the current
 * run outside the band (§D.6.3), null when there is none or for weight.
 */
data class Direction(val kind: DirectionKind, val delta: Double, val since: LocalDate? = null)

/** How far a window is from counting (§D.6.1 validity table). */
enum class ValidityState {
    /** Recent and baseline windows both have enough days: hero and direction show. */
    OK,

    /** The recent window counts, the baseline does not yet: hero + "Building your usual". */
    BUILDING,

    /** The recent window has too few days: no hero number. */
    TOO_FEW,
}

/**
 * Days with a value against what is needed. [validDays]/[neededDays] are the baseline's while
 * [state] is [ValidityState.BUILDING] (the line says "9 of 14 nights"), else the recent window's.
 */
data class Validity(val validDays: Int, val neededDays: Int, val state: ValidityState)

/** One chart point: the mean of a week or month starting on [date]; [partial] = the current one. */
data class ChartPoint(val date: LocalDate, val value: Double, val partial: Boolean = false)

/**
 * A 12-point sparkline. [band] is the baseline band (mean ± threshold, or Garmin's balanced range
 * for HRV), [reference] an optional dashed line (7 h for sleep). Values are in the card's unit.
 */
data class ChartSeries(
    val points: List<ChartPoint>,
    val band: ClosedFloatingPointRange<Double>? = null,
    val reference: Double? = null,
)

/**
 * How much history the charts have: 12 weeks, 12 months, or only the 90 loaded days (constrained).
 */
enum class ChartSpan { WEEKS_12, MONTHS_12, DAYS_90 }

/** The last change of the integer VO2max: [from] → [to] on [date]. */
data class Vo2Step(val from: Int, val to: Int, val date: LocalDate)

/**
 * VO2max tile (§D.6.2 1a). [latest] is Garmin's integer value of the latest estimate on
 * [latestDate]; [fromRun] says whether it came from running (else cycling). [step] is the last
 * integer change, or null with [unchangedSince] = the first estimate in the loaded range. [stale] =
 * no new estimate for more than 60 days. [direction] is the net change over the window, only when
 * it adds information.
 */
data class Vo2MaxTile(
    val latest: Int,
    val latestDate: LocalDate,
    val fromRun: Boolean,
    val step: Vo2Step?,
    val unchangedSince: LocalDate?,
    val stale: Boolean,
    val direction: Direction?,
    val directionSince: LocalDate,
    val chart: ChartSeries,
)

/**
 * Fitness-age tile (§D.6.2 1b): rounded years now and on [startDate]; [actualAge] = Garmin's age.
 */
data class FitnessAgeTile(
    val age: Int,
    val startAge: Int?,
    val startDate: LocalDate,
    val actualAge: Int?,
)

/** Fitness row: VO2max and fitness age. [vo2Never] = Garmin has never estimated VO2max. */
data class FitnessRow(val vo2: Vo2MaxTile?, val vo2Never: Boolean, val fitnessAge: FitnessAgeTile?)

/**
 * Usual sleep times: circular medians of the recent nights and the spread of the midpoint (5 min).
 */
data class SleepTiming(val start: LocalTime, val end: LocalTime, val variationMinutes: Int)

/**
 * Sleep card (§D.6.2 2). Durations in seconds. [meanSeconds] is the recent mean (null while
 * [validity] is [ValidityState.TOO_FEW]); [longNights] of [nights] lasted 7 h or more.
 */
data class SleepCard(
    val validity: Validity,
    val meanSeconds: Double?,
    val direction: Direction?,
    val nights: Int,
    val longNights: Int,
    val scoreMean: Double?,
    val scoreDirection: Direction?,
    val timing: SleepTiming?,
    val hotSeasonNote: Boolean,
    val chart: ChartSeries,
)

/** Resting-HR tile (§D.6.2 3a): recent mean in bpm against the baseline, ±3 bpm. */
data class RestingHrTile(
    val validity: Validity,
    val meanBpm: Double?,
    val direction: Direction?,
    val hotSeasonNote: Boolean,
    val chart: ChartSeries,
)

/**
 * HRV tile (§D.6.2 3b): Garmin's 7-day average in ms and its status code ([status], e.g.
 * `BALANCED`; null = no status yet: "Garmin needs about 3 weeks"). [statusSince] is the first day
 * of the current status run; [statusDays] of [windowDays] days in the recent window had that
 * status.
 */
data class HrvTile(
    val weeklyAvg: Int,
    val status: String?,
    val statusSince: LocalDate?,
    val statusDays: Int,
    val windowDays: Int,
    val chart: ChartSeries,
)

/** Recovery row: resting HR and HRV tiles (a missing one gives the other the full width). */
data class RecoveryRow(val restingHr: RestingHrTile?, val hrv: HrvTile?)

/** One weigh-in: its day and weight in kg. */
data class WeighIn(val date: LocalDate, val kg: Double)

/** What the weight card says under its hero (§D.6.2 4). */
sealed interface WeightState {
    /**
     * The Weight card's own load (with its backwards search) has not answered yet: its skeleton
     * in the out-of-date layout, while the other cards already show.
     */
    data object Loading : WeightState

    /**
     * Every weight request succeeded and the backwards search found no weigh-in in its bounded
     * look-back: "No weigh-ins in the last 5 years"
     * ([io.github.saltboard.data.repository.WeighInSearch.LOOK_BACK_YEARS]), never "no weigh-ins
     * at all".
     */
    data object None : WeightState

    /**
     * The weight request failed and nothing is cached: hero `—`, "Couldn't load weigh-ins". Never
     * shown as [None], because the account may well have weigh-ins.
     */
    data object Failed : WeightState

    /**
     * The latest weigh-in is out of date ([io.github.saltboard.core.metric.WeighInAge]): shown
     * muted and marked, with its date, without direction or composition lines (they would compare
     * old data as if it were current).
     */
    data object OutOfDate : WeightState

    /** Not enough weigh-ins for windows: vs [previous] (null = only one weigh-in ever). */
    data class PreviousOnly(val previous: WeighIn?) : WeightState

    /**
     * ≥ 3 weigh-ins in the recent window and ≥ 3 in the baseline: window means compared, ±0.5 kg.
     */
    data class Windowed(val direction: Direction) : WeightState
}

/**
 * Weight card. [latest] is the latest weigh-in of any age (null when [state] is
 * [WeightState.Loading], [WeightState.None] or [WeightState.Failed]); [bodyFatPercent] its body fat
 * when above 0.
 * [points] are single weigh-ins for the chart (no line, no band). [composition] is the fat-mass /
 * muscle change of the last [SnapshotAggregation.COMPOSITION_DAYS] days (ux-snapshot-tab.md §2),
 * null when there are too few weigh-ins with body fat or the latest is out of date.
 */
data class WeightCard(
    val latest: WeighIn?,
    val bodyFatPercent: Double?,
    val state: WeightState,
    val points: List<ChartPoint>,
    val composition: CompositionChange? = null,
) {
    /** "Add a weigh-in in Garmin Connect": no weigh-in found, or the latest is out of date. */
    val hint: Boolean get() = state == WeightState.None || state == WeightState.OutOfDate

    /** The latest weigh-in is out of date: muted hero and the history icon. */
    val outOfDate: Boolean get() = state == WeightState.OutOfDate
}

/** The Snapshot cards that load, fail and retry on their own. */
enum class SnapshotCardKind { FITNESS, SLEEP, RECOVERY, WEIGHT }

/**
 * A Snapshot card's load (android/docs/architecture.md §3 "Per-card loading"): [Loading] until its
 * own sources first answer (its skeleton), then [Ready] (a null [Ready.card] is hidden: no data),
 * or [Failed] when a source failed and nothing is left to show (its inline Retry).
 */
sealed interface CardLoad<out T> {
    data object Loading : CardLoad<Nothing>

    data class Ready<T>(val card: T?) : CardLoad<T>

    data class Failed(val error: GarminException) : CardLoad<Nothing>

    /** The card to draw; null while it loads, when it is hidden or failed. */
    val cardOrNull: T? get() = (this as? Ready<T>)?.card
}

/**
 * Everything the Snapshot tab shows for one [window], each card with its own state.
 * [hotSeason] = exactly one of the compared windows is mostly in the hot season (§D.6.3);
 * [chartSpan] is how much history the charts have. [weight] is null with "Show weight" off; its
 * own loading state is [WeightState.Loading].
 */
data class SnapshotModel(
    val window: SnapshotWindow,
    val fitness: CardLoad<FitnessRow>,
    val sleep: CardLoad<SleepCard>,
    val recovery: CardLoad<RecoveryRow>,
    val weight: WeightCard?,
    val hotSeason: Boolean,
    val chartSpan: ChartSpan,
) {
    /** Every shown card is still loading: one screen-wide TalkBack node replaces theirs. */
    val allLoading: Boolean
        get() {
            val weightLoading = weight == null || weight.state == WeightState.Loading
            return weightLoading && listOf(fitness, sleep, recovery).all { it == CardLoad.Loading }
        }
}
