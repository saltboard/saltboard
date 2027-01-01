// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import io.github.saltboard.R
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.data.model.AppTheme
import io.github.saltboard.data.model.ColorStyle
import io.github.saltboard.data.model.TodayArrangement
import io.github.saltboard.feature.activities.ActivityFilter
import io.github.saltboard.feature.activities.ActivityFilterMemory
import io.github.saltboard.feature.settings.SettingsQuestion
import io.github.saltboard.feature.trends.TrendsPeriod
import io.github.saltboard.qa.QaStart
import io.github.saltboard.qa.SyntheticApp
import io.github.saltboard.testing.FakeAppLanguage
import io.github.saltboard.testing.LocaleRule
import io.github.saltboard.testing.settle
import io.github.saltboard.testing.settleUntil
import io.github.saltboard.testing.shows
import java.io.File
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * "Reset to defaults" in the whole app: Today opens with the defaults and nothing behind it, the
 * tabs start anew, and the message shows once, also when the language or the window changes. The
 * tabs start anew after a sign-out, too.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "en-rUS-w411dp-h891dp-mdpi",
)
class ResetAppTest {
    @get:Rule
    val locales = LocaleRule()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @After
    fun forgetTheFilter() = ActivityFilterMemory.clear()

    @Test
    fun todayOpensWithTheDefaultsAndNothingBehindIt() {
        val app = open(
            "color_style=vivid,use_translucent_bars=off,show_weight=off,today_hidden=sleep," +
                "clock_format=24h,units=metric",
        )
        val sports = ActivityFilter(types = setOf("running"))
        ActivityFilterMemory.last = sports
        openSettings()
        reset()
        waitForMessage()

        tab(R.string.nav_today).assertIsSelected()
        assertFalse("still in the settings", compose.shows(text(R.string.settings_reset)))
        assertEquals(ActivityFilter(), ActivityFilterMemory.last)
        with(app.container.preferences) {
            runBlocking {
                assertEquals(ColorStyle.Calm, colorStyle.first())
                assertTrue(useTranslucentBars.first())
                assertTrue(showWeight.first())
                assertEquals(TodayArrangement.Default, todayArrangement.first())
            }
        }
        back()
        assertTrue("back leads out of the app", compose.activity.isFinishing)
    }

    /** Trends was left on an older month; its tab must not come back with it. */
    @Test
    fun aTabThatWasLeftStartsAnew() {
        openAnOlderMonth()
        openSettings()
        reset()
        waitForMessage()
        assertTrendsStartsAnew()
    }

    @Test
    fun theTabsStartAnewAfterASignOut() {
        val app = openAnOlderMonth()
        openSettings()
        runBlocking { app.container.session.signOut() }
        waitFor(R.string.login_sign_in)
        compose.onNode(hasSetTextAction()).performTextInput("synthetic")
        compose.onNode(hasText(text(R.string.login_sign_in)) and hasClickAction())
            .performSemanticsAction(SemanticsActions.OnClick)
        compose.settleUntil(STEPS, "Today") { compose.shows(text(R.string.nav_trends)) }
        assertTrendsStartsAnew()
    }

    private fun openAnOlderMonth(): SyntheticApp {
        val app = open("", QaStart(TrendsPeriod.Month))
        waitFor(R.string.period_this_month)
        compose.onNode(hasClickAction() and hasContentDescription("Previous ", substring = true))
            .performClick()
        compose.settleUntil(STEPS, "an older month") {
            !compose.shows(text(R.string.period_this_month))
        }
        return app
    }

    private fun assertTrendsStartsAnew() {
        tab(R.string.nav_trends).performClick()
        waitFor(R.string.period_this_week)
    }

    @Test
    fun theMessageComesOnceAlsoWithARotation() {
        val app = open("")
        openSettings()
        reset()
        waitForMessage()
        recreate(app, "+w891dp-h411dp-land")
        waitForMessage()
        assertNoMessageAfterIt(app)
    }

    /**
     * The app was set to English on a Polish phone: until the activity is created again its texts
     * are English, so the message waits and comes in Polish.
     */
    @Test
    fun theMessageWaitsForTheNewLanguage() {
        val app = open("", phone = Locale.forLanguageTag("pl-PL"))
        val language = app.container.appLanguage as FakeAppLanguage
        language.chosen = "en"
        AppLocale.load(language)
        openSettings()
        reset()
        compose.settleUntil(STEPS, "Today") {
            !compose.shows(text(R.string.settings_reset)) && compose.shows(text(R.string.nav_today))
        }
        compose.settle(STEPS)
        assertEquals(listOf<String?>(null), language.sets)
        assertFalse("in English", compose.shows(text(R.string.settings_reset_done)))

        recreate(app, "+pl-rPL")
        AppLocale.load(language)
        assertEquals("pl", AppLocale.current().language)
        waitForMessage()
        assertNoMessageAfterIt(app)
    }

