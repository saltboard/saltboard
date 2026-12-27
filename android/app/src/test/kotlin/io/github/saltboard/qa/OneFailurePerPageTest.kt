// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.ui.titleRes
import io.github.saltboard.navigation.JoinedRoute
import io.github.saltboard.navigation.MetricDetailRoute
import io.github.saltboard.navigation.SaltboardRoot
import io.github.saltboard.testing.LocaleRule
import io.github.saltboard.testing.settle
import io.github.saltboard.testing.settleUntil
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A failure on a page that is opened from a card is said once and offers one Retry: on the metric
 * details that ask for their day (the Day card, or the sample of the fitness age) and on joined
 * sessions. The window holds the whole page, drawn as the QA job draws it; the pages next to the
 * shown one do not count.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "en-rUS-w411dp-h2400dp-mdpi",
)
class OneFailurePerPageTest(private val page: String) {
    @get:Rule
    val locales = LocaleRule()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val metric = DetailMetric.entries.firstOrNull { it.name == page }

    private fun string(id: Int, vararg args: Any) = compose.activity.getString(id, *args)

    /**
     * Nothing is there: one card in place of the Day card speaks for the history too, whose places
     * say only that they are not loaded.
     */
    @Test
    fun aFirstLoadThatFails() {
        val metric = metric ?: return
        val failure = if (metric == DetailMetric.FitnessAge) {
            string(R.string.fitness_partial)
        } else {
            string(R.string.card_failed, string(metric.titleRes()))
        }
        open(QaState.Failed)
        waitForOnly(failure)
        // The hero and the chart; what was not answered is not called empty.
        assertEquals(page, 2, texts().count { it == string(R.string.reason_not_loaded) })
    }

    @Test
    fun aPullThatFails() = assertFailedPull(QaState.RefreshFailed, R.string.error_refresh_failed)

    @Test
    fun aPullThatMeetsARateLimit() =
        assertFailedPull(QaState.RefreshRateLimited, R.string.error_rate_limited)

    /** Everything stays on the page, and the snackbar says that it is not new. */
    private fun assertFailedPull(state: QaState, message: Int) {
        open(state)
        val before = loadedTexts()
        refreshShownPage(compose)
        waitForOnly(string(message))
        assertEquals("gone from the page", emptySet<String>(), before - texts().toSet())
    }

    /** The texts of the page once it has loaded. */
    private fun loadedTexts(): Set<String> {
        val loaded = when (metric) {
            null -> string(R.string.joined_whole)

            // The synthetic nights have no HRV readings to draw.
            DetailMetric.FitnessAge, DetailMetric.Hrv -> string(R.string.metric_history_title)

            else -> string(R.string.metric_day_title)
        }
        compose.settleUntil(SETTLE_STEPS, "$page: $loaded") { loaded in texts() }
        compose.settle(SETTLE_STEPS)
        return texts().toSet()
    }

    /** Waits until [failure] is the one failure on the page, with the one Retry. */
    private fun waitForOnly(failure: String) {
        val wanted = listOf(failure, string(R.string.action_retry))
        compose.settleUntil(SETTLE_STEPS, "$page: $wanted") { failures() == wanted }
        // Nothing more is said later.
        compose.settle(SETTLE_STEPS)
        assertEquals(page, wanted, failures())
    }

    /** What the page on screen says about failures, with every Retry, from the top. */
    private fun failures(): List<String> {
        val words = listOfNotNull(
            string(R.string.action_retry),
            string(R.string.error_refresh_failed),
            string(R.string.error_rate_limited),
            string(R.string.metric_partial),
            string(R.string.fitness_partial),
            metric?.let { string(R.string.card_failed, string(it.titleRes())) },
        )
        return texts().filter { it in words }
    }

    /** The drawn texts of the page on screen. */
    private fun texts(): List<String> {
        val window = compose.onRoot().fetchSemanticsNode().boundsInRoot
        return compose.onAllNodes(SemanticsMatcher("any node") { true }, useUnmergedTree = true)
            .fetchSemanticsNodes()
            .filter { !it.boundsInRoot.intersect(window).isEmpty }
            .flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }
            .map { it.text }
    }

    private fun open(state: QaState) {
        val app = SyntheticApp(compose.activity, QaDataSet.TwoWakesurfSessions, state)
        app.applySettings()
        val route = metric?.let {
            MetricDetailRoute(it.name, "${app.account.today}", it.defaultRange.name)
        } ?: joined(app)
        compose.mainClock.autoAdvance = false
        compose.setContent { SaltboardRoot(app.container, launchRoute = route) }
    }

    /** The two sessions of the day as one. */
    private fun joined(app: SyntheticApp): JoinedRoute {
        val ids = app.account.activities.take(2).map { it.id }
        runBlocking { app.container.outings.edit { it.join(ids.reversed()) } }
        return JoinedRoute(ids.first())
    }

    companion object {
        private const val SETTLE_STEPS = 20

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun pages(): List<Array<Any>> = listOf(
            DetailMetric.HeartRate,
            DetailMetric.Hrv,
            DetailMetric.BodyBattery,
            DetailMetric.Stress,
            DetailMetric.Sleep,
            DetailMetric.FitnessAge,
        ).map { arrayOf<Any>(it.name) } + listOf(arrayOf<Any>("Joined"))
    }
}
