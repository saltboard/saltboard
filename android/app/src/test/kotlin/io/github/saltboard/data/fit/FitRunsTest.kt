// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.fit

import io.github.saltboard.core.units.LengthUnit
import io.github.saltboard.data.json.GarminJson
import io.github.saltboard.data.model.ActivityRun
import io.github.saltboard.data.model.ActivityRuns
import io.github.saltboard.data.model.FitDevice
import io.github.saltboard.data.model.GarminProductNames
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Synthetic wakesurf FIT (fixtures/fit/make_synthetic_fit.py): a fenix 8 "recording" 5 surf_active
 * splits (plus one interval split that is not a run) on 2 Mar 2031, on a made-up loop in the open
 * sea.
 */
class FitRunsTest {
    private fun download(): ByteArray =
        requireNotNull(javaClass.classLoader?.getResource("fixtures/fit_wakesurf_synthetic.zip")) {
            "missing fixture"
        }.readBytes()

    private fun runs(): ActivityRuns =
        FitRuns.fromFit(requireNotNull(FitRuns.fitBytes(download().inputStream())))

    @Test
    fun unzipsTheFitEntry() {
        val fit = FitRuns.fitBytes(download().inputStream())
        assertNotNull(fit)
        assertEquals(".FIT", String(fit!!, 8, 4, Charsets.US_ASCII))
        // A bare FIT file passes through unchanged; anything else is rejected.
        assertArrayEquals(fit, FitRuns.fitBytes(fit.inputStream()))
        assertNull(FitRuns.fitBytes("not a fit".byteInputStream()))
    }

    @Test
    fun extractsSurfRunsLikeGarminConnect() {
        val runs = runs()
        assertEquals(11, runs.splitType)
        assertEquals(5, runs.count)
        assertEquals(
            listOf(412.35, 188.4, 305.12, 520.77, 698.06),
            runs.runs.map {
                it.distanceMeters!!
            },
        )
        assertEquals(listOf(96.0, 44.0, 70.0, 112.0, 150.0), runs.runs.map { it.durationSeconds!! })
        assertEquals(listOf(1, 2, 3, 4, 5), runs.runs.map { it.number })
        assertEquals(5, runs.longest?.number)
        assertEquals(472.0, runs.activeSeconds!!, 1e-9)
        assertEquals(6.118, runs.maxSpeed!!, 1e-9) // 22.0 km/h
        assertEquals(4.295, runs.runs[0].avgSpeed!!, 1e-9)
        assertEquals(5.512, runs.runs[0].maxSpeed!!, 1e-9)
        assertEquals(1_930_198_080L, runs.runs[0].startEpochSeconds) // 2031-03-02T06:08:00Z
    }

    @Test
    fun slicesTheTrackPerRun() {
        val runs = runs()
        // One record per second, window inclusive; run 2 has no GPS for its first 4 seconds.
        assertEquals(listOf(97, 41, 71, 113, 151), runs.runs.map { it.lats.size })
        runs.runs.forEach { run ->
            assertEquals(run.lats.size, run.lons.size)
            // Made-up loop in the open Indian Ocean.
            assertTrue(run.lats.all { it in -31.52..-31.48 })
            assertTrue(run.lons.all { it in 62.49..62.54 })
        }
        assertEquals(-31.4967309, runs.runs[0].lats.first(), 1e-6)
    }

    @Test
    fun runsCarryCaloriesHeartRateAndWindow() {
        val runs = runs().runs
        assertEquals(listOf(6, 3, 4, 7, 10), runs.map { it.calories })
        assertEquals(92.989691, runs[0].avgHr!!, 1e-5)
        assertEquals(94, runs[0].maxHr)
        // Heart rate does not need a position: run 2 counts all 45 records.
        assertEquals(105.0, runs[1].avgHr!!, 1e-9)
        assertEquals(135, runs[4].maxHr)
        // 06:08:00Z .. 06:09:36Z
        assertEquals(1_930_198_080L + 96, runs[0].endEpochSeconds)
    }

    /** A made-up product table (ids and code names are not Garmin's): see [GarminProductsTest]. */
    private val names =
        GarminProductNames { mapOf(4536 to "fenix 8", 4315 to "Forerunner 965")[it] }

    @Test
    fun readsTheRecordingDevice() {
        val device = runs().device
        assertEquals(FitDevice(manufacturer = 1, product = 4536), device)
        assertEquals("fenix 8", device?.modelName(names))
    }

    @Test
    fun deviceFallsBackToTheCreatorDeviceInfo() {
        val messages = listOf(
            // The HRM (device_index 1) is listed first; only the creator (index 0) counts.
            FitParser.Message(FitDevices.MESG_DEVICE_INFO, mapOf(0 to 1L, 2 to 1L, 4 to 3L)),
            FitParser.Message(FitDevices.MESG_DEVICE_INFO, mapOf(0 to 0L, 2 to 1L, 4 to 4315L)),
        )
        assertEquals("Forerunner 965", FitDevices.fromMessages(messages)?.modelName(names))
        assertNull(FitDevices.fromMessages(emptyList()))
    }

    @Test
    fun otherMakersAndUnknownProductsHaveNoModel() {
        // Wahoo (32) uses its own product ids: never look them up as Garmin products.
        assertNull(FitDevice(manufacturer = 32, product = 4536).modelName(names))
        assertNull(FitDevice(manufacturer = 1, product = 65_000).modelName(names))
        assertNull(FitDevice(manufacturer = 1, product = null).modelName(names))
        // dynastream_oem (13) devices use garmin_product ids too.
        assertEquals("fenix 8", FitDevice(manufacturer = 13, product = 4536).modelName(names))
    }

