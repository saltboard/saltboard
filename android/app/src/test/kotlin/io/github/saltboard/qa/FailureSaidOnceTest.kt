// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import io.github.saltboard.R
import io.github.saltboard.navigation.SaltboardRoot
import io.github.saltboard.navigation.TopLevelDestination
import io.github.saltboard.testing.LocaleRule
import io.github.saltboard.testing.settle
import io.github.saltboard.testing.settleUntil
import io.github.saltboard.testing.shows
import io.github.saltboard.testing.showsLoading
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A pull that failed is said once on every screen that can be pulled: a rotation does not say it
 * again, and the next pull that fails does (#406).
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "en-rUS-w411dp-h914dp-mdpi",
)
class FailureSaidOnceTest(private val screen: String) {
    @get:Rule
    val locales = LocaleRule()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val message by lazy { compose.activity.getString(R.string.error_refresh_failed) }

    @Test
    fun aRotationDoesNotRepeatIt() {
        val app = SyntheticApp(compose.activity, QaDataSet.RunWithLaps, QaState.RefreshFailed)
        val tab = TABS[screen]
        app.applySettings(QaStart(tab ?: TopLevelDestination.Today))
        val route = ScreenshotRenderTest.launchRoute(QaScreen.parse(screen), app.account)
        compose.mainClock.autoAdvance = false
        show(app, route)
        compose.settleUntil(SETTLE_STEPS, "$screen, loaded") {
            compose.shows("Data from Garmin", substring = true) && !compose.showsLoading()
        }
        compose.settle(SETTLE_STEPS)
        pullAndRead()

        compose.activityRule.scenario.recreate()
        // The back stack is restored, so the route is not opened a second time.
        show(app, null)
        repeat(SETTLE_STEPS) {
            compose.settle(1)
            assertFalse("$screen says it again", compose.shows(message))
        }
        pullAndRead()
    }

    private fun pullAndRead() {
        compose.onRoot().performTouchInput { swipeDown(startY = height * PULL_FROM) }
        compose.settleUntil(1, "$screen: $message") { compose.shows(message) }
    }

    private fun show(app: SyntheticApp, route: Any?) = compose.runOnUiThread {
        compose.activity.setContent { SaltboardRoot(app.container, route) }
    }

    companion object {
        private const val SETTLE_STEPS = 20

        /** Below the top bar, as a share of the window's height. */
        private const val PULL_FROM = 0.3f

        private val TABS = mapOf(
            "today" to TopLevelDestination.Today,
            "week" to TopLevelDestination.Trends,
            "activities" to TopLevelDestination.Activities,
            "me" to TopLevelDestination.Me,
        )

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun screens(): List<Array<Any>> =
            (TABS.keys + listOf("metric-heart-rate", "activity-detail")).map { arrayOf<Any>(it) }
    }
}
