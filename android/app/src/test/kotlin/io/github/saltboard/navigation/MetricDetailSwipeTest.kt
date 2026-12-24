// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteractionCollection
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.metric.HISTORY_YEARS
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.FormatSymbols
import io.github.saltboard.qa.QaAppSettings
import io.github.saltboard.qa.QaContainer
import io.github.saltboard.qa.QaDataSet
import io.github.saltboard.qa.QaState
import io.github.saltboard.qa.SyntheticAccount
import io.github.saltboard.qa.SyntheticGarminRepository
import io.github.saltboard.testing.settle
import io.github.saltboard.testing.settleUntil
import java.nio.file.Files
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Every metric detail screen (#142), as the app draws it with a synthetic account (the QA
 * screenshots job's way): a swipe changes the day and the arrows keep working; a drag on a chart
 * scrubs it and never changes the day; the range buttons still select with a tap, and a swipe that
 * starts on them changes the day. The window is tall, so the whole page is on screen.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "en-rUS-ldltr-w411dp-h1800dp-notnight-xxhdpi",
)
class MetricDetailSwipeTest(private val metric: DetailMetric) {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun open() {
        val account =
            LocalDateTime.now().withHour(12).let {
                SyntheticAccount(QaDataSet.TypicalDay, it, ZoneId.systemDefault())
            }
        val container = QaContainer(
            compose.activity,
            SyntheticGarminRepository(account, QaState.Loaded),
            Locale.US,
            signedIn = true,
            dir = Files.createTempDirectory("metric-swipe-prefs").toFile(),
        )
        runBlocking {
            container.applySettings(QaAppSettings.parse(""), TopLevelDestination.Today.name)
        }
        AppLocale.load(container.appLanguage)
        FormatSymbols.load(compose.activity.resources)
        compose.mainClock.autoAdvance = false
        val route = MetricDetailRoute(metric.name, "${account.today}", metric.defaultRange.name)
        compose.setContent { SaltboardRoot(container, launchRoute = route) }
        // Its charts are the last to arrive: with data, they can be scrubbed.
        compose.settleUntil(LOAD_STEPS, "$metric: ${chartsToScrub(metric)} charts with data") {
            charts().fetchSemanticsNodes().size == chartsToScrub(metric)
        }
    }

    /** Every chart with points to scrub. */
    private fun charts(): SemanticsNodeInteractionCollection {
        val nextPoint = compose.activity.getString(R.string.chart_next_point)
        return compose.onAllNodes(
            SemanticsMatcher("a chart to scrub") { node ->
                node.config.getOrNull(SemanticsActions.CustomActions).orEmpty()
                    .any { it.label == nextPoint }
            },
            useUnmergedTree = true,
        )
    }

    /** The top bar's subtitle starts with [word] ("Today · 17 Dec", "Yesterday · 16 Dec"). */
    private fun showsDay(word: Int): Boolean = compose
        .onAllNodesWithContentDescription(
            "${compose.activity.getString(word)} · ",
            substring = true,
        )
        .fetchSemanticsNodes()
        .isNotEmpty()

    private fun assertDay(word: Int, case: String) = assertTrue("$metric: $case", showsDay(word))

    /** Lets a gesture play out and waits for the day it leads to. */
    private fun settleOnDay(word: Int, case: String) =
        compose.settleUntil(GESTURE_STEPS, "$metric: $case") { showsDay(word) }

    /** 60 % of the window's width, px: a swipe that pages. */
    private fun swipeDistance(): Float = compose.onRoot().fetchSemanticsNode().size.width * 0.6f

    /** Taps the top bar action labelled [label]. */
    private fun tap(label: Int) {
        // "Previous day, Tuesday 16 December": found by the words before the date.
        val words = compose.activity.getString(label, "").trimEnd(',', ' ')
        compose.onAllNodesWithContentDescription(words, substring = true)[0].performClick()
    }

