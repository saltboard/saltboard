// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import io.github.saltboard.R
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.LocalUnitSystem
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.model.ActivityRun
import io.github.saltboard.data.model.ActivityRuns
import io.github.saltboard.testing.FakeAppLanguage
import io.github.saltboard.testing.assertReadsOnly
import io.github.saltboard.testing.talkBackText
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * What TalkBack reads for the scopes of an activity (#278, #282): a split is a "split" in the
 * scope bar as in the map's label, in both unit systems, each chip is read once, and a wakesurf
 * run's row reads its values in words with its action and selected state. Synthetic values.
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [35],
    qualifiers = "en-rGB-w411dp-h2400dp-mdpi",
    application = android.app.Application::class,
)
class ScopeTalkBackTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun setUp() {
        AppLocale.load(FakeAppLanguage(system = listOf("en-GB")))
    }

    @After
    fun tearDown() {
        AppLocale.unload()
    }

    @Test
    fun splitChipsUseTheMapLabelsNoun() = assertSplitChips(UnitSystem.Metric)

    @Test
    fun mileSplitChipsUseTheMapLabelsNoun() = assertSplitChips(UnitSystem.Imperial)

    private fun assertSplitChips(units: UnitSystem) {
        val scopes = ScopeSet(ScopeNoun.Split, WholeNoun.Hike, (1..3).map(::scope))
        val chips = show {
            CompositionLocalProvider(LocalUnitSystem provides units) {
                ScopeBar(scopes, selected = 2, onSelect = {})
            }
        }
        val spoken = listOf("Whole hike", "Split 1, fastest", "Split 2", "Split 3")
        assertEquals(spoken, chips.map { it.talkBackText() })
        chips.zip(spoken).forEach { (chip, text) -> chip.assertReadsOnly(text) }
        assertEquals(
            listOf(false, false, true, false),
            chips.map { it.config.getOrNull(SemanticsProperties.Selected) },
        )
        val map = compose.activity.getString(R.string.act_map_of_split, 2)
        assertEquals("Map of split 2", map)
    }

    @Test
    fun aRunRowReadsItsValuesInWordsWithItsActionAndState() {
        val runs = buildRunsUi(
            ActivityRuns(
                runs = listOf(
                    ActivityRun(
                        1,
                        distanceMeters = 1_200.0,
                        timerSeconds = 152.0,
                        avgSpeed = 7.8,
                        maxSpeed = 9.5,
                        lats = listOf(-33.05, -33.05),
                        lons = listOf(68.25, 68.26),
                    ),
                    ActivityRun(2, distanceMeters = 450.0, timerSeconds = 61.0),
                    // No GPS point: the map has nothing to draw for it.
                    ActivityRun(3, distanceMeters = 300.0, timerSeconds = 40.0),
                ),
            ),
            sessionSeconds = 900.0,
        )!!
        val chosen = mutableListOf<Int>()
        val rows = show {
            RunsCard(runs, Color.Blue, selected = 2, hasMap = true, onSelect = { chosen += it })
        }
        assertEquals(3, rows.size)
        rows[0].assertReadsOnly(
            "Run 1, longest, 1.20 kilometers, 2 minutes 32 seconds, " +
                "avg 28.1 kilometers per hour, max 34.2 kilometers per hour",
        )
        rows[1].assertReadsOnly("Run 2, 450 meters, 1 minute 1 second")
        val labels = rows.map { it.config[SemanticsActions.OnClick].label }
        assertEquals(
            listOf("Show on map", "Show the whole activity", "Show details"),
            labels,
        )
        assertEquals(
            listOf(false, true, false),
            rows.map { it.config.getOrNull(SemanticsProperties.Selected) },
        )
        rows.forEach { row ->
            compose.runOnUiThread {
                assertTrue(row.config[SemanticsActions.OnClick].action!!.invoke())
            }
        }
        assertEquals(listOf(1, 2, 3), chosen)
    }

    /** The label between the arrows announces the scope once, not again by its visible text. */
    @Test
    fun theStepperReadsItsLabelOnce() {
        val scopes = ScopeSet(ScopeNoun.Split, WholeNoun.Hike, (1..3).map(::scope))
        show { RunStepper(scopes, selected = 2, onSelect = {}) }
        val label = compose.onNode(isHeading(), useUnmergedTree = true).fetchSemanticsNode()
        label.assertReadsOnly("Split 2 of 3. Stats show this split only.")
        assertEquals(
            LiveRegionMode.Polite,
            label.config.getOrNull(SemanticsProperties.LiveRegion),
        )
    }

    private fun scope(number: Int) = RunScope(
        number = number,
        isLongest = number == 1,
        stats = emptyList(),
        heartRate = null,
        speed = null,
        hasGps = true,
        startLocal = null,
        endLocal = null,
    )

    /** Shows [content] and returns its tap targets in order. */
    private fun show(content: @Composable () -> Unit): List<SemanticsNode> {
        compose.setContent { MaterialTheme { Column { content() } } }
        return compose.onAllNodes(hasClickAction(), useUnmergedTree = true).fetchSemanticsNodes()
    }
}
