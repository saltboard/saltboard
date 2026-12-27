// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import io.github.saltboard.R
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
 * What shows that Activities is refreshing after a pull, as on Trends ([TrendsPullTest]). In
 * [QaState.ColdStart] the refresh never ends.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "en-rUS-w411dp-h891dp-xhdpi",
)
class ActivitiesPullTest {
    @get:Rule
    val locales = LocaleRule()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val signs by lazy { RefreshSigns(compose) }

    @Test
    fun aPullThatHasEndedShowsNothing() {
        open(QaState.Loaded)
        signs.waitFor()
        signs.pull()
        signs.waitFor()
    }

    /** As a rotation does: the pull still runs, so it still shows as one. */
    @Test
    fun aRecreatedScreenKeepsThePull() {
        val app = open(QaState.ColdStart)
        signs.waitFor()
        signs.pull()
        signs.waitFor(RefreshSign.Pull)
        compose.activityRule.scenario.recreate()
        show(app)
        signs.waitFor(RefreshSign.Pull)
    }

    private fun open(state: QaState): SyntheticApp {
        val app = SyntheticApp(compose.activity, state = state)
        app.applySettings(QaStart(TopLevelDestination.Activities))
        compose.mainClock.autoAdvance = false
        show(app)
        val title = compose.activity.getString(R.string.activities_newest_first)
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
