// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import java.time.Instant
import java.time.LocalTime
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Which light a scene has at a place and a time (docs/ux-art.md 7.7), worked out on the phone. Up
 * to 6 degrees above the horizon photographers call the light of the sun golden, and at 6 degrees
 * below it the civil twilight ends: between the two the sky has the colours of a sunrise or a
 * sunset, above them it is day and below them night.
 */
object SkyLight {
    /** From this height of the sun (degrees) on it is day. */
    const val DAY_DEGREES = 6.0

    /** Below this height of the sun (degrees) it is night. */
    const val NIGHT_DEGREES = -6.0

    /** The light when the sun stands [degrees] above the horizon. */
    fun of(degrees: Double): SceneLight = when {
        degrees >= DAY_DEGREES -> SceneLight.HighSun
        degrees >= NIGHT_DEGREES -> SceneLight.LowSun
        else -> SceneLight.Moon
    }

    /**
     * The light at [lat], [lon] at the moment [at]. Without a place ([SceneClassifier.isPlace]) or
     * a moment the local [clock] decides by the fixed hours of the beach on the Steps card, and
     * without a clock it is a sunset.
     */
    fun at(lat: Double?, lon: Double?, at: Instant?, clock: LocalTime?): SceneLight = when {
        at != null && lat != null && lon != null && SceneClassifier.isPlace(lat, lon) ->
            of(sunHeight(lat, lon, at))

        clock != null -> BeachScene.at(clock).light

        else -> SceneLight.LowSun
    }

    /**
     * How high the middle of the sun stands over the horizon at [lat], [lon] (degrees, north and
     * east positive) at the moment [at]: degrees, negative below the horizon. The low-precision
     * formulas of the Astronomical Almanac, right to about 0.01 degrees for the sun itself between
     * 1950 and 2050; what the air bends (0.6 degrees at the horizon, 0.15 at 6 degrees) is left
     * out.
     */
    fun sunHeight(lat: Double, lon: Double, at: Instant): Double {
        val days = (at.toEpochMilli() - NOON_2000_MILLIS) / MILLIS_PER_DAY
        val meanLongitude = 280.460 + 0.9856474 * days
        val anomaly = Math.toRadians(357.528 + 0.9856003 * days)
        val longitude =
            Math.toRadians(meanLongitude + 1.915 * sin(anomaly) + 0.020 * sin(2 * anomaly))
        val tilt = Math.toRadians(23.439 - 0.0000004 * days)
        val rightAscension = atan2(cos(tilt) * sin(longitude), cos(longitude))
        val declination = asin(sin(tilt) * sin(longitude))
        // How far the earth has turned: the sidereal time in Greenwich, then the angle of the sun.
        val turned = 280.46061837 + 360.98564736629 * days
        val hourAngle = Math.toRadians(turned + lon) - rightAscension
        val phi = Math.toRadians(lat)
        return Math.toDegrees(
            asin(
                (sin(phi) * sin(declination) + cos(phi) * cos(declination) * cos(hourAngle))
                    .coerceIn(-1.0, 1.0),
            ),
        )
    }

    /** 1 January 2000, 12:00 UTC, from which the formulas count the days. */
    private const val NOON_2000_MILLIS = 946_728_000_000L
    private const val MILLIS_PER_DAY = 86_400_000.0
}

/** The light of a sport scene at the hours of this scene of the beach. */
internal val BeachScene.light: SceneLight
    get() = when (this) {
        BeachScene.Dawn, BeachScene.Golden, BeachScene.Dusk -> SceneLight.LowSun
        BeachScene.Day -> SceneLight.HighSun
        BeachScene.Night -> SceneLight.Moon
    }
