// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.SleepNeed
import java.time.LocalTime

/**
 * Why Garmin changed the sleep need (docs/ux-sleep-coach.md section 3): one plain line per known
 * adjustment key. Keys are Garmin enums such as `DECREASING` or `DECREASING_HIGH_QUALITY`; only the
 * `INCREASING*` / `DECREASING*` prefix is read. `NO_CHANGE` and unknown values are skipped, never
 * shown raw.
 */
enum class SleepNeedNote {
    LowerAfterGoodSleep,
    HigherAfterShortSleep,
    HigherWithHrv,
    LowerWithHrv,
    LowerAfterNap,
    HigherAfterTraining,
    LowerAfterTraining,
}

/** Maps Garmin's sleep-need adjustment keys to [SleepNeedNote]s. */
object SleepNeedNotes {
    /** The notes for [need] in a fixed order (history, HRV, nap, training); empty without one. */
    fun of(need: SleepNeed?): List<SleepNeedNote> {
        if (need == null) return emptyList()
        fun up(key: String?) = key?.uppercase()?.startsWith("INCREASING") == true
        fun down(key: String?) = key?.uppercase()?.startsWith("DECREASING") == true
        return listOfNotNull(
            SleepNeedNote.LowerAfterGoodSleep.takeIf { down(need.sleepHistoryAdjustment) },
            SleepNeedNote.HigherAfterShortSleep.takeIf { up(need.sleepHistoryAdjustment) },
            SleepNeedNote.HigherWithHrv.takeIf { up(need.hrvAdjustment) },
            SleepNeedNote.LowerWithHrv.takeIf { down(need.hrvAdjustment) },
            SleepNeedNote.LowerAfterNap.takeIf { down(need.napAdjustment) },
            SleepNeedNote.HigherAfterTraining.takeIf { up(need.trainingFeedback) },
            SleepNeedNote.LowerAfterTraining.takeIf { down(need.trainingFeedback) },
        )
    }
}

/** Which night the Sleep coach card describes (its label). */
enum class CoachNight {
    /** Today's coming night, from `nextSleepNeed`. */
    Tonight,

    /** Today, but Garmin sent no `nextSleepNeed`: the night that ended this morning. */
    LastNight,

    /** A past day: the night that ended on the shown day (`sleepNeed`), like the Day card. */
    ShownDay,
}

/**
 * Garmin's `sleepAlignment.status`. Only the two values verified against Garmin Connect are mapped;
 * others (e.g. `BEHIND` in older captures, whose meaning is unknown) are not shown.
 */
enum class SleepAlignmentStatus { Aligned, NotAligned }

/** A wall-clock window, e.g. Garmin's bedtime 01:00–01:20; [end] may be after midnight. */
data class ClockWindow(val start: LocalTime, val end: LocalTime)

/**
 * Garmin's sleep timing check for the last sleep: [status], Garmin's optimal sleep [window] (its
 * length is the baseline need), its [optimalMidpoint] and the [lastMidpoint] of the last sleep.
 */
data class SleepTiming(
    val status: SleepAlignmentStatus,
    val window: ClockWindow?,
    val optimalMidpoint: LocalTime?,
    val lastMidpoint: LocalTime?,
)

/**
 * What the Sleep coach card shows (docs/ux-sleep-coach.md): Garmin's sleep need for [night] in
 * minutes, the user's [baselineMinutes], Garmin's suggested [bedtime] window, the [reasons] for
 * the adjustment and the last sleep's [timing]. Every part but [needMinutes] is optional.
 */
data class SleepCoach(
    val night: CoachNight,
    val needMinutes: Int,
    val baselineMinutes: Int?,
    val bedtime: ClockWindow?,
    val reasons: List<SleepNeedNote>,
    val timing: SleepTiming?,
) {
    /** Need minus baseline in minutes (Garmin Connect's "−20m"); null without a baseline. */
    val deltaMinutes: Int? get() = baselineMinutes?.let { needMinutes - it }
}

