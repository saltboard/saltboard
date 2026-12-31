// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.annotation.StringRes
import io.github.saltboard.R
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.metric.PaceLength
import io.github.saltboard.core.metric.averageSpeedMps
import io.github.saltboard.core.metric.movingSeconds
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.WATT_SYMBOL
import io.github.saltboard.core.ui.art.Comparison
import io.github.saltboard.core.ui.art.ComparisonUnit
import io.github.saltboard.core.units.LengthUnit
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.model.ActivitySummary
import kotlin.math.roundToLong

/**
 * A number and its unit symbol; the unit is rendered smaller (design.md 2.2). [per] marks a pace
 * per that length (`/100 m`, `/100 yd`, `/500 m`), which screen readers hear in words ("2:05 per
 * 500 meters") instead of the symbol.
 */
data class StatValue(val number: String, val unit: String = "", val per: PaceLength? = null)

/** The symbol of steps or strokes per minute in the stat tiles, the same in every language. */
internal const val CADENCE_SYMBOL = "spm"

/**
 * One tile of the stats grid. [dimmed] = shown greyed out with a caveat (wrist HR in water,
 * unreliable elevation). [comparison] = the playful comparison ("≈ 1½ palms",
 * docs/ux-activity-extras.md 1.4), shown in the tile's info sheet when the "Surf art" setting is
 * on, never inside the tile (tiles keep one height). [info] = what else the info sheet explains; a
 * dimmed tile gets its caveat ([StatInfo.forDimmed]).
 */
data class StatItem(
    @param:StringRes val label: Int,
    val value: StatValue,
    val dimmed: Boolean = false,
    val comparison: Comparison? = null,
    val info: StatInfo? = StatInfo.forDimmed(label, dimmed),
) {
    /**
     * Whether the tile shows an ⓘ and opens its info sheet on tap (docs/ux-activity-extras.md
     * 1.2.1: an ⓘ always means "tap for details", a tile without one has nothing to explain):
     * always for [info], for a [comparison] only with Surf art on.
     */
    fun hasInfoSheet(surfArt: Boolean): Boolean = info != null || (surfArt && comparison != null)
}

/** What a stat tile's info sheet explains besides a comparison. */
enum class StatInfo {
    /**
     * Garmin's sweat-loss estimate: "Garmin estimate" and how to read it
     * (docs/ux-activity-extras.md 1.2).
     */
    SweatLoss,

    /** Wrist heart rate in water: why it is less accurate and what Avg / Max mean (health.md 5). */
    WaterHeartRate,

    /** The watch recorded invalid altitude, so the elevation gain is unreliable (section 2.1). */
    UnreliableElevation,
    ;

    companion object {
        /**
         * The caveat of a [dimmed] tile: elevation gain or heart rate in water; none when not
         * dimmed.
         */
        fun forDimmed(@StringRes label: Int, dimmed: Boolean): StatInfo? = when {
            !dimmed -> null
            label == R.string.act_stat_elevation_gain -> UnreliableElevation
            else -> WaterHeartRate
        }
    }
}

/**
 * Adds the sweat-loss tile ([ml] of Garmin's estimate, in [units]) to the session stats: right
 * after the Intensity tile when there is one (so it shares its row), else at the end. Missing or 0
 * adds nothing.
 */
fun withSweatLossTile(stats: List<StatItem>, ml: Double?, units: UnitSystem): List<StatItem> {
    if (ml == null || ml <= 0.0) return stats
    val volume = Format.volumeMeasure(ml, units)
    val tile = StatItem(
        R.string.act_sweat_loss,
        StatValue(volume.number, volume.unit.symbol),
        info = StatInfo.SweatLoss,
    )
    val at = stats.indexOfFirst { it.label == R.string.act_stat_intensity_minutes }
    return if (at < 0) stats + tile else stats.take(at + 1) + tile + stats.drop(at + 1)
}

/** Labels of the tiles a rowing split follows: the distance and the time of the session. */
private val SPLIT_LEADS = listOf(
    R.string.act_stat_distance,
    R.string.act_stat_duration,
    R.string.act_stat_session_time,
)