    /**
     * A dark app in English on a light Polish phone: the theme and the language go one after the
     * other, and each creates the activity again. The message comes once, after both.
     */
    @Test
    @Config(qualifiers = "+night")
    fun theMessageOutlivesTheChangeOfThemeAndLanguage() {
        val app = open("theme=dark", phone = Locale.forLanguageTag("pl-PL"))
        val language = app.container.appLanguage as FakeAppLanguage
        language.chosen = "en"
        AppLocale.load(language)
        openSettings()
        reset()
        compose.settleUntil(STEPS, "Today") {
            !compose.shows(text(R.string.settings_reset)) && compose.shows(text(R.string.nav_today))
        }
        assertEquals(AppTheme.System, runBlocking { app.container.preferences.theme.first() })

        recreate(app, "+notnight")
        compose.settle(STEPS)
        assertFalse("in English", compose.shows(text(R.string.settings_reset_done)))

        recreate(app, "+pl-rPL")
        AppLocale.load(language)
        waitForMessage()
        assertNoMessageAfterIt(app)
    }

    /** A file that cannot be deleted: nothing says "done", and the next try finishes. */
    @Test
    fun aFailedStepSaysSoAndCanBeRepeated() {
        open("")
        // Only now: a start without the picture deletes what an earlier one left there.
        openSettings()
        val left = fileThatStays()
        reset()
        waitFor(R.string.settings_not_complete)
        assertFalse(compose.shows(text(R.string.settings_reset_done)))
        assertTrue("the row for another try", compose.shows(text(R.string.settings_reset)))

        left.delete()
        reset()
        waitForMessage()
        tab(R.string.nav_today).assertIsSelected()
    }

    /** Whoever has left the settings by the end of a failed reset reads it on Today, once. */
    @Test
    fun aFailedResetIsSaidOnTodayToo() {
        val app = open("", QaStart())
        compose.settleUntil(STEPS, "Today") { compose.shows(text(R.string.nav_me)) }
        compose.settle(STEPS)
        fileThatStays()
        app.container.reset.resetToDefaults()
        waitFor(R.string.settings_not_complete)
        tab(R.string.nav_today).assertIsSelected()
        openSettings()
        compose.settle(2 * STEPS)
        assertFalse("again", compose.shows(text(R.string.settings_not_complete)))
    }

    private fun fileThatStays() =
        File(compose.activity.filesDir, "profile-picture/left.png").apply {
            parentFile?.mkdirs()
            writeText("synthetic")
        }

    private fun assertNoMessageAfterIt(app: SyntheticApp) {
        compose.settleUntil(STEPS, "the end of the message") {
            !compose.shows(text(R.string.settings_reset_done))
        }
        recreate(app, "+port")
        compose.settle(2 * STEPS)
        assertFalse("again", compose.shows(text(R.string.settings_reset_done)))
    }

    private fun open(
        settings: String,
        start: QaStart = QaStart(TopLevelDestination.Me),
        phone: Locale = Locale.US,
    ): SyntheticApp {
        val app = SyntheticApp(compose.activity, phone = phone)
        app.applySettings(start, settings)
        compose.mainClock.autoAdvance = false
        show(app)
        return app
    }

    /** As `MainActivity` does, so it can be done again after a recreation. */
    private fun show(app: SyntheticApp) = compose.runOnUiThread {
        compose.activity.setContent { SaltboardRoot(app.container) }
    }

    private fun recreate(app: SyntheticApp, qualifiers: String) {
        RuntimeEnvironment.setQualifiers(qualifiers)
        compose.activityRule.scenario.recreate()
        show(app)
    }

    /** From the tab on screen over Me, as a person goes. */
    private fun openSettings() {
        compose.settleUntil(STEPS, "the tabs") { compose.shows(text(R.string.nav_me)) }
        tab(R.string.nav_me).performClick()
        val gear = hasContentDescription(text(R.string.settings_title)) and hasClickAction()
        compose.settleUntil(STEPS, "Me") {
            compose.onAllNodes(gear).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(gear).performClick()
        waitFor(R.string.settings_reset)
    }

    /** The row, which is one button, and the button of the dialog. */
    private fun reset() {
        compose.onNodeWithTag(SettingsQuestion.Reset.opensTag)
            .performSemanticsAction(SemanticsActions.OnClick)
        waitFor(R.string.settings_reset_title)
        val confirm = hasText(text(R.string.settings_reset_confirm)) and hasClickAction()
        compose.onNode(confirm).performClick()
    }

    private fun back() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.settle(STEPS)
    }

    private fun waitForMessage() = waitFor(R.string.settings_reset_done)

    private fun waitFor(string: Int) =
        compose.settleUntil(STEPS, text(string)) { compose.shows(text(string)) }

    private fun tab(label: Int) = compose.onNode(
        SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab) and hasText(text(label)),
    )

    private fun text(string: Int): String = compose.activity.getString(string)

    private companion object {
        const val STEPS = 20
    }
}
