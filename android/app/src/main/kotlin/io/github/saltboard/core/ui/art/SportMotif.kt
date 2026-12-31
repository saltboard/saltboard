// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import io.github.saltboard.core.metric.isRowing
import io.github.saltboard.core.metric.normalizedTypeKey

/**
 * Sport motif of the surf art (design.md "Surf art"): which header scene and list accent an
 * activity type gets. Water sports first (the app's focus), then the other sports in the same
 * style.
 */
enum class SportMotif(val accent: GlyphAccent) {
    Wakesurf(GlyphAccent.Water),
    Wakeboard(GlyphAccent.Water),
    Surf(GlyphAccent.Water),
    Kitesurf(GlyphAccent.Water),
    Windsurf(GlyphAccent.Water),
    Wingfoil(GlyphAccent.Water),

    /** Surf foil, e-foil, pump foil: the board flying on its foil without a wing or kite. */
    Foil(GlyphAccent.Water),
    Sup(GlyphAccent.Water),
    Waterski(GlyphAccent.Water),

    /** Rowing on the water; the machine is [Rowing]. */
    Scull(GlyphAccent.Water),
    Kayak(GlyphAccent.Water),
    Sailing(GlyphAccent.Water),
    Run(GlyphAccent.Road),
    Trail(GlyphAccent.Hills),
    Walk(GlyphAccent.Hills),
    Hike(GlyphAccent.Hills),
    PoolSwim(GlyphAccent.Lane),
    OpenWater(GlyphAccent.Water),
    Bike(GlyphAccent.Road),

    // The gym (gym.py, machines.py, mats.py): the same room everywhere, each sport with its own
    // machine or mat, and the climbing wall (climbing.py).
    Rowing(GlyphAccent.None),
    Strength(GlyphAccent.None),
    Cardio(GlyphAccent.None),
    Elliptical(GlyphAccent.None),
    Stairs(GlyphAccent.None),
    Yoga(GlyphAccent.None),
    Pilates(GlyphAccent.None),
    Climbing(GlyphAccent.None),

    // Winter family (winter.py, docs/ux-art.md §8): always snow, and Surf mode's
    // twist in the tropics.
    AlpineSki(GlyphAccent.Hills),
    Snowboard(GlyphAccent.Hills),
    SkiTouring(GlyphAccent.Hills),
    XcClassic(GlyphAccent.Hills),
    XcSkate(GlyphAccent.Hills),
    Snowshoe(GlyphAccent.Hills),
    IceSkate(GlyphAccent.None),

    // Board family on land (families.py): the promenade in the setting's environment.
    Skateboard(GlyphAccent.Road),
    InlineSkate(GlyphAccent.Road),
    Scooter(GlyphAccent.Road),

    // Racket and court sports (courts.py): outdoor courts in the setting, the rest in a hall.
    Tennis(GlyphAccent.None),
    Padel(GlyphAccent.None),
    Pickleball(GlyphAccent.None),
    Badminton(GlyphAccent.None),
    TableTennis(GlyphAccent.None),
    Squash(GlyphAccent.None),

    // Other ball games (ball_games.py): a court, a pitch and a golf course in the setting.
    Basketball(GlyphAccent.None),
    Football(GlyphAccent.None),
    Golf(GlyphAccent.None),

    // More running and cycling (families.py): the biggest audience gets its own scenes.
    Track(GlyphAccent.Road),
    Treadmill(GlyphAccent.None),
    Mtb(GlyphAccent.Hills),
    Gravel(GlyphAccent.Road),
    IndoorBike(GlyphAccent.None),
    ;

    /**
     * An indoor sport: its scene is a gym, hall or pool that looks the same wherever the activity
     * happened, so the scene setting (and the Surf mode switch) changes nothing.
     */
    val isIndoor: Boolean
        get() = when (this) {
            PoolSwim, Badminton, TableTennis, Squash, Rowing, Strength, Cardio, Elliptical, Stairs,
            Yoga, Pilates, Climbing, Treadmill, IndoorBike,
            -> true

            else -> false
        }

    /** A snow sport: its scene is snowy wherever it happened (Surf mode gives a tropical twist). */
    val isWinter: Boolean
        get() = when (this) {
            AlpineSki, Snowboard, SkiTouring, XcClassic, XcSkate, Snowshoe, IceSkate -> true
            else -> false
        }

    /**
     * A board or boat sport, whose scene takes the water of the place it was in
     * (docs/ux-art.md §7.1). Swimming is not one of them.
     */
    val isWater: Boolean
        get() = when (this) {
            Wakesurf, Wakeboard, Surf, Kitesurf, Windsurf, Wingfoil, Foil, Sup, Waterski, Scull,
            Kayak, Sailing,
            -> true

            else -> false
        }

