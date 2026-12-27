// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import io.github.saltboard.R
import io.github.saltboard.feature.trends.TrendsPeriod
import io.github.saltboard.qa.QaStart
import io.github.saltboard.qa.QaState
import io.github.saltboard.qa.SyntheticApp
import io.github.saltboard.testing.LocaleRule
import io.github.saltboard.testing.settleUntil
import io.github.saltboard.testing.shows
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * What shows that Trends is refreshing: the indicator of pull-to-refresh for what the user asked
 * for, the wavy bar for what the app does by itself, never both. After a cold start the refresh
 * never ends ([QaState.ColdStart]).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "en-rUS-w411dp-h891dp-xhdpi",
)
class TrendsPullTest {
    @get:Rule
    val locales = LocaleRule()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val signs by lazy { RefreshSigns(compose) }

    @Test
    fun anAutomaticRefreshShowsTheBar() {
        open(QaState.ColdStart)
        signs.waitFor(RefreshSign.Bar)
    }

    @Test
    fun aPullShowsItsIndicatorInPlaceOfTheBar() {
        open(QaState.ColdStart)
        signs.waitFor(RefreshSign.Bar)
        signs.pull()
        signs.waitFor(RefreshSign.Pull)
    }

    @Test
    fun aPullThatHasEndedShowsNeither() {
        open(QaState.Loaded)
        signs.waitFor()
        signs.pull()
        signs.waitFor()
    }

    /** As a rotation does: the pull still runs, so it still shows as one. */
    @Test
    fun aRecreatedScreenKeepsThePull() {
        val app = open(QaState.ColdStart)
        signs.waitFor(RefreshSign.Bar)
        signs.pull()
        signs.waitFor(RefreshSign.Pull)
        compose.activityRule.scenario.recreate()
        show(app)
        signs.waitFor(RefreshSign.Pull)
    }

    /** The user pulled the week; the month refreshes by itself. */
    @Test
    fun aChangeOfTheLengthLeavesThePullBehind() {
        open(QaState.ColdStart)
        signs.waitFor(RefreshSign.Bar)
        signs.pull()
        signs.waitFor(RefreshSign.Pull)
        val month = compose.activity.getString(R.string.trends_length_month)
        compose.onNode(
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton) and
                hasText(month),
        ).performClick()
        signs.waitFor(RefreshSign.Bar)
    }

    private fun open(state: QaState): SyntheticApp {
        val app = SyntheticApp(compose.activity, state = state)
        app.applySettings(QaStart(TrendsPeriod.Week))
        compose.mainClock.autoAdvance = false
        show(app)
        val title = compose.activity.getString(R.string.period_this_week)
        compose.settleUntil(SETTLE_STEPS, title) { compose.shows(title) }
        return app
    }

    private fun show(app: SyntheticApp) = compose.runOnUiThread {
        compose.activity.setContent { SaltboardRoot(app.container) }
    }

    private companion object {
        const val SETTLE_STEPS = 20
    }
}
