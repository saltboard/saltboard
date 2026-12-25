// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.saltboard.R
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.LocalUnitSystem
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.model.Activity
import io.github.saltboard.data.model.ActivityRun
import io.github.saltboard.data.model.ActivityRuns
import io.github.saltboard.data.model.ActivitySummary
import io.github.saltboard.data.model.ActivityType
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
 * chips as in the map's label, in both unit systems, each chip is read once, and a wave's row
 * reads its values in words. Synthetic values.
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
        val spoken = listOf("Whole hike", "Split 1, Fastest", "Split 2", "Split 3")
        assertEquals(spoken, chips.map { it.talkBackText() })
        chips.zip(spoken).forEach { (chip, text) -> chip.assertReadsOnly(text) }
        assertEquals(
            listOf(false, false, true, false),
            chips.map { it.config.getOrNull(SemanticsProperties.Selected) },
        )
        val map = compose.activity.getString(R.string.act_map_of_split, 2)
        assertEquals("Map of split 2", map)
    }

    /** The cross of the chosen chip is a second tap: it shows the whole activity again. */
    @Test
    fun theChosenChipClearsTheChoice() {
        val scopes = ScopeSet(ScopeNoun.Lap, WholeNoun.Run, (1..3).map(::scope))
        val chosen = mutableListOf<Int?>()
        val chips = show { ScopeBar(scopes, selected = 2, onSelect = { chosen += it }) }
        val labels = chips.map { it.config[SemanticsActions.OnClick].label }
        assertEquals(listOf(null, null, "Show the whole activity", null), labels)
        chips.forEach { chip ->
            compose.runOnUiThread { chip.config[SemanticsActions.OnClick].action!!.invoke() }
        }
        assertEquals(listOf(null, 1, null, 3), chosen)
    }

    @Test
    fun aWaveReadsItsValuesInWordsAndIsNoTapTarget() {
        val waves = buildRunsUi(
            ActivityRuns(
                runs = listOf(
                    ActivityRun(
                        1,
                        distanceMeters = 1_200.0,
                        timerSeconds = 152.0,
                        avgSpeed = 7.8,
                        maxSpeed = 9.5,
                    ),
                    ActivityRun(2, distanceMeters = 450.0, timerSeconds = 61.0),
                ),
            ),
        )!!
        assertEquals(
            emptyList<SemanticsNode>(),
            show { RunsCard(waves, Color.Blue, selected = 2) },
        )
        val rows = compose.onAllNodes(
            hasContentDescription("Wave ", substring = true),
            useUnmergedTree = true,
        ).fetchSemanticsNodes()
        assertEquals(2, rows.size)
        rows[0].assertReadsOnly(
            "Wave 1, Longest, 1.20 kilometers, 2 minutes 32 seconds, " +
                "avg 28.1 kilometers per hour, max 34.2 kilometers per hour",
        )
        rows[1].assertReadsOnly("Wave 2, 450 meters, 1 minute 1 second")
        assertEquals(
            listOf(null, true),
            rows.map { it.config.getOrNull(SemanticsProperties.Selected) },
        )
    }

    /** The strong card has a pause between a label and its number, as the tiles under it. */
    @Test
    fun theStrongCardReadsItsLabelsApartFromTheirNumbers() {
        val run = Activity(
            activityTypeDTO = ActivityType(typeKey = "running"),
            summaryDTO = ActivitySummary(
                distance = 8_000.0,
                duration = 2_700.0,
                averageMovingSpeed = 2.8,
            ),
        )
        val ui = buildActivityDetailUi(run, null, null, null)
        show {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                DetailHero(ui, scopes = null, selected = null, surfArt = false)
            }
        }
        listOf("Distance, 8", "Duration, 45 minutes").forEach { words ->
            val nodes = compose.onAllNodes(
                hasContentDescription(words, substring = true),
                useUnmergedTree = true,
            )
            assertTrue(words, nodes.fetchSemanticsNodes().isNotEmpty())
        }
    }

    /** A hundred waves: the first ten, and the others on request. */
    @Test
    fun manyWavesAreFoldedAtFirst() {
        val waves = buildRunsUi(
            ActivityRuns(
                runs = (1..100).map {
                    ActivityRun(it, distanceMeters = 300.0 + it, timerSeconds = 40.0)
                },
            ),
        )!!
        show { RunsCard(waves, Color.Blue, selected = null) }
        val rows = hasContentDescription("Wave ", substring = true)
        compose.onAllNodes(rows, useUnmergedTree = true).assertCountEquals(10)
        compose.onNodeWithText("Show all (100)").performClick()
        compose.onAllNodes(rows, useUnmergedTree = true).assertCountEquals(100)
    }

    /** Waves that read the same, and a single one, have no longest. */
    @Test
    fun equalWavesHaveNoLongest() {
        fun longest(vararg meters: Double) = buildRunsUi(
            ActivityRuns(
                runs = meters.mapIndexed { i, far -> ActivityRun(i + 1, distanceMeters = far) },
            ),
        )!!.scopes.filter { it.isLongest }.map { it.number }
        assertEquals(emptyList<Int>(), longest(300.1, 300.2))
        assertEquals(emptyList<Int>(), longest(300.0))
        assertEquals(listOf(2), longest(300.0, 320.0))
    }

    /** The marked row stays in sight: the first ten and that one. */
    @Test
    fun aFoldedTableKeepsTheMarkedRow() {
        assertEquals((1..10) + 40, foldedRows((1..100).toList()) { it == 40 })
        assertEquals((1..10).toList(), foldedRows((1..100).toList()) { it == 3 })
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
