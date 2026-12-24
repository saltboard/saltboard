// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import io.github.saltboard.R
import io.github.saltboard.core.ui.session.SessionMetricKind
import io.github.saltboard.core.ui.session.label
import io.github.saltboard.core.ui.session.labelWith
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.model.Activity
import io.github.saltboard.data.model.ActivityRun
import io.github.saltboard.data.model.ActivityRuns
import io.github.saltboard.data.model.ActivitySummary
import io.github.saltboard.data.model.ActivityType
import io.github.saltboard.feature.share.buildShareContent
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The strong card of an activity takes its numbers from the source of the share image, and what it
 * does not show stands in the card at the end: no number is lost and none is there twice.
 */
class DetailNumbersTest {
    private lateinit var savedLocale: Locale

    @Before
    fun setUp() {
        savedLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() = Locale.setDefault(savedLocale)

    private val full = ActivitySummary(
        distance = 8_240.0,
        duration = 2_791.0,
        movingDuration = 2_700.0,
        averageMovingSpeed = 3.0,
        maxSpeed = 8.6,
        averageHR = 142.0,
        maxHR = 171.0,
        calories = 512.0,
        bmrCalories = 60.0,
        elevationGain = 84.0,
        steps = 7_400,
        moderateIntensityMinutes = 20,
        vigorousIntensityMinutes = 15,
    )

    private val waves = ActivityRuns(
        runs = listOf(
            ActivityRun(1, distanceMeters = 512.0, timerSeconds = 115.0, maxSpeed = 6.2),
            ActivityRun(2, distanceMeters = 1_204.0, timerSeconds = 201.0, maxSpeed = 5.8),
        ),
        activeSeconds = 316.0,
        maxSpeed = 6.2,
    )

    private fun activity(type: String, summary: ActivitySummary) =
        Activity(activityTypeDTO = ActivityType(typeKey = type), summaryDTO = summary)

    private fun ui(type: String, summary: ActivitySummary = full, fit: ActivityRuns? = null) =
        buildActivityDetailUi(activity(type, summary), null, null, fit)

    private fun kinds(type: String, summary: ActivitySummary = full, fit: ActivityRuns? = null) =
        ui(type, summary, fit).detailNumbers(null).metrics.map { it.kind }

    @Test
    fun theCardStartsWithTheNumbersOfTheShareImage() {
        SPORTS.forEach { type ->
            listOf(null, waves).forEach { fit ->
                val shared = buildShareContent(activity(type, full), null, fit)
                val card = ui(type, fit = fit).detailNumbers(null).metrics
                assertEquals(type, shared.hero, card.first())
                assertTrue(type, card.containsAll(shared.metrics.take(3)))
                assertTrue("$type: ${card.size}", card.size in 2..5)
            }
        }
    }

    @Test
    fun everySportLeadsWithItsOwnNumber() {
        val leads = mapOf(
            "running" to SessionMetricKind.Distance,
            "lap_swimming" to SessionMetricKind.Distance,
            "open_water_swimming" to SessionMetricKind.Distance,
            "road_biking" to SessionMetricKind.Distance,
            "walking" to SessionMetricKind.Distance,
            "indoor_rowing" to SessionMetricKind.Distance,
            "strength_training" to SessionMetricKind.Duration,
            "resort_skiing" to SessionMetricKind.Duration,
            "kitesurfing" to SessionMetricKind.Duration,
            "kayaking_v2" to SessionMetricKind.Duration,
            "sup" to SessionMetricKind.Duration,
        )
        leads.forEach { (type, kind) -> assertEquals(type, kind, kinds(type).first()) }
        assertEquals(SessionMetricKind.Waves, kinds("wakesurfing", fit = waves).first())
        // Rowers read their speed as the split.
        assertEquals(
            listOf(
                SessionMetricKind.Distance,
                SessionMetricKind.Duration,
                SessionMetricKind.Pace500,
                SessionMetricKind.AvgHr,
                SessionMetricKind.MaxHr,
            ),
            kinds("indoor_rowing"),
        )
        // Boats, too, show their top speed; paddle tennis is no water sport.
        assertEquals(SessionMetricKind.MaxSpeed, kinds("kayaking_v2").last())
        assertFalse(SessionMetricKind.MaxSpeed in kinds("platform_paddle_tennis"))
    }

    /** The segments of a day on skis are runs; what the strong card of waves says stands below. */
    @Test
    fun aDayOnSkisHasRunsAndNoWaves() {
        val ski = ui("resort_skiing", fit = waves)
        assertEquals(ScopeNoun.Run, ski.scopeSet!!.noun)
        val numbers = ski.detailNumbers(null)
        assertEquals(SessionMetricKind.Duration, numbers.metrics.first().kind)
        assertFalse(ski.metrics.others.any { it.kind == SessionMetricKind.Waves })
        val rest = numbers.rest.associate { it.label to it.value.number }
        assertEquals("1.20", rest[R.string.act_stat_longest_run])
        assertEquals("5:16", rest[R.string.act_stat_active_time])
        val surf = ui("wakesurfing", fit = waves)
        assertEquals(ScopeNoun.Wave, surf.scopeSet!!.noun)
        assertFalse(
            R.string.act_stat_longest_run in surf.detailNumbers(null).rest.map { it.label },
        )
    }

    @Test
    fun withoutADistanceTheTimeLeads() {
        val indoors = full.copy(distance = null)
        SPORTS.forEach { type ->
            assertEquals(type, SessionMetricKind.Duration, kinds(type, indoors).first())
        }
        assertEquals(
            listOf(SessionMetricKind.Duration),
            kinds("running", ActivitySummary(duration = 25.0)),
        )
        assertTrue(kinds("running", ActivitySummary()).isEmpty())
    }

    /** Every stat stands on the strong card or in the card at the end, by its label and value. */
    @Test
    fun noNumberIsLostAndNoneIsThereTwice() {
        SPORTS.forEach { type ->
            val ui = ui(type)
            val numbers = ui.detailNumbers(null)
            val shown = numbers.metrics.map { it.number }
            val moved = ui.stats - numbers.rest.toSet()
            moved.forEach { assertTrue("$type: $it in $shown", it.value.number in shown) }
            assertFalse(
                "$type: twice",
                numbers.rest.any { rest ->
                    numbers.metrics.any {
                        it.number == rest.value.number &&
                            it.unit == rest.value.unit
                    }
                },
            )
        }
    }

    /** The boat's top speed is a number of its own beside the fastest wave, and so is the session. */
    @Test
    fun withWavesTheSpeedOfTheWholeRecordingStays() {
        val numbers = ui("wakesurfing", fit = waves).detailNumbers(null)
        val fastest = numbers.metrics.single { it.kind == SessionMetricKind.MaxSpeed }
        assertEquals("22.3", fastest.number)
        assertEquals(
            "31.0",
            numbers.rest.single { it.label == R.string.act_stat_max_speed }.value.number,
        )
        assertTrue(numbers.rest.any { it.label == R.string.act_stat_session_time })
        // A long wave is written as in the table of the waves.
        val longest = numbers.metrics.single { it.kind == SessionMetricKind.LongestWave }
        val row = ui("wakesurfing", fit = waves).runs!!.rows.single { it.isLongest }.distance!!
        assertEquals(row.number to row.unit, longest.number to longest.unit)
    }

    /** The boat's speed is "Max speed" on the detail, so the best one on a wave is not, anywhere. */
    @Test
    fun theFastestWaveHasItsOwnName() {
        val speed = SessionMetricKind.MaxSpeed
        assertEquals(R.string.joined_fastest_wave, speed.labelWith(waves = true))
        assertEquals(R.string.act_stat_max_speed, speed.labelWith(waves = false))
        SessionMetricKind.entries.filter { it != speed }.forEach {
            assertEquals(it.name, it.label, it.labelWith(waves = true))
        }
    }

    /** One wave: its first numbers on the strong card, the others at the end. */
    @Test
    fun aWaveHasTheSameTwoCards() {
        val ui = ui("wakesurfing", fit = waves)
        val scope = ui.scopeSet!!.scope(2)!!
        val numbers = ui.detailNumbers(scope)
        assertEquals(scope.stats, numbers.shown + numbers.rest)
        assertEquals(R.string.act_stat_distance, numbers.shown.first().label)
        assertTrue(numbers.shown.size <= 5)
    }

    /** An elevation that the watch recorded wrongly stays off both strong card and share image. */
    @Test
    fun aWrongElevationIsOnlyInTheCardAtTheEnd() {
        val wrong = ActivityRuns(altitudeUnreliable = true)
        val numbers = ui("hiking", fit = wrong).detailNumbers(null)
        assertFalse(numbers.metrics.any { it.kind == SessionMetricKind.ElevGain })
        assertTrue(numbers.rest.single { it.label == R.string.act_stat_elevation_gain }.dimmed)
        val shared = buildShareContent(activity("hiking", full), null, wrong, UnitSystem.Metric)
        assertFalse(shared.metrics.any { it.kind == SessionMetricKind.ElevGain })
    }

    private companion object {
        val SPORTS = listOf(
            "running",
            "treadmill_running",
            "walking",
            "hiking",
            "road_biking",
            "lap_swimming",
            "open_water_swimming",
            "wakesurfing",
            "kitesurfing",
            "kayaking_v2",
            "indoor_rowing",
            "strength_training",
            "resort_skiing",
            "something_new",
        )
    }
}