    companion object {
        /**
         * Maps a Garmin `typeKey` (e.g. `wakesurfing`, `kiteboarding_v2`, `trail_running`) to its
         * motif; null = no art.
         */
        fun fromTypeKey(typeKey: String?): SportMotif? {
            val k = typeKey.orEmpty().lowercase()
            return when {
                k.isEmpty() -> null

                "wakesurf" in k -> Wakesurf

                "wakeboard" in k -> Wakeboard

                "kite" in k -> Kitesurf

                "windsurf" in k -> Windsurf

                "wingfoil" in k || "wing_foil" in k || ("wing" in k && "foil" in k) -> Wingfoil

                "foil" in k -> Foil

                "paddleboard" in k || "stand_up_paddl" in k || k == "sup" -> Sup

                "waterski" in k || ("water" in k && "ski" in k) -> Waterski

                "surf" in k -> Surf

                // A key that names rafting too may be a raft, which is no kayak.
                "kayak" in k && "raft" !in k -> Kayak

                k.startsWith("sailing") -> Sailing

                // Winter: snowboard before the ski rules (resort_snowboarding,
                // backcountry_snowboarding), but Garmin's combined "skiing_snowboarding" types
                // are skiing; waterskiing is already taken above.
                "snowboard" in k && "ski" !in k -> Snowboard

                "backcountry" in k || "ski_tour" in k || "skimo" in k -> SkiTouring

                "skate_ski" in k -> XcSkate

                "cross_country_ski" in k || "xc_ski" in k || "nordic_ski" in k -> XcClassic

                "roller_ski" in k -> null

                "ski" in k -> AlpineSki

                "snow_shoe" in k || "snowshoe" in k -> Snowshoe

                "ice_skat" in k || k.startsWith("skating") -> IceSkate

                // Board family on land; longboards ride the skateboard scene.
                "inline" in k || "roller_skat" in k -> InlineSkate

                "skateboard" in k || "skate_board" in k || "longboard" in k -> Skateboard

                "scooter" in k -> Scooter

                // Racket sports: table tennis before tennis; paddle tennis is padel's family.
                "table_tennis" in k || "ping_pong" in k -> TableTennis

                "padel" in k || "paddelball" in k ||
                    "platform_tennis" in k || "paddle_tennis" in k ->
                    Padel

                "pickleball" in k -> Pickleball

                "badminton" in k -> Badminton

                "squash" in k || "racquetball" in k -> Squash

                "tennis" in k -> Tennis

                "trail_run" in k || "ultra" in k || "obstacle" in k -> Trail

                "treadmill" in k || "indoor_run" in k || "virtual_run" in k -> Treadmill

                "track_run" in k -> Track

                "run" in k -> Run

                "hik" in k || "mountaineer" in k -> Hike

                "walk" in k -> Walk

                "open_water" in k -> OpenWater

                "swim" in k -> PoolSwim

                "indoor_cycl" in k || "virtual_ride" in k || "indoor_bik" in k -> IndoorBike

                "mountain_bik" in k || "e_bike_mountain" in k ||
                    "mtb" in k || "downhill_bik" in k -> Mtb

                "gravel" in k || "cyclocross" in k -> Gravel

                "cycl" in k || "bik" in k || "ride" in k -> Bike

                "strength" in k -> Strength

                "indoor_row" in k -> Rowing

                // On the water: this key exactly, as not every key with "row" is rowing.
                isRowing(k) -> Scull

                "elliptical" in k -> Elliptical

                "stair" in k -> Stairs

                "cardio" in k || "hiit" in k -> Cardio

                "yoga" in k -> Yoga

                "pilates" in k -> Pilates

                else -> ballGameOrWall(k)
            }
        }

        /**
         * Ball games and climbing by the word in [k]. Football is the game with the round ball,
         * golf the one with clubs. The climbing wall stands indoors, so a key that names another
         * place ([NO_WALL]) keeps the generic backdrop.
         */
        private fun ballGameOrWall(k: String): SportMotif? = when {
            "basketball" in k -> Basketball
            "soccer" in k || normalizedTypeKey(k) == "football" -> Football
            "golf" in k && "disc" !in k -> Golf
            "bouldering" in k -> Climbing
            "climbing" in k && NO_WALL.none { it in k } -> Climbing
            else -> null
        }

        /** Climbs that are not on a wall in a hall. */
        private val NO_WALL = listOf("ice", "floor", "outdoor", "mountain")
    }
}

/** The small accent at the bottom of an activity glyph in list rows. */
enum class GlyphAccent { Water, Lane, Hills, Road, None }
