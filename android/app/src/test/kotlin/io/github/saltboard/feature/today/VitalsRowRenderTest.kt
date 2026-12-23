// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.CompactLayout
import io.github.saltboard.core.ui.FormatSymbols
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.feature.metricdetail.ChoiceLabelFit
import io.github.saltboard.navigation.ShortNavBarLabelsRenderTest
import io.github.saltboard.qa.QaRequest
import io.github.saltboard.testing.FakeAppLanguage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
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

    /** The phone's language and direction are set before the activity starts. */
    @get:Rule
    val rules: RuleChain = RuleChain.outerRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                RuntimeEnvironment.setQualifiers(ShortNavBarLabelsRenderTest.qualifiers(language))
                base.evaluate()
            }
        }
    }.around(compose)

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

    @After
    fun tearDown() {
        AppLocale.unload()
        FormatSymbols.use()
    }

    @Test
    fun everyTileIsWhole() {
        show {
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
        show {
            Box(Modifier.testTag("usual")) { VitalsRow(usual) }
            VitalsSkeleton(Modifier.testTag("skeleton"))
        }
        SIZES.forEach { size ->
            val (loaded, loading) = listOf("usual", "skeleton").map { tag ->
                compose.onAllNodes(inSize(size) and hasTestTag(tag), useUnmergedTree = true)
                    .fetchSemanticsNodes().single().size.height
            }
            assertEquals("$language $size", loaded, loading)
        }
    }

    private fun checkRow(size: Size, name: String) {
        val inRow = inSize(size) and hasAnyAncestor(hasTestTag(name))
        val tiles = compose.onAllNodes(inRow and hasClickAction(), useUnmergedTree = true)
            .fetchSemanticsNodes()
        val texts = compose.onAllNodes(inRow and HAS_LAYOUT, useUnmergedTree = true)
            .fetchSemanticsNodes().map { it to it.layout() }
            .groupBy { (node, _) -> tiles.indexOfFirst { node.isInside(it) } }
        val where = "$language $size $name"
        assertEquals(where, setOf(0, 1, 2), texts.keys)
        val form = CompactLayout.tileForm(size.widthDp.toFloat(), size.fontScale)
        texts.values.flatten().forEach { (node, layout) -> checkText(node, layout, where) }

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

    /** The text's own size holds every line ([isInside] then keeps it in its tile). */
    private fun checkText(node: SemanticsNode, layout: TextLayoutResult, where: String) {
        val what = "$where: \"${layout.layoutInput.text}\""
        val lines = 0 until layout.lineCount
        val width = lines.maxOf { layout.getLineRight(it) - layout.getLineLeft(it) }
        assertFalse("$what drops lines", layout.multiParagraph.didExceedMaxLines)
        assertTrue("$what: $width in ${node.size}", width <= node.size.width + 0.5f)
        assertTrue(
            "$what: ${layout.multiParagraph.height} in ${node.size}",
            layout.multiParagraph.height <= node.size.height + 0.5f,
        )
        assertTrue(
            "$what breaks inside a word: " + lines.map {
                layout.layoutInput.text.substring(layout.getLineStart(it), layout.getLineEnd(it))
            },
            ChoiceLabelFit.fits(layout, Int.MAX_VALUE, QaRequest.systemLocale(language)),
        )
    }

    /** Whether this text lies inside [tile] on all sides. */
    private fun SemanticsNode.isInside(tile: SemanticsNode): Boolean {
        val (x, y) = positionInRoot - tile.positionInRoot
        return x >= 0 && y >= 0 && x + size.width <= tile.size.width &&
            y + size.height <= tile.size.height
    }

    private fun SemanticsNode.layout(): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        return layouts.single()
    }

    private fun inSize(size: Size) = hasAnyAncestor(hasTestTag(size.toString()))

    /** Shows [content] once per size, each in a window of that size. */
    private fun show(content: @Composable () -> Unit) {
        AppLocale.load(
            FakeAppLanguage(system = listOf(QaRequest.systemLocale(language).toLanguageTag())),
        )
        FormatSymbols.load(RuntimeEnvironment.getApplication().resources)
        compose.setContent {
            Column(Modifier.testTag(ROOT).verticalScroll(rememberScrollState())) {
                SIZES.forEach { size -> InWindow(size, content) }
            }
        }
        compose.onNodeWithTag(ROOT).assertExists()
        compose.waitForIdle()
    }

    @Composable
    private fun InWindow(size: Size, content: @Composable () -> Unit) {
        val density = LocalDensity.current.density
        CompositionLocalProvider(
            LocalDensity provides Density(density, size.fontScale),
            LocalWindowInfo provides Window((size.widthDp * density).toInt()),
        ) {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                Column(
                    Modifier
                        .testTag(size.toString())
                        .requiredWidth(size.widthDp.dp)
                        .padding(horizontal = SaltboardSpacing.gutter),
                ) { content() }
            }
        }
    }

    private class Window(widthPx: Int) : WindowInfo {
        override val isWindowFocused: Boolean = true
        override val containerSize: IntSize = IntSize(widthPx, 2 * widthPx)
    }

    private data class Size(val widthDp: Int, val fontScale: Float)

    companion object {
        private const val ROOT = "root"
        private val HAS_LAYOUT =
            SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult)
        private val SIZES = listOf(320, 360, 411).flatMap { width ->
            listOf(1f, 1.15f, 1.3f, 2f).map { Size(width, it) }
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
        fun languages(): List<Array<Any>> = AppLocale.SHIPPED.map { arrayOf<Any>(it) }
    }
}