    /** A swipe from [from] that moves the finger right by [distance] px. */
    private fun TouchInjectionScope.swipeRight(from: Offset, distance: Float) {
        down(from)
        repeat(SWIPE_FRAMES) { moveBy(Offset(distance / SWIPE_FRAMES, 0f)) }
        up()
    }

    @Test
    fun aSwipeChangesTheDayAndTheArrowsKeepWorking() {
        open()
        assertDay(R.string.period_today, "opens on today")
        // Older days are on the left (on the right in RTL): the finger moves right, from the
        // attribution line under the top bar, away from the charts.
        val distance = swipeDistance()
        val source = compose.activity.getString(R.string.source_garmin)
        compose.onAllNodesWithText(source, substring = true)[0].performTouchInput {
            swipeRight(Offset(0f, centerY), distance)
        }
        settleOnDay(R.string.period_yesterday, "a swipe shows the day before")

        tap(R.string.period_next_day)
        settleOnDay(R.string.period_today, "the next-day arrow goes back to today")
        tap(R.string.period_previous_day)
        settleOnDay(R.string.period_yesterday, "the previous-day arrow goes back again")
    }

    @Test
    fun chartScrubbingAndTheRangeButtonsKeepTheirGestures() {
        open()
        // Every chart with points to scrub: a drag across it moves its marker, not the day.
        repeat(chartsToScrub(metric)) { i ->
            charts()[i].performTouchInput {
                down(Offset(width * 0.2f, centerY))
                repeat(SWIPE_FRAMES) { moveBy(Offset(width * 0.6f / SWIPE_FRAMES, 0f)) }
                up()
            }
            compose.settle(GESTURE_STEPS)
            assertDay(R.string.period_today, "scrubbing chart $i keeps the day")
        }

        // The range buttons: a tap selects one and keeps the day.
        val labels = rangeLabels()
        val ranges = SemanticsMatcher("a range button") { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
                .any { it in labels }
        }
        val other = compose.onAllNodes(
            ranges.and(SemanticsMatcher.expectValue(SemanticsProperties.Selected, false)),
        )
        val label = other.fetchSemanticsNodes().first()
            .config[SemanticsProperties.ContentDescription].first()
        other[0].performClick()
        compose.settleUntil(GESTURE_STEPS, "$metric: only the tapped range is selected") {
            val selected = compose.onAllNodes(
                ranges.and(SemanticsMatcher.expectValue(SemanticsProperties.Selected, true)),
            ).fetchSemanticsNodes()
            listOf(label) ==
                selected.map { it.config[SemanticsProperties.ContentDescription].first() }
        }
        assertDay(R.string.period_today, "a tap on a range keeps the day")

        // A swipe that starts on the range buttons changes the day.
        val distance = swipeDistance()
        compose.onAllNodes(ranges)[0].performTouchInput {
            swipeRight(Offset(centerX, centerY), distance)
        }
        settleOnDay(R.string.period_yesterday, "a swipe on the range buttons shows the day before")
    }

    /** The TalkBack names of every range button ("Last 30 days"...). */
    private fun rangeLabels(): Set<String> = listOf(
        R.string.metric_range_7d_long to 7,
        R.string.metric_range_30d_long to 30,
        R.string.metric_range_90d_long to 90,
        R.string.metric_range_1y_long to null,
        R.string.metric_range_all_long to HISTORY_YEARS,
    ).map { (id, number) ->
        number?.let { compose.activity.getString(id, Format.integer(it)) }
            ?: compose.activity.getString(id)
    }.toSet()

    companion object {
        private const val LOAD_STEPS = 60
        private const val GESTURE_STEPS = 30
        private const val SWIPE_FRAMES = 10

        /** The metrics with a chart of the day to scrub, above the history chart every one has. */
        private val DAY_CHARTS =
            setOf(DetailMetric.HeartRate, DetailMetric.BodyBattery, DetailMetric.Sleep)

        private fun chartsToScrub(metric: DetailMetric): Int = if (metric in DAY_CHARTS) 2 else 1

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun metrics(): List<Array<Any>> = DetailMetric.entries.map { arrayOf<Any>(it) }
    }
}
