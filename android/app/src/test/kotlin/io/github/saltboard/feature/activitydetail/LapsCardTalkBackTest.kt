// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import io.github.saltboard.core.ui.unbrokenUnit
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.fit.FitRuns
import io.github.saltboard.data.model.ActivityLap
import io.github.saltboard.data.model.ActivityRuns
import io.github.saltboard.testing.LocaleRule
import io.github.saltboard.testing.assertReadsOnly
import io.github.saltboard.testing.exposedTexts
import io.github.saltboard.testing.talkBackText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * What TalkBack reads in the laps card ([LapsCard]) (#260, #278): each lap's distance, time, pace
 * and heart rate in words ("2:08 per 500 meters", "8 minutes 32 seconds"), never a symbol, and
 * whether it is the chosen one; the table's header shows "Split /500 m" for rowing,
 * never for swims, and at 200 % font the wrapped values keep their column labels. Uses the
 * synthetic FIT files of fixtures/fit/make_synthetic_fit.py.
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [35],
    qualifiers = "en-rUS-w411dp-h2400dp-mdpi",
    application = android.app.Application::class,
)
class LapsCardTalkBackTest {
    @get:Rule
    val locales = LocaleRule(phone = "en-US")

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun rowingLapsReadTheSplitPer500Meters() {
        show("indoor_rowing", "fit_rowing_laps_synthetic.zip")
        val lap = lapNode("Lap 1,")
        val spoken = lap.talkBackText()
        assertTrue(spoken, "2:08 per 500 meters" in spoken)
        assertFalse(spoken, "/500 m" in spoken)
        val texts = lap.exposedTexts()
        assertFalse(texts.toString(), texts.any { "/500" in it })
        // The table's header (drawn, hidden from TalkBack, which reads each row in full): the
        // split, never "Pace", which reads as stroke rate to rowers in some languages.
        compose.onNodeWithText(unbrokenUnit("Split /500 m"), useUnmergedTree = true).assertExists()
        compose.onNodeWithText(
            unbrokenUnit("Pace /500 m"),
            useUnmergedTree = true,
        ).assertDoesNotExist()
    }