/**
 * Pure Sleep coach logic. Garmin's minute fields (`recommendedBedtime*Mins`,
 * `optimalSleepWindow*Mins`, `lastSleepMidpointMins`) are minutes after **local midnight** of the
 * night's wake-up day: negative = the evening before (−170 = 21:10), and values past 1,440 wrap
 * to the next day. Verified against Garmin Connect's Sleep Coach (docs/ux-sleep-coach.md §1).
 */
object SleepCoachMath {
    private const val MINUTES_PER_DAY = 24 * 60

    /** Longest window accepted as a bedtime suggestion (Garmin's is about 20 minutes). */
    private const val MAX_BEDTIME_WINDOW_MINUTES = 6 * 60

    /** Minutes after local midnight (any sign or size) -> wall-clock time. */
    fun clockAt(minutes: Int): LocalTime =
        LocalTime.MIDNIGHT.plusMinutes(Math.floorMod(minutes, MINUTES_PER_DAY).toLong())

    /**
     * The window from [startMins] to [endMins] (minutes after local midnight), or null when one is
     * missing or the window is empty, reversed or longer than [maxMinutes] (not a sane value).
     */
    fun window(startMins: Int?, endMins: Int?, maxMinutes: Int = MINUTES_PER_DAY): ClockWindow? {
        if (startMins == null || endMins == null) return null
        val length = endMins - startMins
        if (length <= 0 || length > maxMinutes) return null
        return ClockWindow(clockAt(startMins), clockAt(endMins))
    }

    /** Garmin's suggested bedtime window of [need], or null when it is missing or not sane. */
    fun bedtime(need: SleepNeed?): ClockWindow? = need?.let {
        window(
            it.recommendedBedtimeStartMins,
            it.recommendedBedtimeEndMins,
            MAX_BEDTIME_WINDOW_MINUTES,
        )
    }

    /** Garmin's `sleepAlignment.status` key -> [SleepAlignmentStatus]; null for other keys. */
    fun alignmentStatus(key: String?): SleepAlignmentStatus? = when (key?.uppercase()) {
        "ALIGNED" -> SleepAlignmentStatus.Aligned
        "NOT_ALIGNED" -> SleepAlignmentStatus.NotAligned
        else -> null
    }

    /**
     * The card for [night] (one `dailySleep` response). On today ([isToday]) it shows the coming
     * night (`nextSleepNeed`), falling back to last night's `sleepNeed` when Garmin sent none; on a
     * past day the night that ended on it. Null when the chosen need has no positive `actual`.
     */
    fun of(night: DailySleep?, isToday: Boolean): SleepCoach? {
        if (night == null) return null
        val next = night.nextSleepNeed?.takeIf { isToday && it.hasNeed }
        val (need, which) = when {
            next != null -> next to CoachNight.Tonight
            isToday -> night.sleepNeed to CoachNight.LastNight
            else -> night.sleepNeed to CoachNight.ShownDay
        }
        val minutes = need?.actual?.takeIf { it > 0 } ?: return null
        return SleepCoach(
            night = which,
            needMinutes = minutes,
            baselineMinutes = need.baseline?.takeIf { it > 0 },
            bedtime = bedtime(need),
            reasons = SleepNeedNotes.of(need),
            timing = timing(night),
        )
    }

    /** Garmin's timing check of the last sleep, or null without a known status. */
    fun timing(night: DailySleep): SleepTiming? {
        val alignment = night.sleepAlignment ?: return null
        val status = alignmentStatus(alignment.status) ?: return null
        return SleepTiming(
            status = status,
            window = window(
                alignment.optimalSleepWindowStartMins,
                alignment.optimalSleepWindowEndMins,
            ),
            optimalMidpoint = alignment.optimalSleepWindowMidpointMins?.let(::clockAt),
            lastMidpoint = alignment.lastSleepMidpointMins?.let(::clockAt),
        )
    }

    private val SleepNeed.hasNeed: Boolean get() = (actual ?: 0) > 0
}
