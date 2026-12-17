// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import io.github.saltboard.core.ui.normalizedTypeKey

/**
 * Semantic colors that are NOT part of the Material ColorScheme (design.md 2.1):
 * trend colors, data-series colors and activity identity colors. They do not follow dynamic color.
 * Always pair them with an icon or a word, never color alone.
 *
 * Data series (`series*`): rings and chart series always use these fixed tokens, never the dynamic
 * `secondary`/`tertiary` roles, so data never turns grey in dark mode or with a low-chroma wallpaper
 * (design.md §12). Steps is the brand teal and doubles as the chart accent
 * (today's / selected bar). Contrast and CVD checks: design.md 2.1.
 */
@Immutable
data class SaltboardColors(
    val trendGood: Color,
    val trendNeutral: Color,
    val trendWarn: Color,
    val trendBad: Color,
    val seriesSteps: Color,
    val seriesIntensity: Color,
    val seriesBattery: Color,
    /** Calories ("sunset coral", from the app icon's boards): the hero's calories bar (docs/ux-home.md section 8). */
    val seriesCalories: Color,
    val activityRun: Color,
    val activityBike: Color,
    val activitySwim: Color,
    val activityWater: Color,
    val activityWalk: Color,
    val activityStrength: Color,
    val activityOther: Color,
) {
    fun forActivity(group: ActivityGroup): Color = when (group) {
        ActivityGroup.Run -> activityRun
        ActivityGroup.Bike -> activityBike
        ActivityGroup.Swim -> activitySwim
        ActivityGroup.WaterSports -> activityWater
        ActivityGroup.Walk -> activityWalk
        ActivityGroup.StrengthCardio -> activityStrength
        ActivityGroup.Other -> activityOther
    }

    /**
     * Track of a ring or an empty bar for [series]: the series hue at 24% over
     * `surfaceContainerHighest`, so an empty ring still shows its color.
     */
    fun seriesTrack(series: Color, surfaceContainerHighest: Color): Color =
        series.copy(alpha = 0.24f).compositeOver(surfaceContainerHighest)
}

val SaltboardLightExtendedColors = SaltboardColors(
    trendGood = Color(0xFF1A6B3C),
    trendNeutral = Color(0xFF5A6461),
    trendWarn = Color(0xFF8A5000),
    trendBad = Color(0xFFB3261E),
    seriesSteps = Color(0xFF00806E),
    seriesIntensity = Color(0xFFA86400),
    seriesBattery = Color(0xFF1F6FD1),
    seriesCalories = Color(0xFFB83A4B),
    activityRun = Color(0xFFB35900),
    activityBike = Color(0xFF0061A4),
    activitySwim = Color(0xFF00739A),
    activityWater = Color(0xFF007A5E),
    activityWalk = Color(0xFF6750A4),
    activityStrength = Color(0xFFA03B7A),
    activityOther = Color(0xFF5A6461),
)

val SaltboardDarkExtendedColors = SaltboardColors(
    trendGood = Color(0xFF7DDB9B),
    trendNeutral = Color(0xFFBEC9C5),
    trendWarn = Color(0xFFFFB870),
    trendBad = Color(0xFFFFB4AB),
    seriesSteps = Color(0xFF2DE0C4),
    seriesIntensity = Color(0xFFFFB23E),
    seriesBattery = Color(0xFF7AA7FF),
    seriesCalories = Color(0xFFFF8A80),
    activityRun = Color(0xFFFFB067),
    activityBike = Color(0xFF9ECAFF),
    activitySwim = Color(0xFF7FD0F5),
    activityWater = Color(0xFF5FE0B4),
    activityWalk = Color(0xFFCFBCFF),
    activityStrength = Color(0xFFFFAEDA),
    activityOther = Color(0xFFBEC9C5),
)

val LocalSaltboardColors = staticCompositionLocalOf { SaltboardLightExtendedColors }

/** Activity type groups of design.md (one color + one icon each). */
enum class ActivityGroup {
    Run,
    Bike,
    Swim,
    WaterSports,
    Walk,
    StrengthCardio,
    Other,
    ;

    companion object {
        /**
         * Garmin's indoor cardio machines. They are matched by exact key, before the substring
         * rules, because their keys can hold the words of other groups.
         */
        private val INDOOR_CARDIO_KEYS = setOf("indoor_rowing", "elliptical", "stair_climbing")

        /**
         * Maps a Garmin `typeKey` (e.g. `open_water_swimming`, `rowing_v2`) to its group. Indoor
         * cardio machines go to [StrengthCardio]; `rowing` (on the water) is a water sport.
         */
        fun fromTypeKey(typeKey: String?): ActivityGroup {
            val key = normalizedTypeKey(typeKey.orEmpty())
            return when {
                key in INDOOR_CARDIO_KEYS -> StrengthCardio

                "run" in key -> Run

                "cycl" in key || "bik" in key || "ride" in key -> Bike

                "swim" in key -> Swim

                isWaterSport(key) -> WaterSports

                "walk" in key || "hik" in key -> Walk

                "strength" in key || "cardio" in key || "hiit" in key || "fitness" in key ||
                    "yoga" in key ||
                    "pilates" in key -> StrengthCardio

                else -> Other
            }
        }

        /** Words of Garmin's board, boat and sail keys (`kiteboarding_v2`, `wing_foiling`). */
        private val WATER_SPORT_WORDS = listOf("surf", "wake", "kite", "foil", "kayak", "sail")

        /**
         * A water sport by its normalized [key]: `rowing` on the water exactly (not every key
         * holding "row"), paddling but not paddle tennis, water skiing but not snow skiing.
         */
        private fun isWaterSport(key: String): Boolean = when {
            key == "rowing" || key == "sup" -> true
            WATER_SPORT_WORDS.any { it in key } -> true
            "paddl" in key -> "tennis" !in key
            else -> "water" in key && "ski" in key
        }
    }
}
