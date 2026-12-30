// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

/**
 * The activities of a [SyntheticAccount] of [dataSet] seen on [now], and what they add to their
 * days. One every other day of those that [hasDay] names, its values from the sport's [SportRanges]
 * by the day's [noise] (0 to 1, by day and salt); a morning starts after the person
 * [wakes][wakesAt]. The newest is the data set's own sport, as long as its FIT file; with [inTown]
 * it is the session off the invented town ([QaPlace]).
 */
internal class SyntheticTraining(
    private val dataSet: QaDataSet,
    private val now: LocalDateTime,
    private val inTown: Boolean,
    private val hasDay: (LocalDate) -> Boolean,
    private val wakesAt: (LocalDate) -> LocalDateTime,
    private val noise: (LocalDate, Int) -> Double,
) {
    private val today: LocalDate = now.toLocalDate()
    private val firstDay: LocalDate = dataSet.firstDay(today)
    private val changes = SyntheticChanges(dataSet, today)

    /** Every activity, newest first. */
    val all: List<SyntheticActivity> by lazy {
        generateSequence(today) { it.minusDays(1) }.takeWhile(hasDay).flatMap(::on).toList()
    }

    /** The FIT file of the newest activity when it is not its sport's own. */
    private val newestFile: String? =
        if (inTown) TOWN_SESSION_FIXTURE else newestFitFixture(dataSet)

    /** The day of the newest activity: today once its sessions are over, else yesterday. */
    private val newestDay: LocalDate by lazy {
        val last = sessions(usual(today, daysAgo = 0), daysAgo = 0).first()
        if (last.end().isAfter(now)) today.minusDays(1) else today
    }

    /** The activities of [date], newest first: one every other day, or an outing on the newest. */
    fun on(date: LocalDate): List<SyntheticActivity> {
        if (!hasDay(date)) return emptyList()
        val daysAgo = ChronoUnit.DAYS.between(date, newestDay)
        val pause = daysAgo >= dataSet.shownSports.size && date.toEpochDay() % 2 != 0L
        if (daysAgo < 0 || (daysAgo > 0 && pause)) return emptyList()
        return sessions(dataSet.unusual(daysAgo, usual(date, daysAgo)), daysAgo)
    }

    private fun sessions(activity: SyntheticActivity, daysAgo: Long): List<SyntheticActivity> {
        val count = newestSessions(dataSet)
        return if (daysAgo == 0L && count > 1) activity.asOuting(count) else listOf(activity)
    }

    private fun usual(date: LocalDate, daysAgo: Long): SyntheticActivity {
        val newest = daysAgo == 0L
        val turn = KINDS[(date.toEpochDay() / 2 % KINDS.size).toInt()]
        val kind = dataSet.shownSports.getOrNull(daysAgo.toInt())
            ?: newestKind(dataSet).takeIf { newest }
            ?: dataSet.sportOn(daysAgo, turn)
        val fit = newestFile.takeIf { newest } ?: kind.fitFixture
        val file = fileTotals(kind, fit).takeIf { newest }
        val effort = noise(date, EFFORT)
        val speed = file?.let { it.meters / it.seconds } ?: kind.ranges.speed?.at(effort)
        val moving = file?.seconds ?: (kind.ranges.minutes.at(noise(date, LENGTH)) * 60)
        val meters = file?.meters ?: speed?.let { rounded(it * moving, kind.ranges.roundTo) }
        // A rounded distance keeps the speed.
        val seconds = if (meters != null && speed != null) meters / speed else moving
        return SyntheticActivity(
            id = SyntheticAccount.FIRST_ACTIVITY_ID + (date.toEpochDay() - firstDay.toEpochDay()),
            type = kind,
            start = start(date, kind),
            durationSeconds = seconds / SyntheticActivity.MOVING_SHARE,
            distanceMeters = meters,
            fitFixture = fit,
            effort = effort,
            file = file,
            fileHeartRate = fileHeartRate(fit).takeIf { newest },
            intensity = changes.intensity(date),
        )
    }

    private fun rounded(meters: Double, to: Double?): Double =
        to?.let { (meters / it).roundToInt() * it } ?: meters

    /** Today's is in the morning, so it is over in the afternoon the screens show. */
    private fun start(date: LocalDate, kind: SyntheticActivityKind): LocalDateTime {
        val weekend = date.dayOfWeek.value >= SATURDAY
        val parts = if (weekend) WEEKEND_PARTS else kind.ranges.weekday
        val part = if (date == today) {
            DayPart.Morning
        } else {
            parts[(noise(date, PART) * parts.size).toInt().coerceAtMost(parts.lastIndex)]
        }
        val later = noise(date, START)
        val time = when (part) {
            DayPart.Morning -> {
                val slowly = if (weekend) 60L else 20L
                wakesAt(date).plusMinutes(slowly + within(60, later)).coerceIn(
                    date.atTime(kind.ranges.earliest).plusMinutes(within(30, later)),
                    date.atTime(LATEST_MORNING),
                )
            }

            DayPart.Afternoon -> date.atTime(AFTERNOON).plusMinutes(within(150, later))

            DayPart.Evening -> date.atTime(EVENING).plusMinutes(within(100, later))
        }
        // On a sample of the day's heart rate.
        return time.truncatedTo(ChronoUnit.HOURS)
            .plusMinutes(time.minute / SAMPLE_MINUTES * SAMPLE_MINUTES)
    }

    private fun within(minutes: Int, share: Double): Long = (minutes * share).toLong()

    /** The share of [activity] done at [time], and on its own day at most: 0 to 1. */
    private fun done(activity: SyntheticActivity, time: LocalDateTime): Double {
        val midnight = activity.start.toLocalDate().plusDays(1).atStartOfDay()
        val seconds = Duration.between(activity.start, minOf(time, midnight)).seconds
        return (seconds / activity.durationSeconds).coerceIn(0.0, 1.0)
    }

    /** The sum of [part] over what is done of the activities of [date]. */
    fun sum(date: LocalDate, part: (SyntheticActivity) -> Double): Double =
        on(date).filter { it.measured }.sumOf { part(it) * done(it, now) }

    /**
     * A total of [date] that is [everyday] without an activity: at least what [part] says of the
     * day's activities, and with them the few other hours of such a day.
     */
    fun total(date: LocalDate, everyday: Double, part: (SyntheticActivity) -> Double): Double =
        maxOf(everyday, sum(date, part) + BESIDE_ACTIVITIES * everyday)

    /** How much of a day's energy is used at [time] of [date], 0 to 1: more in its activities. */
    fun energyUsed(date: LocalDate, time: LocalDateTime): Double {
        val awake = Duration.between(date.atTime(EARLIEST), time).toMinutes() / AWAKE_MINUTES
        val activities = on(date)
        if (activities.isEmpty()) return awake.coerceIn(0.0, 1.0)
        val sport = activities.sumOf { done(it, time) } / activities.size
        return (1 - SPORT_ENERGY) * awake.coerceIn(0.0, 1.0) + SPORT_ENERGY * sport
    }

    private fun SyntheticActivity.end(): LocalDateTime = start.plusSeconds(durationSeconds.toLong())

    companion object {
        /** When the energy of the night starts to go down; no activity starts before. */
        val EARLIEST: LocalTime = LocalTime.of(7, 0)

        private val KINDS = SyntheticActivityKind.ROTATION
        private val LATEST_MORNING: LocalTime = LocalTime.of(10, 0)
        private val AFTERNOON: LocalTime = LocalTime.of(13, 0)
        private val EVENING: LocalTime = LocalTime.of(17, 30)
        private val WEEKEND_PARTS = listOf(DayPart.Morning, DayPart.Afternoon)
        private const val SATURDAY = 6
        private const val AWAKE_MINUTES = 17 * 60.0
        private const val BESIDE_ACTIVITIES = 0.35
        private const val SPORT_ENERGY = 0.35

        /** Salts of the noise. */
        private const val LENGTH = 19
        private const val EFFORT = 23
        private const val START = 24
        private const val PART = 25
    }
}
