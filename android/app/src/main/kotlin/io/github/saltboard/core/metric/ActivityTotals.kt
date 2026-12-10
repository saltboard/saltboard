// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

import io.github.saltboard.core.ui.theme.ActivityGroup
import io.github.saltboard.data.model.ActivityListItem

/*
 * Totals of a set of activities for the one-line summaries above activity lists
 * (docs/ux-activity-summaries.md): the Activities tab, Today's activities and Week/Month
 * "Activities by type". Pure and unit-tested in ActivityTotalsTest; formatting happens in
 * `ActivityTotalsLine`.
 */

/**
 * One activity as the summaries see it, whatever list it came from (the activity search or the
 * local index).
 *
 * @property typeKey Garmin `typeKey`, e.g. `wakesurfing`.
 * @property durationS duration in seconds (Garmin `duration`, as the rows show it); null when
 *   unknown.
 * @property distanceM distance in meters; null when unknown.
 * @property activeKcal active calories (total minus resting) in kcal; null when Garmin gave no
 *   valid split.
 */
data class SummaryActivity(
    val typeKey: String,
    val durationS: Double? = null,
    val distanceM: Double? = null,
    val activeKcal: Double? = null,
)

/**
 * Totals of a set of activities.
 *
 * @property count number of activities.
 * @property durationS total time in seconds (0 when none has a duration).
 * @property waterS time of swims and water sports in seconds, included in [durationS].
 * @property allInWater every activity of the set is a swim or a water sport (then only the water
 *   time shows).
 * @property distanceM distance in meters of the activities where distance means something
 *   ([ActivityTotals.countsDistance]); null when that sum is 0.
 * @property activeKcal sum of the activities' valid active calories; null when none has one.
 */
data class ActivityTotals(
    val count: Int,
    val durationS: Double,
    val waterS: Double,
    val allInWater: Boolean,
    val distanceM: Double?,
    val activeKcal: Double?,
) {
    /**
     * The parts of the summary line in their order (count, distance, time, water time, active
     * kcal); parts without data are left out, never shown as 0.
     *
     * @param withCount false where the count is already on screen (Today's rows, the Week/Month
     *   card header).
     */
    fun parts(withCount: Boolean): List<SummaryPart> = buildList {
        if (withCount && count > 0) add(SummaryPart.Count(count))
        distanceM?.let { add(SummaryPart.Distance(it)) }
        when {
            // All in the water: one part, a separate total would repeat the same number.
            allInWater -> if (waterS > 0.0) add(SummaryPart.WaterTime(waterS))

            else -> {
                if (durationS > 0.0) add(SummaryPart.Time(durationS))
                if (waterS > 0.0) add(SummaryPart.WaterTime(waterS, share = true))
            }
        }
        activeKcal?.let { add(SummaryPart.ActiveKcal(it)) }
    }

    companion object {
        /** Sums [activities] by the rules of docs/ux-activity-summaries.md section 3. */
        fun of(activities: List<SummaryActivity>): ActivityTotals {
            val water = activities.filter { isInWater(it.typeKey) }
            val kcal = activities.mapNotNull { it.activeKcal?.takeIf { k -> k > 0.0 } }
            return ActivityTotals(
                count = activities.size,
                durationS = activities.sumOf { it.durationS.positive() },
                waterS = water.sumOf { it.durationS.positive() },
                allInWater = activities.isNotEmpty() && water.size == activities.size,
                distanceM = activities.filter { countsDistance(it.typeKey) }
                    .sumOf { it.distanceM.positive() }
                    .takeIf { it > 0.0 },
                activeKcal = kcal.takeIf { it.isNotEmpty() }?.sum(),
            )
        }

        /** Swims and water sports: their time is "in the water". */
        fun isInWater(typeKey: String): Boolean = ActivityGroup.fromTypeKey(typeKey).let {
            it == ActivityGroup.Swim || it == ActivityGroup.WaterSports
        }

        /**
         * Whether an activity's distance belongs in a total: not for strength/cardio (indoor, no
         * real distance) and not for board sports at a spot (any `surf` or `wake` type), where the
         * GPS distance behind a boat or while paddling out is noise.
         */
        fun countsDistance(typeKey: String): Boolean {
            val key = typeKey.lowercase()
            if ("surf" in key || "wake" in key) return false
            return ActivityGroup.fromTypeKey(typeKey) != ActivityGroup.StrengthCardio
        }

        /**
         * Active calories as Garmin Connect shows them: total minus the resting (BMR) part. Null
         * when a value is missing or invalid (resting <= 0, resting > total, active <= 0), never
         * coerced to 0 (ux-activity-extras.md §6).
         */
        fun activeCalories(total: Double?, bmr: Double?): Double? {
            if (total == null || bmr == null) return null
            if (total <= 0.0 || bmr <= 0.0 || bmr > total) return null
            return (total - bmr).takeIf { it > 0.0 }
        }

        private fun Double?.positive(): Double = this?.takeIf { it > 0.0 } ?: 0.0
    }
}

/** One part of the summary line; numbers in the units of [ActivityTotals]. */
sealed interface SummaryPart {
    /** "8 activities". */
    data class Count(val count: Int) : SummaryPart

    /** "24.6 km", [meters] > 0. */
    data class Distance(val meters: Double) : SummaryPart

    /** Total time, "6h 40m". */
    data class Time(val seconds: Double) : SummaryPart

    /**
     * "2h 10m in the water". [share] is true when it follows a total [Time] (a mixed set): screen
     * readers then say "of which".
     */
    data class WaterTime(val seconds: Double, val share: Boolean = false) : SummaryPart

    /** "1,240 active kcal". */
    data class ActiveKcal(val kcal: Double) : SummaryPart
}

/** This search row as a [SummaryActivity]. */
fun ActivityListItem.toSummaryActivity(): SummaryActivity = SummaryActivity(
    typeKey = typeKey,
    durationS = duration,
    distanceM = distance,
    activeKcal = ActivityTotals.activeCalories(calories, bmrCalories),
)
