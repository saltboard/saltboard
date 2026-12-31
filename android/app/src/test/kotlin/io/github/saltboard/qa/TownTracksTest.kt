// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import io.github.saltboard.core.ui.map.TownMap
import io.github.saltboard.core.ui.session.SessionMetricKind
import io.github.saltboard.data.fit.FitRuns
import io.github.saltboard.feature.share.LatLon
import io.github.saltboard.feature.share.PreviewCase
import io.github.saltboard.feature.share.PreviewSport
import io.github.saltboard.feature.share.ShareFormat
import io.github.saltboard.feature.share.ShareMapMode
import io.github.saltboard.feature.share.ShareStyle
import io.github.saltboard.feature.share.haversineMeters
import io.github.saltboard.feature.share.townRun
import io.github.saltboard.testing.InventedTown
import io.github.saltboard.testing.LocaleRule
import io.github.saltboard.testing.distance
import io.github.saltboard.testing.edges
import io.github.saltboard.testing.isInside
import io.github.saltboard.testing.sides
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * The two drawn tracks of the invented town: each keeps to its place on the map, and the numbers
 * the pictures show are those of the track.
 */
class TownTracksTest {
    @get:Rule
    val locales = LocaleRule(Locale.US)

    private val town = InventedTown.instance

    private val session = checkNotNull(
        javaClass.classLoader?.getResource("fixtures/$TOWN_SESSION_FIXTURE"),
    ).openStream().use { FitRuns.fromFit(checkNotNull(FitRuns.fitBytes(it))) }
    private val sessionTrack = session.trackLats.zip(session.trackLons)

    private fun metres(track: List<LatLon>) = track.zipWithNext(::haversineMeters)

    @Test
    fun theRunFollowsThePromenadeAndTheBridges() {
        val ways = listOf(TownMap.PROMENADE, TownMap.FOOTBRIDGE).flatMap(town.roads::getValue) +
            town.bridges.values.flatten()
        val lines = ways.flatMap { sides(InventedTown.points(it), closed = false) }
        val far = town.runTrack.map(town::plan).filter { distance(it, lines) > WAY_METRES }
        assertTrue("$far", far.isEmpty())
    }

    /** Beach, streets and breakwaters are not water; piers lie over it. */
    @Test
    fun theSessionStaysOnTheWaterClearOfTheShore() {
        val shore = town.water.edges()
        val piers = town.pier.edges()
        val points = sessionTrack.map(town::plan)
        assertTrue(points.all { isInside(it, shore) })
        assertTrue(points.minOf { distance(it, shore + piers) } >= PIER_METRES)
        val waves = session.runs.flatMap { it.lats.zip(it.lons) }.map(town::plan)
        assertTrue(waves.minOf { distance(it, shore) } >= SHORE_METRES)
    }

    @Test
    fun theWavesAreAsLongAsTheFileSays() {
        val metres = session.runs.map { Math.round(it.distanceMeters!!).toInt() }
        assertEquals(listOf(412, 188, 305, 521, 698), metres)
        session.runs.forEach { wave ->
            val drawn = metres(wave.lats.zip(wave.lons)).sum()
            assertEquals("wave ${wave.number}", 1.0, drawn / wave.distanceMeters!!, 0.005)
            assertEquals(wave.durationSeconds!!, wave.lats.size - 1.0, 0.0)
        }
    }

    /**
     * No way to the first wave or from the last one: the map shows only what lies between waves.
     */
    @Test
    fun theRecordingGoesFromTheFirstWaveToTheLast() {
        fun ends(track: List<LatLon>) = track.first() to track.last()
        val waves = session.runs.map { it.lats.zip(it.lons) }
        assertEquals(ends(sessionTrack), ends(waves.first()).first to ends(waves.last()).second)
    }

    /** One position a second, so the track alone gives the time, the distance and the speeds. */
    @Test
    fun theActivityHasTheNumbersOfItsTrack() {
        val account =
            SyntheticAccount(QaDataSet.WakesurfSession, QaClock.Test, inTown = true)
        val newest = account.activities.first()
        assertEquals(TOWN_SESSION_FIXTURE, newest.fitFixture)
        val item = account.listItem(newest)
        val steps = metres(sessionTrack)
        assertEquals(steps.sum(), item.distance!!, 1.0)
        assertEquals(steps.size.toDouble(), item.duration!!, 1e-6)
        assertEquals(steps.max(), item.maxSpeed!!, 0.05)
        // In motion is faster than a drift.
        val moving = steps.count { it > DRIFT_MPS }
        assertEquals(1.0, moving / item.movingDuration!!, 0.02)
        // The boat is fastest on the way to a wave, not on it.
        assertTrue(session.maxSpeed!! < item.maxSpeed)
    }

    @Test
    fun theSharedRunHasTheNumbersOfItsTrack() {
        val case = PreviewCase(
            PreviewSport.Run,
            ShareFormat.Story,
            ShareMapMode.Map,
            ShareStyle.Day,
            inTown = true,
        )
        val content = townRun(case)
        val numbers = (listOfNotNull(content.hero) + content.metrics)
            .associate { it.kind to it.number }
        val metres = metres(town.runTrack).sum()
        val pace = Math.round(town.runSeconds / metres * 1_000)
        assertEquals("%.2f".format(metres / 1_000), numbers[SessionMetricKind.Distance])
        assertEquals(clock(town.runSeconds.toLong()), numbers[SessionMetricKind.Duration])
        assertEquals(clock(pace), numbers[SessionMetricKind.AvgPace])
        assertEquals(town.runTrack, content.tracks.single())
    }

    private fun clock(seconds: Long) = "%d:%02d".format(seconds / 60, seconds % 60)

    private companion object {
        /** From the middle of a promenade or a road bridge to its edge, with the noise of a GPS. */
        const val WAY_METRES = 12.0

        /** Least distance of the boat to the piers. */
        const val PIER_METRES = 45.0

        /** Least distance of a wave to the shore and the breakwaters. */
        const val SHORE_METRES = 80.0
        const val DRIFT_MPS = 0.95
    }
}
