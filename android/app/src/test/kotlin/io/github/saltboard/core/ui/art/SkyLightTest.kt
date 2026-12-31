// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import java.time.Instant
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The height of the sun and the light it makes (docs/ux-art.md 7.7). Towns stand for their
 * latitude.
 */
class SkyLightTest {
    private fun height(lat: Double, lon: Double, at: String) =
        SkyLight.sunHeight(lat, lon, Instant.parse(at))

    private fun light(lat: Double, lon: Double, at: String) =
        SkyLight.at(lat, lon, Instant.parse(at), clock = null)

    /** The highest and the lowest sun of the UTC day [day], looked at every five minutes. */
    private fun range(lat: Double, lon: Double, day: String): Pair<Double, Double> {
        val from = Instant.parse("${day}T00:00:00Z")
        val all = (0 until 288).map { SkyLight.sunHeight(lat, lon, from.plusSeconds(it * 300L)) }
        return all.max() to all.min()
    }

    @Test
    fun theSunOfAnEquinoxStandsOverheadAtTheEquatorAtNoon() {
        // The sun crosses the equator on 20 March 2026, 14:46 UTC; it is overhead at 0 E at 12:07.
        assertEquals(90.0, height(0.0, 0.0, "2026-03-20T12:07:30Z"), 0.5)
        // Six hours earlier and later it is on the horizon, twelve hours later under one's feet.
        assertEquals(0.0, height(0.0, 0.0, "2026-03-20T06:07:30Z"), 0.5)
        assertEquals(0.0, height(0.0, 0.0, "2026-03-20T18:07:30Z"), 0.5)
        assertEquals(-90.0, height(0.0, 0.0, "2026-03-21T00:07:30Z"), 0.5)
    }

    @Test
    fun theHighestSunIsNinetyDegreesLessTheDistanceToWhereItIsOverhead() {
        // It is overhead at 23.44 N in June, at 23.44 S in December.
        mapOf(
            Triple(52.23, 21.01, "2026-06-21") to 90 - (52.23 - 23.44),
            Triple(52.23, 21.01, "2026-12-21") to 90 - (52.23 + 23.44),
            Triple(-33.87, 151.21, "2026-12-21") to 90 - (33.87 - 23.44),
            Triple(-33.87, 151.21, "2026-06-21") to 90 - (33.87 + 23.44),
            Triple(25.2, 55.27, "2026-06-21") to 90 - (25.2 - 23.44),
            Triple(25.2, 55.27, "2026-12-21") to 90 - (25.2 + 23.44),
        ).forEach { (at, expected) ->
            val (lat, lon, day) = at
            assertEquals("$at", expected, range(lat, lon, day).first, 0.5)
        }
    }

    @Test
    fun noonIsFourMinutesEarlierForEachDegreeToTheEast() {
        // 15 degrees to the east the sun is an hour ahead.
        val here = height(40.0, 0.0, "2026-05-10T15:00:00Z")
        assertEquals(here, height(40.0, 15.0, "2026-05-10T14:00:00Z"), 0.05)
        assertEquals(here, height(40.0, -15.0, "2026-05-10T16:00:00Z"), 0.05)
    }

    @Test
    fun theHeightIsTheSameOnBothSidesOfTheDateLine() {
        val at = "2026-01-15T00:00:00Z"
        assertEquals(height(-17.0, 179.999, at), height(-17.0, -179.999, at), 0.01)
        assertEquals(height(-17.0, 180.0, at), height(-17.0, -180.0, at), 1e-9)
        // Midnight UTC is noon there.
        assertTrue("${height(-17.0, 180.0, at)}", height(-17.0, 180.0, at) > 80.0)
    }