    @Test
    fun noActiveSplitsGiveEmptyRuns() {
        val empty = FitRuns.fromMessages(
            // interval_active: not a run
            listOf(FitParser.Message(FitRuns.MESG_SPLIT, mapOf(0 to 3L, 3 to 100_000L))),
        )
        assertEquals(0, empty.count)
        assertNull(empty.longest)
        assertNull(empty.device)
    }

    @Test
    fun cachedJsonRoundTrips() {
        val runs = runs()
        val json = GarminJson.encodeToString(ActivityRuns.serializer(), runs)
        assertEquals(runs, GarminJson.decodeFromString(ActivityRuns.serializer(), json))
    }

    @Test
    fun cacheAlwaysCarriesTheFormatVersion() {
        val runs = runs()
        val json = ActivityRuns.encodeCache(runs)
        assertTrue(json.contains("\"version\":${ActivityRuns.FORMAT_VERSION}"))
        assertEquals(runs, ActivityRuns.decodeCache(json))
    }

    /** The file as it stands on phones: its names must not follow a renamed or moved class. */
    @Test
    fun aStoredFileIsReadAndWrittenWithTheSameNames() {
        val device = "\"device\":{\"manufacturer\":1,\"product\":4536}"
        val stored = """{"runs":[{"number":1,"distanceMeters":412.35,"lats":[],"lons":[]}],
            "splitType":11,$device,"laps":[],"kmSplits":[],"mileSplits":[],"poolLengthMeters":22.86,
            "poolUnit":"Yards","altitudeUnreliable":false,"trackLats":[],"trackLons":[],""" +
            "\"version\":9}"
        val runs = ActivityRuns(
            runs = listOf(ActivityRun(number = 1, distanceMeters = 412.35)),
            splitType = 11,
            device = FitDevice(manufacturer = 1, product = 4536),
            poolLengthMeters = 22.86,
            poolUnit = LengthUnit.Yards,
            version = 9,
        )
        assertEquals(runs, ActivityRuns.decodeCache(stored))
        assertEquals(
            GarminJson.parseToJsonElement(stored),
            GarminJson.parseToJsonElement(ActivityRuns.encodeCache(runs)),
        )
    }

    /** Version 8 lacks only the pool's unit: complete for any activity without a pool. */
    @Test
    fun aVersion8CacheIsReadAndOnlyAPoolSwimStaysOutdated() {
        fun version8(runs: ActivityRuns) = ActivityRuns.encodeCache(runs.copy(version = 8))
            .replace(Regex("\"poolUnit\":[^,]*,"), "")
        assertEquals(runs(), ActivityRuns.decodeCache(version8(runs())))
        val swim = ActivityRuns(poolLengthMeters = 22.86)
        assertEquals(swim.copy(version = 8), ActivityRuns.decodeCache(version8(swim)))
    }

    @Test
    fun cacheWithoutVersionIsStale() {
        // Written by builds before the device existed: GarminJson skipped the default version, so
        // no key and no device. It decoded as the current version and the model never showed; it
        // must be re-read from the FIT.
        val old = GarminJson.encodeToString(ActivityRuns.serializer(), runs().copy(device = null))
        assertTrue(!old.contains("\"version\""))
        assertNull(ActivityRuns.decodeCache(old))
        assertNull(
            ActivityRuns.decodeCache(
                ActivityRuns.encodeCache(
                    runs(),
                ).replace("\"version\":${ActivityRuns.FORMAT_VERSION}", "\"version\":1"),
            ),
        )
        assertNull(ActivityRuns.decodeCache("not json"))
    }

    @Test(expected = FitParser.FitFormatException::class)
    fun rejectsNonFit() {
        FitParser(emptySet()).parse(ByteArray(20))
    }

    @Test
    fun keepsTheWholeTrackFromTheRecordPositions() {
        val runs = runs()
        // The map's track when the details have none (#221): every positioned record, in order.
        assertTrue(runs.trackLats.size >= 2)
        assertEquals(runs.trackLats.size, runs.trackLons.size)
        assertTrue(runs.trackLats.size >= runs.runs.sumOf { it.lats.size })
        assertTrue(runs.trackLats.all { it in -31.52..-31.48 })
        assertTrue(runs.trackLons.all { it in 62.49..62.54 })
        assertEquals(runs.trackLats.zip(runs.trackLons), runs.track().map { it.lat to it.lon })
        // The track survives the on-disk cache.
        val cached = ActivityRuns.decodeCache(ActivityRuns.encodeCache(runs))
        assertEquals(runs.trackLats, cached?.trackLats)
    }

    @Test
    fun thinsALongTrackKeepingItsEnds() {
        val samples = (0 until 5_000).map { i ->
            FitLaps.Sample(i.toLong(), i / 10_000.0, -i / 10_000.0, null, null, null)
        }
        val track = FitRuns.track(samples)
        assertEquals(FitRuns.MAX_TRACK_POINTS, track.size)
        assertEquals(0.0 to 0.0, track.first())
        assertEquals(0.4999 to -0.4999, track.last())
        assertEquals("in order", track.sortedBy { it.first }, track)
    }

    @Test
    fun theTrackSkipsRecordsWithoutAValidPosition() {
        val samples = listOf(
            FitLaps.Sample(3, 1.0, 2.0, null, null, null),
            FitLaps.Sample(1, null, null, null, null, null),
            FitLaps.Sample(2, 95.0, 2.0, null, null, null),
            FitLaps.Sample(0, 0.5, 1.5, null, null, null),
        )
        assertEquals(listOf(0.5 to 1.5, 1.0 to 2.0), FitRuns.track(samples))
    }
}
