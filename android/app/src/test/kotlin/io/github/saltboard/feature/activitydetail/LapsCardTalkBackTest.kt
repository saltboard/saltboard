// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithText
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.fit.FitRuns
import io.github.saltboard.data.model.ActivityRuns
import io.github.saltboard.testing.FakeAppLanguage
import io.github.saltboard.testing.exposedTexts
import io.github.saltboard.testing.talkBackText
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * What TalkBack reads in the laps card ([LapsCard]) of a rowing session and a pool swim (#260):
 * each lap's pace in words ("2:08 per 500 meters", "per 100 meters"), never the symbol; the
 * table's header shows "Split /500 m" for rowing, never for swims. Uses the synthetic FIT files
 * of fixtures/fit/make_synthetic_fit.py.
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [35],
    qualifiers = "en-rUS-w411dp-h2400dp-mdpi",
    application = android.app.Application::class,
)
class LapsCardTalkBackTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun setUp() {
        AppLocale.load(FakeAppLanguage(system = listOf("en-US")))
    }

    @After
    fun tearDown() {
        AppLocale.unload()
    }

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
        compose.onNodeWithText("Split /500 m", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Pace /500 m", useUnmergedTree = true).assertDoesNotExist()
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

    /** Imperial units: rowing laps keep meters, the subtitle's auto lap distance too. */
    @Test
    fun rowingLapsSubtitleIsInMetersInImperial() {
        show("indoor_rowing", "fit_rowing_laps_synthetic.zip", UnitSystem.Imperial)
        compose.onNodeWithText("Auto lap every", substring = true, useUnmergedTree = true)
            .assertTextContains("500 m", substring = true)
        compose.onNodeWithText("0.31 mi", substring = true, useUnmergedTree = true)
            .assertDoesNotExist()
    }

    private fun show(type: String, fixture: String, units: UnitSystem = UnitSystem.Metric) {
        val runs = fit(fixture)
        val laps = buildLapsUi(
            buildLapsModel(type, runs, units),
            ScopeSeriesSource(null, runs),
            water = false,
            withSpeed = false,
            utcOffsetSeconds = null,
        )!!
        compose.setContent {
            MaterialTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    LapsCard(laps, Color.Blue, Color.Red, selected = null, onSelect = {})
                }
            }
        }
    }

    /** The node of the row whose description starts with [name] ("Lap 1,"). */
    private fun lapNode(name: String) = compose.onAllNodes(
        hasContentDescription(name, substring = true),
        useUnmergedTree = true,
    ).onFirst().fetchSemanticsNode()

    private fun fit(name: String): ActivityRuns {
        val download =
            requireNotNull(javaClass.classLoader?.getResource("fixtures/$name")).readBytes()
        return FitRuns.fromFit(requireNotNull(FitRuns.fitBytes(download.inputStream())))
    }
}
