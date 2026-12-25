// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

import io.github.saltboard.data.model.BodyBatteryDay
import io.github.saltboard.data.model.DailySummary
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Garmin's latest Body Battery of a day, the one number that Today, the list of all metrics and the
 * Body Battery detail show for a day that still runs.
 *
 * @property atHours when it was measured, in local hours since the day's midnight (0..24): how far
 *   the watch's data reaches. Null when Garmin does not say.
 */
data class BodyBatteryLevel(val level: Int, val atHours: Double?) {
    companion object {
        private const val MILLIS_PER_HOUR = 3_600_000.0
        private const val HOURS_PER_DAY = 24.0

        /**
         * The level of [date] in its [summary], null without one. It is dated by how far the
         * summary's data reaches: Garmin's list of the [day] holds only a few points (its turns),
         * and is an answer of its own, so its last point can be hours older than the level or,
         * read later, newer. That point counts only where the summary names no end. An end after
         * [nowMillis] is not a time of a measurement and is ignored.
         */
        fun of(
            summary: DailySummary,
            day: BodyBatteryDay?,
            date: LocalDate,
            zone: ZoneId,
            nowMillis: Long,
        ): BodyBatteryLevel? {
            val level = summary.bodyBatteryMostRecentValue?.takeIf { it >= 0 } ?: return null
            val covered = summary.coveredUntil
                ?.takeIf { it.toEpochMilli() <= nowMillis }
                ?.let { hoursSinceMidnight(it, date, zone).coerceAtMost(HOURS_PER_DAY) }
                ?.takeIf { it >= 0 }
            val at = covered ?: samples(day, date, zone).lastOrNull()?.first
            return BodyBatteryLevel(level, at)
        }

        /** The points of the [day] of [date] as local hours since midnight and level, ascending. */
        fun samples(
            day: BodyBatteryDay?,
            date: LocalDate,
            zone: ZoneId,
        ): List<Pair<Double, Double>> = day?.samples().orEmpty()
            .map {
                hoursSinceMidnight(Instant.ofEpochMilli(it.timestampMs), date, zone) to it.value
            }
            .filter { (hours, level) -> hours in 0.0..HOURS_PER_DAY && level >= 0 }
            .sortedBy { (hours, _) -> hours }

        private fun hoursSinceMidnight(at: Instant, date: LocalDate, zone: ZoneId): Double {
            val midnight = date.atStartOfDay(zone).toInstant()
            return Duration.between(midnight, at).toMillis() / MILLIS_PER_HOUR
        }
    }
}
