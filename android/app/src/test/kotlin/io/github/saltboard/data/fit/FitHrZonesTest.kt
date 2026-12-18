// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.fit

import io.github.saltboard.data.model.ActivityRuns
import io.github.saltboard.data.model.HrZoneSource
import io.github.saltboard.data.model.HrZones
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Heart-rate zones: the watch's `time_in_zone` totals from fit_run_charts_synthetic.zip (array fields), the
 * `hr_zone` messages, Garmin's default %-of-max zones and counting from records, all on made-up values.
 */
class FitHrZonesTest {
    private fun parse(name: String): ActivityRuns {
        val download = requireNotNull(javaClass.classLoader?.getResource("fixtures/$name")) {
            "missing fixture $name"
        }.readBytes()
        return FitRuns.fromFit(requireNotNull(FitRuns.fitBytes(download.inputStream())))
    }

    /** One record per second from [from] to [to] (inclusive) at [bpm]. */
    private fun records(from: Long, to: Long, bpm: Int) =
        (from..to).map { FitLaps.Sample(it, null, null, null, null, bpm) }

    @Test
    fun watchTotalsFromTimeInZoneArrays() {
        val zones = requireNotNull(parse("fit_run_charts_synthetic.zip").hrZones)
        assertEquals(HrZoneSource.Watch, zones.source)
        assertEquals(listOf(100, 120, 140, 160, 175), zones.lowBpm)
        assertEquals(190, zones.maxBpm)
        assertTrue(zones.fromWatchTotals)
        assertEquals(listOf(300.0, 300.0, 240.0, 180.0, 120.0), zones.seconds)
        assertEquals(0.0, zones.belowSeconds, 0.0)
        assertEquals(1140.0, zones.totalSeconds, 0.0)
    }

    @Test
    fun parserDecodesWholeArraysOnlyWhenAsked() {
        val download = requireNotNull(
            javaClass.classLoader?.getResource("fixtures/fit_run_charts_synthetic.zip"),
        )
            .readBytes()
        val bytes = requireNotNull(FitRuns.fitBytes(download.inputStream()))
        val wanted = setOf(FitHrZones.MESG_TIME_IN_ZONE)
        val full = FitParser(wanted, FitHrZones.ARRAYS).parse(bytes).single()
        assertEquals(listOf(100L, 120L, 140L, 160L, 175L, 190L), full.array(6))
        assertEquals(listOf(0L, 300_000L, 300_000L, 240_000L, 180_000L, 120_000L), full.array(2))
        // Without asking, only the first element, as before.
        val first = FitParser(wanted).parse(bytes).single()
        assertTrue(first.array(6).isEmpty())
        assertEquals(100L, first[6])
    }

    @Test
    fun hrZoneMessagesWhenThereIsNoTimeInZone() {
        val highs = listOf(98L, 117L, 137L, 156L, 176L, 195L)
        val messages = highs.mapIndexed { i, bpm ->
            FitParser.Message(FitHrZones.MESG_HR_ZONE, mapOf(254 to i.toLong(), 1 to bpm))
        }.reversed()
        val zones = requireNotNull(
            FitHrZones.fromMessages(messages, records(0, 600, 140), emptyList()),
        )
        assertEquals(HrZoneSource.Watch, zones.source)
        assertEquals(listOf(98, 117, 137, 156, 176), zones.lowBpm)
        assertFalse(zones.fromWatchTotals)
        // 600 s at 140 bpm: zone 3 (137-155).
        assertEquals(listOf(0.0, 0.0, 600.0, 0.0, 0.0), zones.seconds)
    }

    @Test
    fun defaultZonesFromTheMaxHeartRateSetting() {
        val messages = listOf(
            FitParser.Message(FitHrZones.MESG_USER_PROFILE, mapOf(11 to 200L)),
            FitParser.Message(FitHrZones.MESG_ZONES_TARGET, mapOf(1 to 190L)),
        )
        val zones =
            requireNotNull(FitHrZones.fromMessages(messages, records(0, 60, 180), emptyList()))
        assertEquals(HrZoneSource.MaxHrDefault, zones.source)
        // zones_target wins over the user profile: 50/60/70/80/90 % of 190.
        assertEquals(listOf(95, 114, 133, 152, 171), zones.lowBpm)
        assertEquals(190, zones.maxBpm)
        assertEquals(60.0, zones.seconds[4], 0.0)
        // Only the user profile: its default max.
        val profile = FitHrZones.fromMessages(messages.take(1), records(0, 60, 180), emptyList())
        assertEquals(listOf(100, 120, 140, 160, 180), profile?.lowBpm)
    }

    @Test
    fun noZonesAreInvented() {
        // No zones and no max heart rate.
        assertNull(FitHrZones.fromMessages(emptyList(), records(0, 60, 150), emptyList()))
        // Zones but no heart rate.
        val target = listOf(FitParser.Message(FitHrZones.MESG_ZONES_TARGET, mapOf(1 to 190L)))
        assertNull(
            FitHrZones.fromMessages(
                target,
                records(0, 60, 150).map {
                    it.copy(hr = null)
                },
                emptyList(),
            ),
        )
        // An implausible max heart rate.
        assertNull(FitHrZones.defaultZones(300))
        // Boundaries that are not ascending.
        assertNull(FitHrZones.zonesFromHighs(listOf(100L, 120L, 110L, 160L, 175L, 190L)))
        assertNull(FitHrZones.zonesFromHighs(listOf(100L, 120L, 140L, 160L, 175L)))
        assertNull(FitHrZones.zonesFromHighs(listOf(100L, 120L, null, 160L, 175L, 190L)))
    }

    @Test
    fun countingSkipsPausesAndGaps() {
        val lows = listOf(100, 120, 140, 160, 175)
        val samples = records(0, 99, 110) + records(200, 299, 130) + records(300, 349, 90)
        // 100-200: a 101 s gap; 250-280 paused.
        val seconds = FitHrZones.secondsInZones(samples, lows, listOf(250L..280L))
        // Below zone 1: 300..348 (the last record counts nothing).
        assertEquals(49.0, seconds[0], 0.0)
        // Zone 1: 0..98 (99 -> 200 is a gap).
        assertEquals(99.0, seconds[1], 0.0)
        // Zone 2: 200..299 minus the pause 250..279.
        assertEquals(70.0, seconds[2], 0.0)
    }

    @Test
    fun zoneOfBoundaries() {
        val lows = listOf(100, 120, 140, 160, 175)
        assertEquals(0, HrZones.zoneOf(99, lows))
        assertEquals(1, HrZones.zoneOf(100, lows))
        assertEquals(1, HrZones.zoneOf(119.9, lows))
        assertEquals(4, HrZones.zoneOf(174, lows))
        assertEquals(5, HrZones.zoneOf(220, lows))
    }
}
