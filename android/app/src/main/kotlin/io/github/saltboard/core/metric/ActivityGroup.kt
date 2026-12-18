// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

/**
 * Activity type groups of design.md: which Garmin sports count together. Each group has one color
 * and one icon, kept with the theme (`SaltboardColors.forActivity`, `ActivityGroup.icon`).
 */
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

/** `wakeboarding_v2`, `resort_skiing_snowboarding_ws`: Garmin's version suffixes. */
private val VERSION_SUFFIX = Regex("(_v\\d+|_ws)$")

/** [typeKey] in lower case without Garmin's version suffix. */
fun normalizedTypeKey(typeKey: String): String = typeKey.lowercase().replace(VERSION_SUFFIX, "")