/**
 * Adds the "Avg split" tile ([split], the rowing pace per 500 m, #260) right after the distance and
 * the duration, which move to the front: rowers judge a session by these three, as the rowing
 * machine's monitor shows them. The [moving] time follows where [stats] do not have it. Without a
 * split nothing changes.
 */
fun withSplitTile(
    stats: List<StatItem>,
    split: StatValue?,
    moving: StatValue? = null,
): List<StatItem> {
    if (split == null) return stats
    val leads = SPLIT_LEADS.mapNotNull { label -> stats.firstOrNull { it.label == label } }
    val rest = stats - leads.toSet()
    val movingTile = moving?.takeIf { rest.none { it.label == R.string.act_stat_moving_time } }
        ?.let { StatItem(R.string.act_stat_moving_time, it) }
    return leads + StatItem(R.string.act_stat_avg_split, split) + listOfNotNull(movingTile) + rest
}

/**
 * The moving time of [s] where it is shown as another time than the duration, else null. It stands
 * with the duration and the pace, which counts only this time.
 */
fun movingTimeOf(s: ActivitySummary): StatValue? =
    ActivityFormat.duration(s.movingSeconds)?.takeIf { it != ActivityFormat.duration(s.duration) }

/** The grid's rows: [columns] tiles per row in order, the last row padded by the screen. */
fun statRows(stats: List<StatItem>, columns: Int): List<List<StatItem>> =
    stats.chunked(columns.coerceAtLeast(1))

/** Which stats layout an activity gets. */
enum class DetailKind {
    Run,
    Walk,
    Swim,
    Wakesurf,
    WaterSport,
    Cycling,
    Generic,
    ;

    /** Wrist HR is unreliable in water (health.md 5). */
    val isWater: Boolean get() = this == Swim || this == Wakesurf || this == WaterSport

    companion object {
        fun of(typeKey: String?): DetailKind {
            val key = typeKey.orEmpty().lowercase()
            if ("swim" in key) return Swim
            if ("wake" in key || "surf" in key) return Wakesurf
            return when (ActivityGroup.fromTypeKey(key)) {
                ActivityGroup.Run -> Run
                ActivityGroup.Walk -> Walk
                ActivityGroup.Bike -> Cycling
                ActivityGroup.WaterSports -> WaterSport
                ActivityGroup.Swim -> Swim
                else -> Generic
            }
        }
    }
}

/**
 * Calories of an activity as displayed (ux-activity-extras.md §6): [total] = [active] + [resting],
 * from Garmin's `calories` and `bmrCalories`. Rounded so the parts always add up to the shown
 * total: active = round(total) - round(resting). [active]/[resting] are null when the split is not
 * valid; the screen then shows a plain Calories tile.
 */
data class CaloriesBreakdown(val total: Long, val active: Long?, val resting: Long?) {
    val hasParts: Boolean get() = active != null && resting != null

    companion object {
        fun of(calories: Double?, bmrCalories: Double?): CaloriesBreakdown? {
            val total = calories?.takeIf { it > 0.0 } ?: return null
            val shownTotal = total.roundToLong()
            if (ActivityFormat.activeCalories(total, bmrCalories) ==
                null
            ) {
                return CaloriesBreakdown(shownTotal, null, null)
            }
            val resting = bmrCalories!!.roundToLong()
            val active = shownTotal - resting
            if (resting <= 0 || active <= 0) return CaloriesBreakdown(shownTotal, null, null)
            return CaloriesBreakdown(shownTotal, active, resting)
        }
    }
}

/**
 * The stats grid always ends with calories: a plain 1/3 "Calories" tile when there is no valid
 * split (the full-width breakdown tile is drawn by the screen otherwise). No tile without a total.
 */
fun withCaloriesTile(stats: List<StatItem>, calories: CaloriesBreakdown?): List<StatItem> =
    if (calories == null || calories.hasParts) {
        stats
    } else {
        stats +
            StatItem(
                R.string.act_stat_calories,
                StatValue(Format.integer(calories.total), Format.kcalSymbol()),
            )
    }

