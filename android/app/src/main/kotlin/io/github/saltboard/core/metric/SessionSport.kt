// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

/** Sport families with their own hero and secondary metrics (3.2 table). */
enum class SessionSport {
    WaterSport,
    Run,
    Walk,
    Hike,
    Ride,
    PoolSwim,
    OpenWater,
    Other,
    ;

    companion object {
        fun of(typeKey: String?): SessionSport {
            val k = typeKey.orEmpty().lowercase()
            return when {
                "open_water" in k -> OpenWater

                "swim" in k -> PoolSwim

                "wake" in k || "surf" in k || "kite" in k || "paddl" in k || "sail" in k ||
                    "water" in k ||
                    "foil" in k -> WaterSport

                "run" in k -> Run

                "hik" in k || "mountaineer" in k -> Hike

                "walk" in k -> Walk

                "cycl" in k || "bik" in k || "ride" in k -> Ride

                else -> Other
            }
        }
    }
}
