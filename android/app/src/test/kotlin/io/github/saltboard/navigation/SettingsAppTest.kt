// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import io.github.saltboard.R
import io.github.saltboard.core.ui.Format
import io.github.saltboard.data.auth.AccountNumber
import io.github.saltboard.data.auth.AuthState
import io.github.saltboard.data.repository.SetAsideSessions
import io.github.saltboard.feature.settings.SettingsQuestion
import io.github.saltboard.qa.QaStart
import io.github.saltboard.qa.SyntheticApp
import io.github.saltboard.testing.HAS_LAYOUT
import io.github.saltboard.testing.LocaleRule
import io.github.saltboard.testing.settle
import io.github.saltboard.testing.settleUntil
import io.github.saltboard.testing.shows
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The settings in the whole app: the order of the groups and their rows, and the questions before
 * something is removed. An answer acts once, "Cancel" changes nothing, and an open question is
 * still there when the activity is created again.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "en-rUS-w411dp-h914dp-port-mdpi",
)
class SettingsAppTest {
    @get:Rule
    val locales = LocaleRule()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun theGroupsAndRowsStandInTheirOrder() {
        val app = open()
        runBlocking { app.container.developerOptions.setEnabled(true) }
        compose.settleUntil(STEPS, "the developer options") {
            compose.shows(text(R.string.dev_options_title))
        }
        val updates = app.container.updates.updateCheckAvailable
        val order = ORDER.filter { updates || it != R.string.settings_section_updates }.map(::text)
        val shown = compose.onAllNodes(HAS_LAYOUT, useUnmergedTree = true).fetchSemanticsNodes()
            .sortedBy { it.positionInRoot.y }
            .flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }
            .map { it.text }
        assertEquals(order, shown.filter { it in order })
    }

    @Test
    fun cancellingANewKeyChangesNothing() {
        val app = open()
        ask(SettingsQuestion.ReplaceKey)
        answer(R.string.action_cancel)
        assertFalse("closed", compose.shows(text(R.string.settings_replace_key_title)))
        assertEquals(AuthState.SignedIn, app.container.session.authState.value)
        assertEquals("still here", true, compose.shows(text(R.string.settings_replace_key)))
    }

    @Test
    fun aNewKeyLeadsToSignInAfterARecreation() {
        val app = open()
        ask(SettingsQuestion.ReplaceKey)
        RuntimeEnvironment.setQualifiers("+w914dp-h411dp-land")
        compose.activityRule.scenario.recreate()
        show(app)
        waitFor(R.string.settings_replace_key_title)
        answer(R.string.settings_replace_key)
        waitFor(R.string.login_sign_in)
        assertEquals(AuthState.SignedOut, app.container.session.authState.value)
    }

    /** They wait on Login, with the way to remove them, and are gone after it. */
    @Test
    fun joinedSessionsOutliveANewKeyUntilTheyAreRemoved() {
        val app = open()
        val outings = app.container.outings
        runBlocking {
            outings.edit { it.join(listOf(11, 12)) }
            outings.accountReport()(AccountNumber(1))
        }
        ask(SettingsQuestion.ReplaceKey)
        val days = Format.integer(SetAsideSessions.DAYS)
        val comeBack = compose.activity.getString(R.string.settings_replace_key_joined, days)
        compose.settleUntil(STEPS, comeBack) { compose.shows(comeBack) }
        answer(R.string.settings_replace_key)
        waitFor(R.string.login_joined_remove)

        compose.onNodeWithText(text(R.string.login_joined_remove))
            .performSemanticsAction(SemanticsActions.OnClick)
        waitFor(R.string.login_joined_remove_title)
        answer(R.string.login_joined_remove_confirm)
        compose.settleUntil(STEPS, "no note") { !compose.shows(text(R.string.login_joined_remove)) }
        assertFalse(runBlocking { outings.isSetAside.first() })
    }

    @Test
    fun savedDataIsClearedOnlyAfterTheAnswer() {
        open()
        ask(SettingsQuestion.ClearSavedData)
        answer(R.string.action_cancel)
        compose.settle(STEPS)
        assertFalse("nothing is cleared", compose.shows(text(R.string.settings_cache_cleared)))

        ask(SettingsQuestion.ClearSavedData)
        answer(R.string.settings_clear_cache_confirm)
        waitFor(R.string.settings_cache_cleared)
        assertFalse("closed", compose.shows(text(R.string.settings_clear_cache_title)))
    }

    private fun open(): SyntheticApp {
        val app = SyntheticApp(compose.activity)
        app.applySettings(QaStart(TopLevelDestination.Me))
        compose.mainClock.autoAdvance = false
        show(app, SettingsRoute)
        waitFor(R.string.settings_log_out)
        return app
    }

    /** Without a [route] after a recreation: the app restores the page by itself. */
    private fun show(app: SyntheticApp, route: Any? = null) = compose.runOnUiThread {
        compose.activity.setContent { SaltboardRoot(app.container, route) }
    }

    private fun ask(question: SettingsQuestion) {
        compose.onNodeWithTag(question.opensTag).performSemanticsAction(SemanticsActions.OnClick)
        waitFor(question.title)
    }

    /** The button of the dialog; a row of the page behind it can have the same words. */
    private fun answer(button: Int) {
        val inDialog = hasAnyAncestor(isDialog())
        compose.onNode(hasText(text(button)) and hasClickAction() and inDialog).performClick()
        compose.settle(STEPS)
    }

    private fun waitFor(text: Int) =
        compose.settleUntil(STEPS, text(text)) { compose.shows(text(text)) }

    private fun text(id: Int): String = compose.activity.getString(id)

    private companion object {
        const val STEPS = 20

        /** The groups of the page and the rows whose place people look for. */
        val ORDER = listOf(
            R.string.settings_section_key,
            R.string.settings_replace_key,
            R.string.settings_profile_picture,
            R.string.units_title,
            R.string.settings_section_language,
            R.string.settings_section_appearance,
            R.string.settings_theme,
            R.string.settings_color_style,
            R.string.settings_dynamic_color,
            R.string.settings_surf_art,
            R.string.surf_mode,
            R.string.settings_translucent_bars,
            R.string.settings_smooth_corners,
            R.string.settings_section_today,
            R.string.arrange_title,
            R.string.settings_show_weight,
            R.string.settings_section_updates,
            R.string.settings_section_legal,
            R.string.settings_privacy_title,
            R.string.settings_maps_title,
            R.string.settings_github_title,
            R.string.settings_picture_title,
            R.string.settings_privacy_policy,
            R.string.settings_section_about,
            R.string.settings_contact,
            R.string.settings_releases,
            // The heading and the row.
            R.string.dev_options_title,
            R.string.dev_options_title,
            R.string.settings_section_clear,
            R.string.settings_clear_cache,
            R.string.settings_reset,
            R.string.settings_log_out,
        )
    }
}