    @Test
    fun theFarNorthHasAPolarNightAndAMidnightSun() {
        // 69.65 N: the noon sun of December is at 90 - 69.65 - 23.44, the midnight sun of June at
        // 69.65 + 23.44 - 90.
        assertEquals(-3.1, range(69.65, 18.96, "2026-12-21").first, 0.5)
        assertEquals(3.1, range(69.65, 18.96, "2026-06-21").second, 0.5)
        // So at noon in December the sky is coloured, and at midnight in June too.
        assertEquals(SceneLight.LowSun, light(69.65, 18.96, "2026-12-21T10:45:00Z"))
        assertEquals(SceneLight.LowSun, light(69.65, 18.96, "2026-06-20T22:45:00Z"))
        // Nearer the pole the night of December has no end, nor has the day of June.
        assertEquals(SceneLight.Moon, SkyLight.of(range(80.0, 20.0, "2026-12-21").first))
        assertEquals(SceneLight.HighSun, SkyLight.of(range(80.0, 20.0, "2026-06-21").second))
        // Around the south pole it is the other way round.
        assertEquals(SceneLight.HighSun, SkyLight.of(range(-80.0, 20.0, "2026-12-21").second))
        assertEquals(SceneLight.Moon, SkyLight.of(range(-80.0, 20.0, "2026-06-21").first))
    }

    @Test
    fun theSameHourHasAnotherLightInSummerAndInWinter() {
        // Dubai, UTC+4: 12:00, 17:45 and 22:00 in December.
        assertEquals(SceneLight.HighSun, light(25.2, 55.27, "2026-12-10T08:00:00Z"))
        assertEquals(SceneLight.LowSun, light(25.2, 55.27, "2026-12-10T13:45:00Z"))
        assertEquals(SceneLight.Moon, light(25.2, 55.27, "2026-12-10T18:00:00Z"))
        // Warsaw at 18:00: UTC+2 in June, UTC+1 in December.
        assertEquals(SceneLight.HighSun, light(52.23, 21.01, "2026-06-21T16:00:00Z"))
        assertEquals(SceneLight.Moon, light(52.23, 21.01, "2026-12-21T17:00:00Z"))
        // Sydney at 6:45, a quarter of an hour before the sunrise of June: UTC+11 in December,
        // UTC+10 in June.
        assertEquals(SceneLight.HighSun, light(-33.87, 151.21, "2026-12-20T19:45:00Z"))
        assertEquals(SceneLight.LowSun, light(-33.87, 151.21, "2026-06-20T20:45:00Z"))
    }

    @Test
    fun theLightChangesAtSixDegreesAboveAndBelowTheHorizon() {
        assertEquals(SceneLight.HighSun, SkyLight.of(6.0))
        assertEquals(SceneLight.LowSun, SkyLight.of(5.99))
        assertEquals(SceneLight.LowSun, SkyLight.of(-6.0))
        assertEquals(SceneLight.Moon, SkyLight.of(-6.01))
    }

    @Test
    fun withoutAPlaceTheLocalClockDecidesAsOnTheStepsCard() {
        val noon = Instant.parse("2026-06-21T12:00:00Z")
        fun at(hour: Int, minute: Int = 0) =
            SkyLight.at(null, null, noon, LocalTime.of(hour, minute))
        assertEquals(SceneLight.Moon, at(4, 59))
        assertEquals(SceneLight.LowSun, at(5))
        assertEquals(SceneLight.HighSun, at(8))
        assertEquals(SceneLight.LowSun, at(16))
        assertEquals(SceneLight.LowSun, at(18, 59))
        assertEquals(SceneLight.Moon, at(19))
        // "Null island" and broken values are no place.
        val night = LocalTime.of(23, 0)
        assertEquals(SceneLight.Moon, SkyLight.at(0.0, 0.0, noon, night))
        assertEquals(SceneLight.Moon, SkyLight.at(Double.NaN, 10.0, noon, night))
        assertEquals(SceneLight.Moon, SkyLight.at(95.0, 10.0, noon, night))
        // A place without a moment in UTC leaves the clock too.
        assertEquals(SceneLight.Moon, SkyLight.at(25.2, 55.27, null, night))
    }

    @Test
    fun withoutAnyTimeItIsASunset() {
        assertEquals(SceneLight.LowSun, SkyLight.at(25.2, 55.27, null, null))
        assertEquals(SceneLight.LowSun, SkyLight.at(null, null, null, null))
    }
}
