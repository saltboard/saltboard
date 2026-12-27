// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.CompactLayout
import io.github.saltboard.testing.HAS_LAYOUT
import io.github.saltboard.testing.ShippedLanguageRule
import io.github.saltboard.testing.WindowSize
import io.github.saltboard.testing.assertNoProblems
import io.github.saltboard.testing.holds
import io.github.saltboard.testing.isInside
import io.github.saltboard.testing.shippedLanguages
import io.github.saltboard.testing.showInWindows
import io.github.saltboard.testing.textLayout
import io.github.saltboard.testing.textProblems
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The vitals row in every shipped language on 320, 360 and 411 dp windows at 100, 115, 130 and
 * 200 % font, measured in the real fonts: nothing is cut, no word breaks inside, tiles side by side
 * have one height and their labels and numbers line up, and the loading row has the loaded row's
 * height. The tiles share the row wherever [CompactLayout.tileForm] says so, with at most two lines
 * under each number. Synthetic values.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class VitalsRowRenderTest(private val language: String) {
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(ShippedLanguageRule(language)).around(compose)

    /** The words the loading row stands in for. */
    private val usual = vitals(52, TrendDirection.Same, "BALANCED", StressBand.Low)

    /** Every word a tile can show, over the rows. */
    private val rows = mapOf(
        "usual" to usual,
        "above" to vitals(104, TrendDirection.Up, "UNBALANCED", StressBand.Medium),
        "below" to vitals(47, TrendDirection.Down, "LOW", StressBand.Rest),
        "learning" to vitals(47, null, null, StressBand.High),
        "poor" to vitals(47, null, "POOR", StressBand.High),
        "weekly" to vitals(47, null, "UNBALANCED", StressBand.Rest, lastNight = null),
        "missing" to VitalsModel(null, null, null, null, null),
    )

    @Test
    fun everyTileIsWhole() {
        compose.showInWindows(SIZES) {
            rows.forEach { (name, vitals) ->
                Box(Modifier.testTag(name)) { VitalsRow(vitals) }
            }
            Box(Modifier.testTag("notSynced")) {
                VitalsRow(rows.getValue("missing"), missing = MissingReason.NotSynced)
            }
            Box(Modifier.testTag("earlier")) { VitalsRow(usual, isToday = false) }
        }
        SIZES.forEach { size ->
            (rows.keys + "notSynced" + "earlier").forEach { checkRow(size, it) }
        }
    }

    @Test
    fun theLoadingRowHasTheHeightOfTheUsualRow() {
        compose.showInWindows(SIZES) {
            Box(Modifier.testTag("usual")) { VitalsRow(usual) }
            VitalsSkeleton(Modifier.testTag("skeleton"))
        }
        SIZES.forEach { size ->
            val (loaded, loading) = listOf("usual", "skeleton").map { tag ->
                compose.onAllNodes(size.holds() and hasTestTag(tag), useUnmergedTree = true)
                    .fetchSemanticsNodes().single().size.height
            }
            assertEquals("$language $size", loaded, loading)
        }
    }

    private fun checkRow(size: WindowSize, name: String) {
        val inRow = size.holds() and hasAnyAncestor(hasTestTag(name))
        val tiles = compose.onAllNodes(inRow and hasClickAction(), useUnmergedTree = true)
            .fetchSemanticsNodes()
        val texts = compose.onAllNodes(inRow and HAS_LAYOUT, useUnmergedTree = true)
            .fetchSemanticsNodes().map { it to it.textLayout() }
            .groupBy { (node, _) -> tiles.indexOfFirst { node.isInside(it) } }
        val where = "$language $size $name"
        assertEquals(where, setOf(0, 1, 2), texts.keys)
        val form = CompactLayout.tileForm(size.widthDp.toFloat(), size.fontScale)
        assertNoProblems(
            texts.values.flatten().flatMap { (node, _) -> node.textProblems(language) }
                .map { "$where: $it" },
        )

        val sideBySide = tiles.map { it.positionInRoot.y }.distinct().size == 1
        assertEquals("$where: side by side", !form.ownRow, sideBySide)
        if (sideBySide) {
            assertEquals("$where: heights", 1, tiles.map { it.size.height }.distinct().size)
            assertEquals("$where: widths", 1, tiles.map { it.size.width }.distinct().size)
            listOf("labels", "numbers").forEachIndexed { index, what ->
                val tops = texts.values.map { it[index].first.positionInRoot.y }
                assertEquals("$where: $what", 1, tops.distinct().size)
            }
            texts.values.forEach { tile ->
                val label = tile.first().second
                assertEquals("$where: ${label.layoutInput.text}", 1, label.lineCount)
                val verdict = tile.drop(2).map { it.second }
                assertTrue(
                    "$where: " + verdict.map { "${it.layoutInput.text}: ${it.lineCount}" },
                    verdict.sumOf { it.lineCount } <= 2,
                )
            }
        }
    }

    companion object {
        private val SIZES = listOf(320, 360, 411).flatMap { width ->
            listOf(1f, 1.15f, 1.3f, 2f).map { WindowSize(width, it) }
        }

        private fun vitals(
            restingHr: Int,
            trend: TrendDirection?,
            hrvStatus: String?,
            band: StressBand,
            lastNight: Int? = 44,
        ) = VitalsModel(
            restingHr = restingHr,
            restingHrTrend = trend?.let { Trend(it, delta = 12.0) },
            restingHr7DayAvg = null,
            hrv = HrvTile(
                lastNight = lastNight,
                weeklyAvg = 50,
                status = hrvStatus,
                balancedLow = null,
                balancedUpper = null,
            ),
            stress = StressTile(
                average = 100,
                band = band,
                restPercent = null,
                lowPercent = null,
                mediumPercent = null,
                highPercent = null,
            ),
        )

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun languages(): List<Array<Any>> = shippedLanguages()
    }
}
