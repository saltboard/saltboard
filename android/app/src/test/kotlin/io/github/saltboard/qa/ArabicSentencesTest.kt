// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.feature.share.PreviewSport
import io.github.saltboard.feature.share.ShareCard
import io.github.saltboard.feature.share.ShareFormat
import io.github.saltboard.feature.share.ShareMapMode
import io.github.saltboard.feature.share.SharePreviewRenderTest
import io.github.saltboard.feature.share.ShareStyle
import io.github.saltboard.feature.share.previewModel
import io.github.saltboard.feature.trends.TrendsPeriod
import io.github.saltboard.navigation.ActivityDetailRoute
import io.github.saltboard.navigation.JoinedRoute
import io.github.saltboard.navigation.MetricDetailRoute
import io.github.saltboard.navigation.SaltboardRoot
import io.github.saltboard.navigation.ShareRoute
import io.github.saltboard.navigation.TopLevelDestination
import io.github.saltboard.testing.ArabicPhoneRule
import io.github.saltboard.testing.HAS_LAYOUT
import io.github.saltboard.testing.assertNoProblems
import io.github.saltboard.testing.outOfArabicOrder
import io.github.saltboard.testing.settle
import io.github.saltboard.testing.settleUntil
import io.github.saltboard.testing.textLayout
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Every Arabic sentence of a page is drawn in its reading order, from right to left, values with
 * letters included ("٦س ٤٨د", docs/ux-i18n.md 2.2): the whole page as the app draws it, and the
 * marker of each chart, with Arabic-Indic and with Latin digits.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class ArabicSentencesTest(region: String, private val page: Page) {
    private val phone = ArabicPhoneRule(region)
    private val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(phone).around(compose)

    /** What is drawn: a page of the app, or the share image. */
    enum class Page(val dataSet: QaDataSet = QaDataSet.TypicalDay) {
        Today,
        Week,
        Month,
        Activities(QaDataSet.TwoWakesurfSessions),
        Me(QaDataSet.ChangingMonths),
        Sleep,
        HeartRate,
        Weight,
        Distance,
        Intensity,
        Vo2Max,
        Run(QaDataSet.RunWithLaps),
        Swim(QaDataSet.PoolSwim),
        Hike(QaDataSet.HikeWithSplits),
        Wakesurf(QaDataSet.WakesurfSession),
        Joined(QaDataSet.TwoWakesurfSessions),
        Share(QaDataSet.WakesurfSession),
        ShareImage,
    }

    @Test
    fun everySentenceKeepsItsOrder() {
        compose.mainClock.autoAdvance = false
        if (page == Page.ShareImage) showShareImage() else showApp()
        val sentences = compose.onAllNodes(HAS_LAYOUT, useUnmergedTree = true)
            .fetchSemanticsNodes().map { it.textLayout() }
        assertTrue("only ${sentences.size} texts", sentences.size >= FEWEST_TEXTS)
        assertNoProblems((sentences + markers()).flatMap { it.outOfArabicOrder() })
    }

    private fun showApp() {
        val app = SyntheticApp(compose.activity, page.dataSet, phone = phone.locale)
        app.applySettings(start())
        val route = route(app)
        compose.setContent { SaltboardRoot(app.container, route) }
        val loading = compose.activity.getString(R.string.metric_loading_value)
        compose.settleUntil(LOAD_STEPS, "$page, loaded") {
            compose.onAllNodes(
                SemanticsMatcher("loads") { node ->
                    node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
                        .any { loading in it }
                },
                useUnmergedTree = true,
            ).fetchSemanticsNodes().isEmpty()
        }
    }

    private fun start(): QaStart = when (page) {
        Page.Week -> QaStart(TrendsPeriod.Week)
        Page.Month -> QaStart(TrendsPeriod.Month)
        Page.Activities -> QaStart(TopLevelDestination.Activities)
        Page.Me -> QaStart(TopLevelDestination.Me)
        else -> QaStart()
    }

    private fun route(app: SyntheticApp): Any? {
        val newest = app.account.activities.first().id
        fun metric(metric: DetailMetric, range: DetailRange = DetailRange.D30) =
            MetricDetailRoute(metric.name, "${app.account.today}", range.name)
        return when (page) {
            Page.Sleep -> metric(DetailMetric.Sleep)

            Page.HeartRate -> metric(DetailMetric.HeartRate)

            Page.Weight -> metric(DetailMetric.Weight, DetailRange.D90)

            Page.Distance -> metric(DetailMetric.Distance)

            Page.Intensity -> metric(DetailMetric.Intensity)

            Page.Vo2Max -> metric(DetailMetric.Vo2Max, DetailRange.D90)

            Page.Run, Page.Swim, Page.Hike, Page.Wakesurf -> ActivityDetailRoute(newest)

            Page.Share -> ShareRoute(newest)

            Page.Joined -> {
                val ids = app.account.activities.take(2).map { it.id }.reversed()
                runBlocking { app.container.outings.edit { it.join(ids) } }
                JoinedRoute(newest)
            }

            else -> null
        }
    }

    private fun showShareImage() {
        val format = ShareFormat.Story
        val model = previewModel(
            SharePreviewRenderTest.PreviewCase(
                sport = PreviewSport.Wakesurf,
                format = format,
                mapMode = ShareMapMode.None,
                style = ShareStyle.MatchTheme,
            ),
        )
        // One px per dp, as the image is drawn; the phone's window would cut its lines.
        val size = Modifier.requiredSize(format.widthPx.dp, format.heightPx.dp)
        compose.setContent { Box(size) { ShareCard(model) } }
        compose.settle(steps = 5)
    }

    /** The text of each chart's marker, which the chart draws itself, laid out as it does. */
    private fun markers(): List<TextLayoutResult> {
        val step = compose.activity.getString(R.string.chart_previous_point)
        val charts = SemanticsMatcher("a chart to scrub") { node ->
            node.config.getOrNull(SemanticsActions.CustomActions).orEmpty()
                .any { it.label == step }
        }
        val nodes = compose.onAllNodes(charts, useUnmergedTree = true)
        compose.runOnUiThread {
            nodes.fetchSemanticsNodes(atLeastOneRootRequired = false).forEach { node ->
                node.config[SemanticsActions.CustomActions].first { it.label == step }.action()
            }
        }
        compose.settle(steps = 2)
        val measurer = TextMeasurer(
            createFontFamilyResolver(compose.activity),
            Density(compose.activity),
            LayoutDirection.Rtl,
        )
        return nodes.fetchSemanticsNodes(atLeastOneRootRequired = false)
            .mapNotNull { it.config.getOrNull(SemanticsProperties.StateDescription) }
            .map { measurer.measure(it) }
    }

    companion object {
        private const val LOAD_STEPS = 40

        /** Fewer would be a page that has not come up. */
        private const val FEWEST_TEXTS = 8

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0} {1}")
        fun pages(): List<Array<Any>> =
            listOf("EG", "AE").flatMap { region -> Page.entries.map { arrayOf(region, it) } }
    }
}
