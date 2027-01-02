// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.ui.Bidi
import io.github.saltboard.core.ui.components.ChoiceLabelFit
import io.github.saltboard.core.ui.formatValue
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.qa.QaRequest
import io.github.saltboard.testing.ShippedLanguageRule
import io.github.saltboard.testing.shippedLanguages
import io.github.saltboard.testing.textLayoutOrNull
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The Min / Avg / Max tiles of the metric detail on a 360 dp phone at 200 % font, in every shipped
 * language, measured in the real fonts (#292): each value is whole on one line with its minutes or
 * its unit ("7h 32m", "52 S/min"), and no label breaks inside a word. Synthetic values.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class StatsTilesRenderTest(private val language: String) {
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(ShippedLanguageRule(language)).around(compose)

    private val today = LocalDate.parse("2026-12-03")

    /** A minimum, a maximum and, on the other days, a value in between, per metric. */
    private val samples = mapOf(
        DetailMetric.Sleep to Pair(6.2, 8.75),
        DetailMetric.HeartRate to Pair(52.0, 104.0),
        DetailMetric.Calories to Pair(1_052.0, 2_487.0),
        DetailMetric.Distance to Pair(12.4, 28.6),
        DetailMetric.Steps to Pair(1_111.0, 111_111.0),
    )

    @Test
    fun atDoubleFontEveryValueIsWholeAndNoLabelBreaksInsideAWord() {
        show(fontScale = 2f)
        val res = RuntimeEnvironment.getApplication()
        val labels = listOf(R.string.metric_min, R.string.metric_avg, R.string.metric_max)
            .map(res::getString)
        val locale = QaRequest.systemLocale(language)
        samples.forEach { (metric, sample) ->
            val texts = textsIn(metric.name)
            labels.forEach { label ->
                val layout = texts.last { it.first == label }.second
                assertTrue(
                    "$language $metric: \"$label\" breaks inside a word",
                    ChoiceLabelFit.fits(layout, Int.MAX_VALUE, locale),
                )
            }
            listOf(sample.first, sample.second).forEach { value ->
                val number = Bidi.strip(formatValue(metric, value))
                val (text, layout) = texts.last { Bidi.strip(it.first).startsWith(number) }
                val what = "$language $metric: \"$text\""
                assertEquals("$what on one line", 1, layout.lineCount)
                assertEquals("$what to its end", text.length, layout.getLineEnd(0))
                val needed = layout.multiParagraph.intrinsics.maxIntrinsicWidth
                assertTrue(
                    "$what needs $needed of ${layout.size.width} px",
                    needed <= layout.size.width + 0.5f,
                )
            }
        }
    }

    /** One number never looks smaller than its neighbours, however long it is. */
    @Test
    fun theThreeValuesHaveOneSize() {
        show(fontScale = 1f)
        samples.forEach { (metric, sample) ->
            val texts = textsIn(metric.name)
            val average = (sample.first + sample.second) / 2
            val sizes = listOf(sample.first, average, sample.second).map { value ->
                val number = Bidi.strip(formatValue(metric, value))
                texts.last { Bidi.strip(it.first).startsWith(number) }.second
                    .layoutInput.style.fontSize
            }
            assertEquals("$language $metric: $sizes", 1, sizes.toSet().size)
            assertTrue("$language $metric: ${sizes.first()}", sizes.first().value >= 14f)
        }
    }

    private fun show(fontScale: Float) {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                SaltboardTheme(darkTheme = false, dynamicColor = false) {
                    Column(
                        Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = SaltboardSpacing.gutter),
                    ) {
                        samples.keys.forEach { metric ->
                            val state = state(metric)
                            val points = MetricDetailMath.series(
                                metric,
                                state.history,
                                state.date,
                                state.range,
                            )
                            Box(Modifier.testTag(metric.name)) {
                                HistoryCard(state, points, true, onRange = {}, onShowDay = {})
                            }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun state(metric: DetailMetric): MetricDetailUiState {
        val (min, max) = samples.getValue(metric)
        val days = (0L until 30L).associate { today.minusDays(it) to (min + max) / 2 }
        return MetricDetailUiState(
            metric = metric,
            date = today,
            today = today,
            range = DetailRange.D30,
            history = HistoryData(
                primary = days + (today.minusDays(3) to min) + (today.minusDays(4) to max),
            ),
            historyLoading = false,
        )
    }

    /** Every text drawn under [tag] with its layout, in order. */
    private fun textsIn(tag: String): List<Pair<String, TextLayoutResult>> = compose.onAllNodes(
        hasAnyAncestor(hasTestTag(tag)) and
            SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult),
        useUnmergedTree = true,
    ).fetchSemanticsNodes().mapNotNull { node ->
        val text = node.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString()
        node.textLayoutOrNull()?.let { text to it }
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun languages(): List<Array<Any>> = shippedLanguages()
    }
}
