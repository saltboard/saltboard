// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import io.github.saltboard.R
import io.github.saltboard.navigation.SaltboardRoot
import io.github.saltboard.testing.LocaleRule
import io.github.saltboard.testing.settleUntil
import io.github.saltboard.testing.shows
import io.github.saltboard.testing.showsLoading
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Every data screen shows the attribution line under its title in every state the QA job renders
 * (#191): loading, failed, offline, rate limited, old data and an empty account. The whole app is
 * drawn as the job draws it ([SaltboardRoot] over a [QaContainer]), first in the state, then
 * loaded; the line is there once (one TalkBack node) and keeps its height, and on the screens whose
 * title does not depend on the data also its place, so nothing jumps when the data arrives. Native
 * text layout at the QA density, as the job renders: the line's real width and wrapping count. That
 * a late device model keeps the line's height is `GarminSourceLabelTest`'s job.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "en-rUS-w411dp-h914dp-xxhdpi",
)
class AttributionStatesRenderTest(
    private val screen: String,
    private val dataSet: String,
    private val state: String,
) {
    @get:Rule
    val locales = LocaleRule()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun theAttributionStaysUnderTheTitle() {
        val shown = render(QaDataSet.parse(dataSet), QaState.parse(state))
        val loaded = render(QaDataSet.TypicalDay, QaState.Loaded)

        assertNear("height", loaded.height, shown.height)
        // The date and place of the loaded activity can take a line more under its name.
        if (screen == ACTIVITY_DETAIL) return
        assertNear("top", loaded.top, shown.top)
        val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
        assertTrue("not under the title: ${shown.top} px", shown.top < root.height / 2)
    }

    private var content by mutableStateOf<Pair<QaContainer, Any?>?>(null)

    /** Draws [screen] in [set] and [qaState] and returns the bounds of its attribution line. */
    private fun render(set: QaDataSet, qaState: QaState): Rect {
        val qaScreen = QaScreen.parse(screen)
        val app = SyntheticApp(compose.activity, set, qaState)
        app.applySettings(ScreenshotRenderTest.start(qaScreen))
        val route = ScreenshotRenderTest.launchRoute(qaScreen, app.account)
        if (content == null) {
            content = app.container to route
            compose.mainClock.autoAdvance = false
            compose.setContent {
                content?.let { (shownContainer, shownRoute) ->
                    // A new container is a new app: its own navigation and ViewModels.
                    key(shownContainer) { SaltboardRoot(shownContainer, shownRoute) }
                }
            }
        } else {
            content = app.container to route
        }
        val content = contentOf(app.account, qaState)
        compose.settleUntil(SETTLE_STEPS, "$screen/${set.key}/${qaState.key} with \"$content\"") {
            compose.shows(content, substring = true) &&
                (qaState == QaState.Loading || !compose.showsLoading())
        }
        return attribution()
    }

    /** A text [screen] shows once [account]'s data is there, or once [qaState] is. */
    private fun contentOf(account: SyntheticAccount, qaState: QaState): String {
        val strings = compose.activity
        return when {
            // The requests never answer: the attribution line is all there is to wait for.
            qaState == QaState.Loading -> strings.getString(R.string.source_garmin)

            qaState == QaState.Failed || qaState == QaState.RateLimited ->
                strings.getString(R.string.action_retry)

            account.dataSet == QaDataSet.EmptyAccount -> when (screen) {
                "activities" -> strings.getString(R.string.activities_empty)
                "metric-sleep" -> strings.getString(R.string.metric_gap_not_synced)
                "me" -> strings.getString(R.string.me_learning_title)
                else -> strings.getString(R.string.hint_welcome_title)
            }

            else -> loadedText(account)
        }
    }

    /** A text of [account]'s data on [screen]. */
    private fun loadedText(account: SyntheticAccount): String {
        val strings = compose.activity
        return when (screen) {
            "today", "week", "month" -> strings.getString(R.string.today_steps_title)
            "activities" -> checkNotNull(account.activities.first().name)
            "me" -> strings.getString(R.string.today_vitals_rhr)
            ACTIVITY_DETAIL -> strings.getString(R.string.act_stat_avg_pace)
            else -> "Bedtime " // The night's line, metric_bed_wake.
        }
    }

    /** The one attribution line on screen: one merged (TalkBack) node; its text's own bounds. */
    private fun attribution(): Rect {
        val generic = compose.activity.getString(R.string.source_garmin)
        val connect = compose.activity.getString(R.string.source_garmin_connect)
        val matcher = hasText(generic, substring = true) or hasText(connect)
        val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
        fun onScreen(r: Rect) = r.left >= 0f && r.right <= root.right && r.bottom > 0f &&
            r.top < root.bottom
        val merged = compose.onAllNodes(matcher).fetchSemanticsNodes()
            .filter { onScreen(it.boundsInRoot) }
        assertEquals("attribution nodes on $screen/$dataSet/$state", 1, merged.size)
        return compose.onAllNodes(matcher, useUnmergedTree = true).fetchSemanticsNodes()
            .map { it.boundsInRoot }
            .filter(::onScreen)
            .minBy { it.height }
    }

    /** Equal to a pixel: both sides are rounded to whole pixels on their own. */
    private fun assertNear(what: String, expected: Float, actual: Float) {
        assertTrue(
            "$screen/$dataSet/$state $what: loaded $expected px, here $actual px",
            abs(expected - actual) <= 1f,
        )
    }

    companion object {
        private const val ACTIVITY_DETAIL = "activity-detail"
        private const val SETTLE_STEPS = 40

        private val SCREENS =
            listOf("today", "week", "month", "activities", "me", ACTIVITY_DETAIL, "metric-sleep")
        private val STATES = listOf(
            QaState.Loading,
            QaState.Failed,
            QaState.Offline,
            QaState.RateLimited,
            QaState.Old,
        )

        /** Every data screen in every state, and empty (no activity to open on the detail). */
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}_{1}_{2}")
        fun cases(): List<Array<Any>> = SCREENS.flatMap { screen ->
            val states = STATES.map { arrayOf<Any>(screen, QaDataSet.TypicalDay.key, it.key) }
            val empty = arrayOf<Any>(screen, QaDataSet.EmptyAccount.key, QaState.Loaded.key)
            if (screen == ACTIVITY_DETAIL) states else states + listOf(empty)
        }
    }
}
