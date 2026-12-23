// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import android.content.Context
import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.metric.CompositionMetric
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.components.ChoiceLabelFit
import io.github.saltboard.core.ui.components.PeriodBarLabels
import io.github.saltboard.core.ui.components.PeriodBarState
import io.github.saltboard.core.ui.components.SaltboardPeriodTopBar
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.qa.QaRequest
import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Titles on a 360 dp phone (#218): the History card header in German and French at 100 % and
 * 200 % font never breaks a word (the range moves under the title when both do not fit on one
 * line), and the period top bar's title, for every metric in all 12 shipped languages at 200 %
 * font and for Today, Week and Month titles, is either whole on its line or ends in an ellipsis:
 * never a hidden cut. Word boundaries are [ChoiceLabelFit]'s. The font scale is linear (larger
 * than Android 14's non-linear scale), so a pass here holds on a phone too. Synthetic values.
 */
@OptIn(ExperimentalMaterial3Api::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class MetricTitlesRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val today = LocalDate.parse("2026-12-03")

    // ---------------------------------------------------------------- History card header

    @Test
    @Config(qualifiers = "de-w360dp-h3000dp-mdpi")
    fun germanHistoryHeaderAt100PercentFont() = assertHistoryHeaders(1f, Locale.GERMAN)

    @Test
    @Config(qualifiers = "de-w360dp-h3000dp-mdpi")
    fun germanHistoryHeaderAt200PercentFont() = assertHistoryHeaders(2f, Locale.GERMAN)

    @Test
    @Config(qualifiers = "fr-w360dp-h3000dp-mdpi")
    fun frenchHistoryHeaderAt100PercentFont() = assertHistoryHeaders(1f, Locale.FRENCH)

    @Test
    @Config(qualifiers = "fr-w360dp-h3000dp-mdpi")
    fun frenchHistoryHeaderAt200PercentFont() = assertHistoryHeaders(2f, Locale.FRENCH)

    private fun assertHistoryHeaders(fontScale: Float, locale: Locale) {
        renderHistoryCards(fontScale)
        val title = compose.activity.getString(R.string.metric_history_title)
        val headers = compose.onAllNodes(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading),
            useUnmergedTree = true,
        ).fetchSemanticsNodes().filter { heading ->
            val first = heading.children.firstOrNull()?.config?.getOrNull(SemanticsProperties.Text)
            heading.children.size == 2 && first?.firstOrNull()?.text == title
        }
        assertEquals("the three History headers", 3, headers.size)
        val stacked = headers.map { header ->
            val (titleNode, rangeNode) = header.children
            val titleLayout = layoutOf(titleNode)
            val rangeLayout = layoutOf(rangeNode)
            assertEquals(title, titleLayout.layoutInput.text.text)
            assertWholeWords(titleLayout, locale)
            assertWholeWords(rangeLayout, locale)
            val titleBox = titleNode.boundsInRoot
            val rangeBox = rangeNode.boundsInRoot
            val range = rangeLayout.layoutInput.text.text
            assertFalse("$title and $range overlap", titleBox.overlaps(rangeBox))
            assertInside(title, titleBox, header.boundsInRoot)
            assertInside(range, rangeBox, header.boundsInRoot)
            // Side by side exactly when both fit on one line; otherwise the range is under it.
            val fits = titleBox.width + rangeBox.width <= header.boundsInRoot.width + 1f
            if (fits) {
                assertEquals("$range next to $title", titleBox.center.y, rangeBox.center.y, 1f)
            } else {
                assertTrue("$range under $title", rangeBox.top >= titleBox.bottom - 1f)
            }
            !fits
        }
        if (fontScale == 2f) {
            // The year-long range ("Dez. 2025 – Dez. 2026") does not fit next to the title.
            assertTrue("a header with its range under the title", stacked.any { it })
        }
    }

    /**
     * The Weight and Body Battery History cards (30 days) and the Steps one (a year) between the
     * gutters of a 360 dp screen.
     */
    private fun renderHistoryCards(fontScale: Float) {
        val days = (0L until 30L).map { today.minusDays(it) }
        fun state(metric: DetailMetric, history: HistoryData) = MetricDetailUiState(
            metric = metric,
            date = today,
            today = today,
            range = DetailRange.D30,
            history = history,
            historyLoading = false,
        )
        val weight = state(
            DetailMetric.Weight,
            HistoryData(
                primary = days.associateWith { 80.0 },
                bodyFat = days.associateWith { 20.0 },
            ),
        )
        val bodyBattery = state(
            DetailMetric.BodyBattery,
            HistoryData(
                primary = days.associateWith { 80.0 },
                secondary = days.associateWith { 20.0 },
            ),
        )
        // A year: the longest range label, with both years.
        val year = (0L until 400L).map { today.minusDays(it) }
        val steps = state(DetailMetric.Steps, HistoryData(primary = year.associateWith { 8000.0 }))
            .copy(range = DetailRange.Y1)
        compose.setContent {
            WithFontScale(fontScale) {
                SaltboardTheme(dynamicColor = false) {
                    Column(
                        Modifier.width(SCREEN_DP.dp).padding(horizontal = SaltboardSpacing.gutter),
                    ) {
                        WeightHistoryCard(weight, CompositionMetric.Weight, {}, {}, {})
                        BodyBatteryHistoryCard(bodyBattery, BodyBatteryView.DailyRange, {}, {}, {})
                        val points = MetricDetailMath.series(
                            DetailMetric.Steps,
                            steps.history,
                            steps.date,
                            steps.range,
                        )
                        HistoryCard(steps, points, hasValues = true, onRange = {}, onShowDay = {})
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    // ---------------------------------------------------------------- period top bar

    @Test
    @Config(qualifiers = "en-w360dp-h3000dp-mdpi")
    fun everyMetricTitleIsWholeOrEllipsizedInEveryLanguageAt200PercentFont() {
        val english = string(Locale.ENGLISH, R.string.metric_history_title)
        val bars = AppLocale.SHIPPED.flatMap { language ->
            val locale = QaRequest.systemLocale(language)
            if (language != "en") {
                // The strings really are the language's own, not the English fallback.
                assertNotEquals(language, english, string(locale, R.string.metric_history_title))
            }
            DetailMetric.entries.map { metric ->
                Bar(language, locale, string(locale, metric.titleRes()), isMetric = true)
            }
        }
        renderBars(bars)
        val cut = assertBarTitles(bars)
        // Shown in the test log: the titles that end in an ellipsis at 200 % on 360 dp.
        println("Ellipsized metric titles at 200 % on 360 dp: $cut")
    }

    @Test
    @Config(qualifiers = "de-w360dp-h3000dp-mdpi")
    fun todayWeekAndMonthTitlesAreWholeOrEllipsizedAt200PercentFont() {
        // Synthetic Today, Week and Month titles in German and French, the longest languages.
        val titles = listOf(
            "de" to "Heute",
            "de" to "30. Nov. – 6. Dez. 2026",
            "de" to "Dezember 2026",
            "fr" to "Aujourd’hui",
            "fr" to "30 nov. – 6 déc. 2026",
            "fr" to "décembre 2026",
        )
        val bars = titles.map { (language, title) ->
            Bar(language, QaRequest.systemLocale(language), title, isMetric = false)
        }
        renderBars(bars)
        assertBarTitles(bars)
    }

    /** One top bar: a metric detail's (back arrow, today button) or a tab's (settings). */
    private data class Bar(
        val language: String,
        val locale: Locale,
        val title: String,
        val isMetric: Boolean,
    )

    private fun string(locale: Locale, id: Int): String {
        val config = Configuration(compose.activity.resources.configuration)
        config.setLocale(locale)
        val context: Context = compose.activity.createConfigurationContext(config)
        return context.getString(id)
    }

    /** Every bar in [bars] on a 360 dp screen at 200 % font, one under the other. */
    private fun renderBars(bars: List<Bar>) {
        compose.setContent {
            WithFontScale(2f) {
                SaltboardTheme(dynamicColor = false) {
                    Column(Modifier.width(SCREEN_DP.dp).verticalScroll(rememberScrollState())) {
                        bars.forEachIndexed { i, bar ->
                            val direction = if (bar.language == "ar") {
                                LayoutDirection.Rtl
                            } else {
                                LayoutDirection.Ltr
                            }
                            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                                Box(Modifier.testTag("bar$i")) { PeriodBar(bar) }
                            }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    @Composable
    private fun PeriodBar(bar: Bar) {
        SaltboardPeriodTopBar(
            state = PeriodBarState(
                title = bar.title,
                subtitle = "16.12.",
                order = 1L,
                // A past day: the "go to today" button too, the narrowest title.
                isCurrent = false,
                canGoBack = true,
                canGoForward = true,
                announcesSubtitle = bar.isMetric,
            ),
            labels = PeriodBarLabels("Pick", "Previous", "Next", "Today"),
            onOpenPicker = {},
            onPrevious = {},
            onNext = {},
            onGoToCurrent = {},
            onBack = if (bar.isMetric) ({}) else null,
            onSettings = if (bar.isMetric) null else ({}),
        )
    }

    /**
     * Checks each bar's title: whole on one line, or cut with an ellipsis. Returns the
     * ellipsized ones as `language: title`.
     */
    private fun assertBarTitles(bars: List<Bar>): List<String> = bars.mapIndexedNotNull { i, bar ->
        val nodes = compose.onAllNodes(
            hasText(bar.title) and hasAnyAncestor(hasTestTag("bar$i")),
            useUnmergedTree = true,
        ).fetchSemanticsNodes()
        assertEquals("${bar.language}: ${bar.title} shown once", 1, nodes.size)
        val layout = layoutOf(nodes.single())
        val what = "${bar.language}: ${bar.title}"
        assertEquals(what, 1, layout.lineCount)
        val ellipsized = layout.isLineEllipsized(0)
        val whole = layout.getLineEnd(0) == bar.title.length &&
            !layout.didOverflowWidth &&
            !layout.multiParagraph.didExceedMaxLines
        assertTrue(
            "$what is cut without an ellipsis: \"${bar.title.take(layout.getLineEnd(0))}\"",
            whole || ellipsized,
        )
        what.takeIf { ellipsized }
    }

    // ---------------------------------------------------------------- shared

    private fun layoutOf(node: SemanticsNode): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        assertEquals("one text layout", 1, results.size)
        return results.single()
    }

    /** No ellipsis, no clipped height and every line break between words ([ChoiceLabelFit]). */
    private fun assertWholeWords(layout: TextLayoutResult, locale: Locale) {
        val text = layout.layoutInput.text.text
        assertFalse("$text is taller than its box", layout.didOverflowHeight)
        (0 until layout.lineCount).forEach { line ->
            assertFalse("$text line $line ends in an ellipsis", layout.isLineEllipsized(line))
        }
        val starts = (1 until layout.lineCount).map { layout.getLineStart(it) }
        assertTrue(
            "$text breaks inside a word at $starts",
            ChoiceLabelFit.breaksBetweenWords(text, starts, locale),
        )
    }

    private fun assertInside(what: String, box: Rect, outer: Rect) {
        assertTrue(
            "$what ($box) inside its header ($outer)",
            box.left >= outer.left - 1f && box.right <= outer.right + 1f,
        )
    }

    @Composable
    private fun WithFontScale(fontScale: Float, content: @Composable () -> Unit) {
        val density = LocalDensity.current
        CompositionLocalProvider(
            LocalDensity provides Density(density.density, fontScale),
            content = content,
        )
    }

    private companion object {
        const val SCREEN_DP = 360f
    }
}
