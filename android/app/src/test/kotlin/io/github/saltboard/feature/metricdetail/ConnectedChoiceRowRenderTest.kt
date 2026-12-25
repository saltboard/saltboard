// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.metric.CompositionMetric
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The History card's connected button groups on a 360 dp phone (the card between the screen's
 * gutters) in German and French, at 100 % and 200 % font, and in Arabic at 200 %: every label of the range buttons, the
 * Weight metric switch and Body Battery's switch is laid out whole, with no ellipsis and no line
 * that ends inside a word. The font scale is linear here (28 sp labels at 200 %), larger than
 * Android 14's non-linear scale, so a pass here holds on a phone too. Synthetic values.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class ConnectedChoiceRowRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val today = LocalDate.parse("2026-12-03")

    private fun string(id: Int, vararg args: Any): String = compose.activity.getString(id, *args)

    @Test
    @Config(qualifiers = "de-w360dp-h2000dp-mdpi")
    fun germanLabelsAreWholeAt100PercentFont() = assertLabelsWhole(fontScale = 1f)

    @Test
    @Config(qualifiers = "de-w360dp-h2000dp-mdpi")
    fun germanLabelsAreWholeAt200PercentFont() = assertLabelsWhole(fontScale = 2f)

    @Test
    @Config(qualifiers = "fr-w360dp-h2000dp-mdpi")
    fun frenchLabelsAreWholeAt100PercentFont() = assertLabelsWhole(fontScale = 1f)

    @Test
    @Config(qualifiers = "fr-w360dp-h2000dp-mdpi")
    fun frenchLabelsAreWholeAt200PercentFont() = assertLabelsWhole(fontScale = 2f)

    /** Arabic has a word of its own for one year, without the number: the 1Y button is "سنة". */
    @Test
    @Config(qualifiers = "ar-ldrtl-w360dp-h2000dp-mdpi")
    fun arabicRangesAreWholeAt200PercentFont() {
        assertLabelsWhole(fontScale = 2f)
        assertEquals(
            "سنة",
            buttonNodes("سنة").first().config[SemanticsProperties.Text].single().text,
        )
    }

    @Test
    @Config(qualifiers = "de-w360dp-h2000dp-mdpi")
    fun aChoiceOutsideTheScrollingRowIsScrolledIntoView() {
        renderCards(fontScale = 2f, chosen = CompositionMetric.BodyWater)
        val gutter = SaltboardSpacing.gutter.value
        val water = boundsOf(string(R.string.composition_body_water))
        assertTrue("Body water starts in view: $water", water.first >= gutter - 1f)
        assertTrue("Body water ends in view: $water", water.second <= SCREEN_DP - gutter + 1f)
        // The row scrolled to the last choice, so the first one went out at the start: the
        // switch is the scrolling row, not a squeezed one.
        val weight = boundsOf(string(R.string.trends_weight_title))
        assertTrue("Weight scrolled out: $weight", weight.second < gutter)
    }

    private fun assertLabelsWhole(fontScale: Float) {
        renderCards(fontScale, CompositionMetric.Weight)
        val ranges = listOf(
            string(R.string.metric_range_7d, Format.integer(7)),
            string(R.string.metric_range_30d, Format.integer(30)),
            string(R.string.metric_range_90d, Format.integer(90)),
            compose.activity.resources
                .getQuantityString(R.plurals.metric_range_1y, 1, Format.integer(1)),
        )
        val labels = ranges + listOf(
            R.string.trends_weight_title,
            R.string.composition_body_fat,
            R.string.composition_muscle,
            R.string.composition_body_water,
            R.string.metric_bb_view_range,
            R.string.metric_bb_view_charge,
        ).map(::string)
        labels.distinct().forEach { label ->
            buttonLayouts(label).forEach { layout -> assertWhole(label, layout) }
        }
    }

    /** The text of the buttons labelled [label] (the range buttons show on both cards). */
    private fun buttonNodes(label: String): List<SemanticsNode> {
        val onRadio = hasAnyAncestor(
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton),
        )
        val nodes = compose.onAllNodes(hasText(label) and onRadio, useUnmergedTree = true)
            .fetchSemanticsNodes()
        assertTrue("$label is shown on a button", nodes.isNotEmpty())
        return nodes
    }

    /** The text layouts of the buttons labelled [label]. */
    private fun buttonLayouts(label: String): List<TextLayoutResult> {
        val nodes = buttonNodes(label)
        return nodes.map { node ->
            val results = mutableListOf<TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
            assertEquals("one text layout for $label", 1, results.size)
            results.single()
        }
    }

    private fun assertWhole(label: String, layout: TextLayoutResult) {
        // Not `hasVisualOverflow`: for a plain String the semantics layout lays the paragraph out
        // at the constraint width again while the node shrinks a short one-line label to its
        // text, so a centred "7 j" (17 px in a 64 px button) would read as overflowing. What the
        // eye sees is checked instead: the text's height and every line's ink width fit the node.
        assertFalse("$label is taller than its button", layout.didOverflowHeight)
        (0 until layout.lineCount).forEach { line ->
            val ink = layout.getLineRight(line) - layout.getLineLeft(line)
            assertTrue(
                "$label line $line is $ink px wide in ${layout.size.width} px DBG" +
                    (0 until layout.lineCount).map {
                        listOf(
                            layout.getLineStart(it),
                            layout.getLineEnd(it),
                            layout.getLineLeft(it),
                            layout.getLineRight(it),
                        )
                    } +
                    layout.layoutInput.constraints +
                    layout.layoutInput.softWrap +
                    layout.layoutInput.maxLines,
                ink <= layout.size.width + INK_SLACK_PX,
            )
        }
        assertTrue("$label takes ${layout.lineCount} lines", layout.lineCount <= 2)
        (0 until layout.lineCount).forEach { line ->
            assertFalse("$label line $line ends in an ellipsis", layout.isLineEllipsized(line))
        }
        (1 until layout.lineCount).forEach { line ->
            val start = layout.getLineStart(line)
            val before = label[start - 1]
            assertTrue(
                "$label breaks inside a word: \"${label.take(start)}|${label.drop(start)}\"",
                before.isWhitespace() || before == '-' || before == SOFT_HYPHEN,
            )
        }
    }

    /** Left and right of the button text [label] in the root, in dp (mdpi: 1 px = 1 dp). */
    private fun boundsOf(label: String): Pair<Float, Float> {
        // Unclipped: the scrolling row clips what it scrolled out.
        val node = buttonNodes(label).single()
        val left = node.positionInRoot.x
        return left to left + node.size.width
    }

    /** The Weight and Body Battery History cards between the gutters of a 360 dp screen. */
    private fun renderCards(fontScale: Float, chosen: CompositionMetric) {
        val days = (0L until 30L).map { today.minusDays(it) }
        val weight = MetricDetailUiState(
            metric = DetailMetric.Weight,
            date = today,
            today = today,
            range = DetailRange.D30,
            history = HistoryData(
                primary = days.associateWith { 80.0 },
                bodyFat = days.associateWith { 20.0 },
                muscle = days.associateWith { 35.0 },
                bodyWater = days.associateWith { 55.0 },
            ),
            historyLoading = false,
        )
        val bodyBattery = MetricDetailUiState(
            metric = DetailMetric.BodyBattery,
            date = today,
            today = today,
            range = DetailRange.D30,
            history = HistoryData(
                primary = days.associateWith { 80.0 },
                secondary = days.associateWith { 20.0 },
                charge = days.associateWith { 45.0 },
            ),
            historyLoading = false,
        )
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                SaltboardTheme(dynamicColor = false) {
                    Column(
                        Modifier.width(SCREEN_DP.dp).padding(horizontal = SaltboardSpacing.gutter),
                    ) {
                        WeightHistoryCard(weight, chosen, {}, {}, {})
                        BodyBatteryHistoryCard(bodyBattery, BodyBatteryView.DailyRange, {}, {}, {})
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private companion object {
        const val SCREEN_DP = 360f
        const val SOFT_HYPHEN = '\u00AD'

        /** Sub-pixel rounding between a line's float width and the node's whole pixels. */
        const val INK_SLACK_PX = 1f
    }
}
