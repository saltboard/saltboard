// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.fit

import kotlinx.serialization.Serializable

/** Where an activity's heart-rate zones come from. */
@Serializable
enum class HrZoneSource {
    /** The zones the watch used for this activity (FIT `time_in_zone` or `hr_zone`). */
    Watch,

    /**
     * Garmin's default zones (50, 60, 70, 80 and 90 % of the max heart rate) from the max heart
     * rate the watch had set; used when the file names no zones of its own.
     */
    MaxHrDefault,
}

/**
 * The heart-rate zones of an activity and the time spent in them (docs/ux-activity-extras.md 5.4).
 *
 * [lowBpm] = the lower bound of zones 1 to 5 (5 values, ascending); a heart rate in
 * `lowBpm[k]..<lowBpm[k + 1]` is zone k + 1, at or above `lowBpm[4]` zone 5, below `lowBpm[0]`
 * "below zone 1". [maxBpm] = the top of zone 5 (the max heart rate setting), when known.
 *
 * [seconds] = timer seconds (pauses excluded) in zones 1 to 5 and [belowSeconds] below zone 1:
 * the watch's own totals ([fromWatchTotals], the same numbers Garmin Connect shows) or counted
 * from the records.
 */
@Serializable
data class HrZones(
    val lowBpm: List<Int>,
    val maxBpm: Int? = null,
    val source: HrZoneSource = HrZoneSource.Watch,
    val seconds: List<Double> = emptyList(),
    val belowSeconds: Double = 0.0,
    val fromWatchTotals: Boolean = false,
) {
    /** Timer seconds in zones 1 to 5 together. */
    val totalSeconds: Double get() = seconds.sum()
}

/**
 * Heart-rate zones from the FIT messages: `time_in_zone` (216) of the session, else the `hr_zone`
 * (8) messages, else Garmin's default %-of-max zones from the max heart rate in `time_in_zone`,
 * `zones_target` (7) or `user_profile` (3). Never invented: without zones or a max heart rate, or
 * without heart-rate records, there are none.
 */
object FitHrZones {
    const val MESG_USER_PROFILE = 3
    const val MESG_ZONES_TARGET = 7
    const val MESG_HR_ZONE = 8
    const val MESG_TIME_IN_ZONE = 216

    // time_in_zone fields
    private const val TIZ_REFERENCE_MESG = 0
    private const val TIZ_TIME_IN_HR_ZONE = 2
    private const val TIZ_HR_ZONE_HIGH_BOUNDARY = 6
    private const val TIZ_MAX_HEART_RATE = 11

    // other fields
    private const val HR_ZONE_HIGH_BPM = 1
    private const val ZONES_TARGET_MAX_HR = 1
    private const val USER_PROFILE_DEFAULT_MAX_HR = 11
    private const val MESSAGE_INDEX = 254

    /** Zone floors of Garmin's default zones, as fractions of the max heart rate. */
    val DEFAULT_FRACTIONS = listOf(0.5, 0.6, 0.7, 0.8, 0.9)

    /** Heart rates outside this range (bpm) are not a zone setting anyone has. */
    private val PLAUSIBLE_BPM = 30..250

    /** Records further apart than this (s) do not count towards a zone (a pause or lost signal). */
    private const val MAX_GAP_S = FitStreams.MAX_GAP_S

    /** Every message type [fromMessages] reads. */
    val MESSAGES = setOf(MESG_USER_PROFILE, MESG_ZONES_TARGET, MESG_HR_ZONE, MESG_TIME_IN_ZONE)

    /** The array fields the parser must decode in full for [fromMessages]. */
    val ARRAYS: Map<Int, Set<Int>> = mapOf(
        MESG_TIME_IN_ZONE to setOf(TIZ_TIME_IN_HR_ZONE, TIZ_HR_ZONE_HIGH_BOUNDARY),
    )