    /** Open water follows the person's miles: laps in yards, their pace per 100 yards. */
    @Test
    fun openWaterLapsReadYardsInImperial() {
        val laps = (1..3).map {
            ActivityLap(it, distanceMeters = 457.2, timerSeconds = 500.0 + it)
        }
        show("open_water_swimming", ActivityRuns(laps = laps), UnitSystem.Imperial)
        compose.onNodeWithText(unbrokenUnit("Pace /100 yd"), useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Auto lap every", substring = true, useUnmergedTree = true)
            .assertTextContains("500\u00A0yd", substring = true)
        val spoken = lapNode("Lap 1,").talkBackText()
        listOf("500 yards", "1:40 per 100 yards").forEach { assertTrue(spoken, it in spoken) }
    }

    @Test
    fun poolIntervalsReadThePacePer100Meters() {
        show("lap_swimming", "fit_pool_synthetic.zip")
        val interval = lapNode("Interval 1,")
        val spoken = interval.talkBackText()
        assertTrue(spoken, "per 100 meters" in spoken)
        assertFalse(spoken, "/100 m" in spoken)
        val texts = interval.exposedTexts()
        assertFalse(texts.toString(), texts.any { "/100" in it })
        // The split header is rowing's alone.
        compose.onNodeWithText("Split", substring = true, useUnmergedTree = true)
            .assertDoesNotExist()
    }

    /** A yard pool in both unit systems: its length, intervals and paces in yards, no meters. */
    @Test
    fun yardPoolIntervalsReadYards() {
        show("lap_swimming", "fit_pool_yards_synthetic.zip")
        val interval = lapNode("Interval 1,")
        val spoken = interval.talkBackText()
        listOf("100 yards", "1:40 per 100 yards").forEach {
            assertTrue("$it: $spoken", it in spoken)
        }
        assertFalse(spoken, "meters" in spoken)
        listOf("Pool 25\u00A0yd", "3 × 100\u00A0yd").forEach {
            compose.onNodeWithText(it, substring = true, useUnmergedTree = true).assertExists()
        }
    }

    /** Imperial units: rowing laps keep meters, the subtitle's auto lap distance too. */
    @Test
    fun rowingLapsSubtitleIsInMetersInImperial() {
        show("indoor_rowing", "fit_rowing_laps_synthetic.zip", UnitSystem.Imperial)
        compose.onNodeWithText("Auto lap every", substring = true, useUnmergedTree = true)
            .assertTextContains("500\u00A0m", substring = true)
        compose.onNodeWithText("0.31 mi", substring = true, useUnmergedTree = true)
            .assertDoesNotExist()
    }

    @Test
    fun aLapReadsItsDistanceAndHeartRateInWords() {
        show("indoor_rowing", "fit_rowing_laps_synthetic.zip")
        // Lap 5: 300 m at 148 beats per minute.
        val lap = lapNode("Lap 5,")
        val spoken = lap.talkBackText()
        lap.assertReadsOnly(spoken)
        listOf("300 meters", "heart rate 148 beats per minute").forEach {
            assertTrue("$it: $spoken", it in spoken)
        }
    }

    @Test
    fun aMixedLapReadsItsTimeAsADuration() {
        val laps = listOf(
            ActivityLap(1, distanceMeters = 1_200.0, timerSeconds = 512.0),
            ActivityLap(2, distanceMeters = 800.0, timerSeconds = 230.0),
        )
        show("running", ActivityRuns(laps = laps))
        val lap = lapNode("Lap 1,")
        val spoken = lap.talkBackText()
        lap.assertReadsOnly(spoken)
        assertTrue(spoken, "1.20 kilometers, 8 minutes 32 seconds" in spoken)
    }

    @Test
    fun poolRestsAndLengthsReadTheirTimesInWords() {
        show("lap_swimming", "fit_pool_synthetic.zip")
        val rests = compose.onAllNodes(
            hasText("Rest ", substring = true) or hasContentDescription("Rest ", substring = true),
            useUnmergedTree = true,
        ).fetchSemanticsNodes()
        assertTrue(rests.isNotEmpty())
        rests.forEach {
            val spoken = it.talkBackText()
            assertTrue(spoken, "seconds" in spoken || "minute" in spoken)
        }
        compose.onAllNodesWithContentDescription("Show lengths", substring = true).onFirst()
            .performClick()
        val length = compose.onAllNodes(
            hasContentDescription("Length 1,", substring = true),
            useUnmergedTree = true,
        ).onFirst().fetchSemanticsNode()
        val spoken = length.talkBackText()
        length.assertReadsOnly(spoken)
        assertTrue(spoken, "seconds" in spoken && "SWOLF" in spoken)
    }

    /** The chips choose a lap; here its row is marked, and no row is a tap target. */
    @Test
    fun theChosenLapIsMarkedInTheTable() {
        show("running", "fit_run_laps_synthetic.zip", selected = 2)
        val chosen = listOf("Lap 1,", "Lap 2,")
            .map { lapNode(it).config.getOrNull(SemanticsProperties.Selected) }
        assertEquals(listOf(null, true), chosen)
        assertEquals(
            emptyList<String>(),
            compose.onAllNodes(hasClickAction(), useUnmergedTree = true).fetchSemanticsNodes()
                .map { it.talkBackText() }.filter { it.startsWith("Lap ") },
        )
    }

    /** A ride's average power, only in its table, is read with the unit in words. */
    @Test
    fun aRideLapReadsItsAveragePower() {
        val laps = listOf(
            ActivityLap(1, distanceMeters = 12_000.0, timerSeconds = 1_510.0, avgPower = 162),
            ActivityLap(2, distanceMeters = 8_500.0, timerSeconds = 1_180.0, avgPower = 141),
        )
        show("road_biking", ActivityRuns(laps = laps))
        assertRowReads("Lap 1,", "average power 162 watts")
    }

    @Test
    fun aHikeSplitReadsItsAscentAndDescent() {
        show("hiking", "fit_hike_synthetic.zip")
        assertRowReads("Split 1,", "ascent 50 meters, descent 0 meters")
    }

    @Test
    fun aPoolIntervalReadsItsSwolf() {
        show("lap_swimming", "fit_pool_synthetic.zip")
        assertRowReads("Interval 1,", "SWOLF 38")
    }

    @Test
    fun aWorkoutStepReadsItsNumberAndItsName() {
        show("running", "fit_workout_synthetic.zip")
        assertRowReads("Interval 1, Run,", "400 meters")
        assertRowReads("Warm up,", "9 minutes 2 seconds")
    }

    /** The name of a step is the person's own word. */
    @Test
    fun aWorkoutStepCalledMaxIsReadAsWritten() {
        val runs = fit("fit_workout_synthetic.zip")
        show("running", runs.copy(laps = runs.laps.map { it.copy(stepName = "Max") }))
        assertRowReads("Interval 1, Max,", "400 meters")
    }

    /** The difference from the average is a time, never the "0:21" of a clock (#285). */
    @Test
    fun aLapReadsItsPaceDifferenceAsATime() {
        show("running", "fit_run_laps_synthetic.zip")
        assertRowReads("Lap 1,", "21 seconds slower than average")
    }

    /** The chart names its laps as the rows do, and every pace has its unit. */
    @Test
    fun theChartReadsItsPacesWithTheirUnit() {
        val laps = listOf(300.0, 310.0, 290.0).mapIndexed { i, seconds ->
            ActivityLap(i + 1, distanceMeters = 1_000.0, timerSeconds = seconds)
        }
        show("running", ActivityRuns(laps = laps))
        val spoken = "Pace compared with the average of 5:00 per kilometer. " +
            "Fastest: Lap 3, 4:50 per kilometer, 10 seconds faster than average. " +
            "Slowest: Lap 2, 5:10 per kilometer."
        compose.onNodeWithContentDescription(spoken, substring = true, useUnmergedTree = true)
            .assertExists()
    }

    /** Laps at 30.0 and 30.6 km/h: less than 0.5 from the average is still a difference. */
    @Test
    fun aLapReadsItsSpeedDifferenceWithItsUnit() {
        val laps = listOf(10_000.0, 10_200.0).mapIndexed { i, meters ->
            ActivityLap(i + 1, distanceMeters = meters, timerSeconds = 1_200.0)
        }
        show("road_biking", ActivityRuns(laps = laps))
        assertRowReads("Lap 1,", "0.3 kilometers per hour slower than average")
        assertRowReads("Lap 2,", "0.3 kilometers per hour faster than average")
    }

    /** A difference that rounds to nothing has no sign and reads as the average. */
    @Test
    fun aTinyPaceDifferenceIsZeroWithoutASign() {
        val laps = listOf(300.0, 300.4, 300.2).mapIndexed { i, seconds ->
            ActivityLap(i + 1, distanceMeters = 1_000.0, timerSeconds = seconds)
        }
        show("running", ActivityRuns(laps = laps))
        listOf("\u22120:00", "+0:00").forEach {
            compose.onNodeWithText(it, useUnmergedTree = true).assertDoesNotExist()
        }
        assertEquals(
            3,
            compose.onAllNodes(hasText("0:00"), useUnmergedTree = true).fetchSemanticsNodes().size,
        )
        assertRowReads("Lap 2,", "same as average")
    }

    /** The button names its interval and is a full 48 dp touch target (mdpi: 1 px = 1 dp). */
    @Test
    fun theLengthsButtonNamesItsIntervalAndIsLargeEnough() {
        show("lap_swimming", "fit_pool_synthetic.zip")
        val button = compose.onNodeWithContentDescription("Show lengths: Interval 1")
        val size = button.fetchSemanticsNode().size
        assertTrue("$size", size.width >= 48 && size.height >= 48)
        button.performClick()
        compose.onNodeWithContentDescription("Hide lengths: Interval 1").assertExists()
    }

    private fun assertRowReads(name: String, value: String) {
        val row = lapNode(name)
        val spoken = row.talkBackText()
        row.assertReadsOnly(spoken)
        assertTrue(spoken, spoken.startsWith(name) && value in spoken)
    }

    @Test
    fun at200PercentFontEveryValueHasItsColumnLabel() {
        show("running", "fit_run_laps_synthetic.zip", fontScale = 2f)
        // The first two columns keep their header; the wrapped values carry their labels.
        compose.onNodeWithText("Lap", useUnmergedTree = true).assertExists()
        compose.onNodeWithText(unbrokenUnit("Pace /km"), useUnmergedTree = true).assertExists()
        listOf("vs avg\u00A0\u22120:29\u00A0·", "Avg HR\u00A0147").forEach {
            compose.onNodeWithText(it, useUnmergedTree = true).assertExists()
        }
    }

    private fun show(
        type: String,
        fixture: String,
        units: UnitSystem = UnitSystem.Metric,
        selected: Int? = null,
        fontScale: Float = 1f,
    ) = show(type, fit(fixture), units, selected, fontScale)

    private fun show(
        type: String,
        runs: ActivityRuns,
        units: UnitSystem = UnitSystem.Metric,
        selected: Int? = null,
        fontScale: Float = 1f,
    ) {
        val laps = buildLapsUi(
            buildLapsModel(type, runs, units),
            ScopeSeriesSource(null, runs),
            water = false,
            withSpeed = false,
            utcOffsetSeconds = null,
        )!!
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density.density, fontScale),
            ) {
                MaterialTheme {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        LapsCard(laps, Color.Blue, Color.Red, selected)
                    }
                }
            }
        }
    }

    /** The node of the row whose description starts with [name] ("Lap 1,"). */
    private fun lapNode(name: String) = compose.onAllNodes(
        SemanticsMatcher("is read from \"$name\"") {
            it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
                .any { text -> text.startsWith(name) }
        },
        useUnmergedTree = true,
    ).onFirst().fetchSemanticsNode()

    private fun fit(name: String): ActivityRuns {
        val download =
            requireNotNull(javaClass.classLoader?.getResource("fixtures/$name")).readBytes()
        return FitRuns.fromFit(requireNotNull(FitRuns.fitBytes(download.inputStream())))
    }
}
