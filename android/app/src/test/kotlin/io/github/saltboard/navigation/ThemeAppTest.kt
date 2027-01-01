// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import io.github.saltboard.R
import io.github.saltboard.data.model.AppTheme
import io.github.saltboard.qa.QaStart
import io.github.saltboard.qa.SyntheticApp
import io.github.saltboard.testing.LocaleRule
import io.github.saltboard.testing.settle
import io.github.saltboard.testing.settleUntil
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A new theme creates the activity again (ADR 0025): the settings are still open at the same place,
 * with the new choice selected. Robolectric stores the app's night mode and changes no
 * configuration, so the test does what the system does on a phone.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "en-rUS-w411dp-h600dp-notnight-mdpi",
)
class ThemeAppTest {
    @get:Rule
    val locales = LocaleRule()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val dark
        get() = compose.onNode(
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton) and
                hasContentDescription(DARK),
        )

    private val page
        get() = compose.onNode(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange) and
                hasAnyDescendant(hasContentDescription(DARK)),
        )

    @Test
    fun theSettingsStayOpenAtTheSamePlace() {
        val app = SyntheticApp(compose.activity)
        app.applySettings(QaStart(TopLevelDestination.Me))
        compose.mainClock.autoAdvance = false
        show(app)
        val gear = hasContentDescription(compose.activity.getString(R.string.settings_title)) and
            hasClickAction()
        compose.settleUntil(STEPS, "Me") { exists(gear) }
        compose.onNode(gear).performClick()
        compose.settleUntil(STEPS, "the settings") { exists(hasContentDescription(DARK)) }
        // The scroll of TalkBack: performScrollTo needs a clock that runs by itself.
        page.performSemanticsAction(SemanticsActions.ScrollBy) { val _ = it(0f, SCROLL_PX) }
        compose.settle(STEPS)
        val place = place()
        assertTrue("the page is scrolled", scrolled() > 0f)

        dark.performSemanticsAction(SemanticsActions.OnClick)
        compose.settleUntil(STEPS, "the stored choice") {
            runBlocking { app.container.preferences.theme.first() } == AppTheme.Dark
        }
        val scrolled = scrolled()
        RuntimeEnvironment.setQualifiers("+night")
        compose.activityRule.scenario.recreate()
        show(app)

        compose.settleUntil(STEPS, "the settings again") { exists(hasContentDescription(DARK)) }
        dark.assertIsSelected()
        assertEquals(scrolled, scrolled())
        assertEquals(place, place())
    }

    private fun show(app: SyntheticApp) = compose.runOnUiThread {
        compose.activity.setContent { SaltboardRoot(app.container) }
    }

    private fun exists(node: SemanticsMatcher) =
        compose.onAllNodes(node).fetchSemanticsNodes().isNotEmpty()

    private fun place(): Offset = dark.fetchSemanticsNode().positionInRoot

    /** How far the page is scrolled, in px. */
    private fun scrolled(): Float =
        page.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()

    private companion object {
        const val STEPS = 20
        const val SCROLL_PX = 400f
        const val DARK = "Theme, Dark"
    }
}