    /**
     * The zones and time in them. [samples] are the records and [pauses] the timer pauses (FIT
     * seconds), for counting when the watch wrote no totals. Null when there are no zones, or no
     * heart rate at all.
     */
    internal fun fromMessages(
        messages: List<FitParser.Message>,
        samples: List<FitLaps.Sample>,
        pauses: List<LongRange>,
    ): HrZones? {
        val session = messages.firstOrNull {
            it.global == MESG_TIME_IN_ZONE &&
                it[TIZ_REFERENCE_MESG] == FitRuns.MESG_SESSION.toLong()
        }
        val zones = session?.let { zonesFromHighs(it.array(TIZ_HR_ZONE_HIGH_BOUNDARY)) }
            ?: zonesFromHighs(
                messages.filter { it.global == MESG_HR_ZONE }
                    .sortedBy { it[MESSAGE_INDEX] ?: Long.MAX_VALUE }
                    .map { it[HR_ZONE_HIGH_BPM] },
            )
            ?: defaultZones(maxHeartRate(messages, session))
            ?: return null
        val watch = session?.array(TIZ_TIME_IN_HR_ZONE)
            ?.takeIf {
                zones.source == HrZoneSource.Watch && it.size >= 6 &&
                    it.all { t -> t != null }
            }
            ?.map { it!! / 1000.0 }
        if (watch != null && watch.sum() > 0.0) {
            return zones.copy(
                seconds = watch.subList(1, 6),
                belowSeconds = watch[0],
                fromWatchTotals = true,
            )
        }
        val counted = secondsInZones(samples, zones.lowBpm, pauses)
        if (counted.sum() <= 0.0) return null
        return zones.copy(seconds = counted.drop(1), belowSeconds = counted[0])
    }

    /**
     * Zones from the high boundaries of zones 0 to 5 (bpm; zone 0 = below zone 1), as FIT
     * `hr_zone_high_boundary` and the `hr_zone` messages give them: zone k runs from the top of
     * zone k − 1 to its own top. Null unless there are 6 plausible, ascending values.
     */
    internal fun zonesFromHighs(highs: List<Long?>): HrZones? {
        if (highs.size < 6) return null
        val values = highs.take(6).map { it?.toInt() ?: return null }
        if (values.any { it !in PLAUSIBLE_BPM }) return null
        if (values.zipWithNext().any { (a, b) -> b <= a }) return null
        return HrZones(lowBpm = values.take(5), maxBpm = values[5], source = HrZoneSource.Watch)
    }

    /** Garmin's default zones for [maxHr] (bpm): floors at 50, 60, 70, 80 and 90 %. */
    internal fun defaultZones(maxHr: Int?): HrZones? {
        val max = maxHr?.takeIf { it in PLAUSIBLE_BPM } ?: return null
        return HrZones(
            lowBpm = DEFAULT_FRACTIONS.map { Math.round(it * max).toInt() },
            maxBpm = max,
            source = HrZoneSource.MaxHrDefault,
        )
    }

    /** The max heart rate setting: `time_in_zone`, then `zones_target`, then `user_profile`. */
    private fun maxHeartRate(messages: List<FitParser.Message>, session: FitParser.Message?): Int? =
        listOfNotNull(
            session?.get(TIZ_MAX_HEART_RATE),
            messages.firstOrNull { it.global == MESG_ZONES_TARGET }?.get(ZONES_TARGET_MAX_HR),
            messages.firstOrNull { it.global == MESG_USER_PROFILE }
                ?.get(USER_PROFILE_DEFAULT_MAX_HR),
        ).map { it.toInt() }.firstOrNull { it in PLAUSIBLE_BPM }

    /**
     * Timer seconds per zone from the 1 s records: index 0 = below zone 1, 1..5 = zones 1 to 5.
     * Each record's heart rate holds until the next record; gaps over [MAX_GAP_S] and [pauses]
     * count for nothing.
     */
    internal fun secondsInZones(
        samples: List<FitLaps.Sample>,
        lowBpm: List<Int>,
        pauses: List<LongRange>,
    ): List<Double> {
        val out = DoubleArray(6)
        for (i in 0 until samples.size - 1) {
            val a = samples[i]
            val hr = a.hr ?: continue
            val dt = samples[i + 1].ts - a.ts
            if (dt <= 0 || dt > MAX_GAP_S) continue
            if (pauses.any { a.ts >= it.first && a.ts < it.last }) continue
            out[zoneOf(hr, lowBpm)] += dt.toDouble()
        }
        return out.toList()
    }

    /** Zone (1 to 5) of [bpm], or 0 below zone 1. */
    fun zoneOf(bpm: Number, lowBpm: List<Int>): Int {
        val v = bpm.toDouble()
        val above = lowBpm.indexOfLast { v >= it }
        return above + 1
    }
}