/**
 * Per-type stats grid (product.md 5, health.md 5). Missing values are dropped, never shown as "–".
 * Elevation gain of runs, walks, hikes and rides carries a palm comparison, the distance of an
 * [openWater] swim a pool-length one (docs/ux-activity-extras.md 1.4). With [elevationUnreliable]
 * the gain is dimmed and gets no comparison: it is Garmin's value, but built on invalid altitude. A
 * swim's distance, pace and stroke distance are in [swimUnit] ([ActivityRuns.swimUnit]).
 */
fun statsFor(
    kind: DetailKind,
    s: ActivitySummary,
    openWater: Boolean = false,
    elevationUnreliable: Boolean = false,
    units: UnitSystem = UnitSystem.Metric,
    swimUnit: LengthUnit = LengthUnit.Meters,
): List<StatItem> {
    val f = ActivityFormat
    val items = mutableListOf<StatItem>()
    fun add(
        @StringRes label: Int,
        value: StatValue?,
        dimmed: Boolean = false,
        comparison: Comparison? = null,
    ) {
        if (value != null) items += StatItem(label, value, dimmed, comparison)
    }
    val averageSpeed = s.averageSpeedMps
    val water = kind.isWater
    val gainMeters = s.elevationGain?.takeIf {
        !water && it > 0.0 &&
            it != ActivityFormat.ELEVATION_SENTINEL
    }
    val elevationGain = gainMeters?.let { f.elevation(it, units) }
    val palms = if (!elevationUnreliable &&
        (kind == DetailKind.Run || kind == DetailKind.Walk || kind == DetailKind.Cycling)
    ) {
        Comparison.of(gainMeters, ComparisonUnit.Palm)
    } else {
        null
    }
    val intensity = f.intensityMinutes(s.moderateIntensityMinutes, s.vigorousIntensityMinutes)
        ?.takeIf { it > 0 }?.let { StatValue(Format.integer(it), Format.minutesSymbol()) }
    val steps = s.steps?.takeIf { it > 0 }?.let { StatValue(Format.integer(it)) }
    val trainingEffect = s.trainingEffect?.takeIf {
        it > 0.0
    }?.let { StatValue(Format.decimal(it)) }
    val power = s.averagePower?.takeIf { it > 0.0 }
        ?.let { StatValue(Format.integer(it), WATT_SYMBOL) }

    when (kind) {
        DetailKind.Run -> {
            add(R.string.act_stat_distance, f.distance(s.distance, units))
            add(R.string.act_stat_duration, f.duration(s.duration))
            add(R.string.act_stat_avg_pace, f.pace(averageSpeed, units))
            add(R.string.act_stat_moving_time, movingTimeOf(s))
            add(R.string.act_stat_avg_hr, f.bpm(s.averageHR))
            add(R.string.act_stat_max_hr, f.bpm(s.maxHR))
            add(
                R.string.act_stat_cadence,
                s.averageRunCadence?.takeIf {
                    it > 0.0
                }?.let { StatValue(Format.integer(it), CADENCE_SYMBOL) },
            )
            add(
                R.string.act_stat_stride,
                s.strideLength?.takeIf {
                    it > 0.0
                }?.let {
                    val stride = Format.shortLengthMeasure(it / 100.0, units)
                    StatValue(stride.number, stride.unit.symbol)
                },
            )
            add(
                R.string.act_stat_elevation_gain,
                elevationGain,
                dimmed = elevationUnreliable,
                comparison = palms,
            )
            add(R.string.act_stat_power, power)
            add(R.string.act_stat_training_effect, trainingEffect)
            add(R.string.act_stat_intensity_minutes, intensity)
        }

        DetailKind.Walk -> {
            add(R.string.act_stat_distance, f.distance(s.distance, units))
            add(R.string.act_stat_duration, f.duration(s.duration))
            add(R.string.act_stat_avg_pace, f.pace(averageSpeed, units))
            add(R.string.act_stat_moving_time, movingTimeOf(s))
            add(R.string.act_stat_steps, steps)
            add(R.string.act_stat_avg_hr, f.bpm(s.averageHR))
            add(
                R.string.act_stat_elevation_gain,
                elevationGain,
                dimmed = elevationUnreliable,
                comparison = palms,
            )
            add(R.string.act_stat_intensity_minutes, intensity)
        }

        DetailKind.Swim -> {
            add(
                // Only open water is measured by GPS; a pool counts lengths.
                if (openWater) R.string.act_stat_distance_approx else R.string.act_stat_distance,
                f.swim(s.distance, swimUnit, openWater),
                comparison = if (openWater) {
                    Comparison.of(
                        s.distance,
                        ComparisonUnit.PoolLength,
                    )
                } else {
                    null
                },
            )
            add(R.string.act_stat_duration, f.duration(s.duration))
            add(
                R.string.act_stat_avg_pace,
                f.pacePerLength(averageSpeed, PaceLength.swim(swimUnit)),
            )
            add(
                R.string.act_stat_swolf,
                s.averageSWOLF?.takeIf {
                    it > 0.0
                }?.let { StatValue(Format.integer(it)) },
            )
            add(
                R.string.act_stat_strokes,
                s.totalNumberOfStrokes?.takeIf {
                    it > 0.0
                }?.let { StatValue(Format.integer(it)) },
            )
            add(
                R.string.act_stat_stroke_rate,
                s.averageSwimCadence?.takeIf {
                    it > 0.0
                }?.let { StatValue(Format.integer(it), CADENCE_SYMBOL) },
            )
            add(
                R.string.act_stat_stroke_distance,
                s.averageStrokeDistance?.takeIf {
                    it > 0.0
                }?.let {
                    val length = Format.decimal(it / swimUnit.meters, 2)
                    StatValue(length, swimUnit.measureUnit.symbol)
                },
            )
            add(
                R.string.act_stat_water_temp,
                s.averageTemperature?.let {
                    val temperature = Format.temperatureMeasure(it, units)
                    StatValue(temperature.number, temperature.unit.symbol)
                },
            )
            add(R.string.act_stat_moving_time, f.duration(s.movingSeconds))
            add(R.string.act_stat_avg_hr, f.bpm(s.averageHR), dimmed = true)
            add(R.string.act_stat_max_hr, f.bpm(s.maxHR), dimmed = true)
        }

        DetailKind.Wakesurf, DetailKind.WaterSport -> {
            add(R.string.act_stat_session_time, f.duration(s.duration))
            add(R.string.act_stat_max_speed, f.speed(s.maxSpeed, units))
            add(R.string.act_stat_avg_speed, f.speed(averageSpeed, units))
            add(R.string.act_stat_distance, f.distance(s.distance, units))
            add(R.string.act_stat_moving_time, f.duration(s.movingSeconds))
            add(R.string.act_stat_avg_hr, f.bpm(s.averageHR), dimmed = true)
            add(R.string.act_stat_max_hr, f.bpm(s.maxHR), dimmed = true)
        }

        DetailKind.Cycling -> {
            add(R.string.act_stat_distance, f.distance(s.distance, units))
            add(R.string.act_stat_duration, f.duration(s.duration))
            add(R.string.act_stat_avg_speed, f.speed(averageSpeed, units))
            add(R.string.act_stat_moving_time, movingTimeOf(s))
            add(R.string.act_stat_max_speed, f.speed(s.maxSpeed, units))
            add(
                R.string.act_stat_elevation_gain,
                elevationGain,
                dimmed = elevationUnreliable,
                comparison = palms,
            )
            add(R.string.act_stat_avg_hr, f.bpm(s.averageHR))
            add(R.string.act_stat_max_hr, f.bpm(s.maxHR))
            add(R.string.act_stat_power, power)
            add(R.string.act_stat_intensity_minutes, intensity)
        }

        DetailKind.Generic -> {
            add(R.string.act_stat_duration, f.duration(s.duration))
            add(R.string.act_stat_avg_hr, f.bpm(s.averageHR))
            add(R.string.act_stat_max_hr, f.bpm(s.maxHR))
            add(R.string.act_stat_training_effect, trainingEffect)
            add(R.string.act_stat_steps, steps)
            add(R.string.act_stat_distance, f.distance(s.distance, units))
            add(R.string.act_stat_intensity_minutes, intensity)
        }
    }
    return items
}
