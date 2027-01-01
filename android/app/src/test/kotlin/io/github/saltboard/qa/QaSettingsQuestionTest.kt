// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import io.github.saltboard.R
import io.github.saltboard.feature.settings.SettingsQuestion
import io.github.saltboard.navigation.SaltboardRoot
import io.github.saltboard.testing.LocaleRule
import io.github.saltboard.testing.settle
import io.github.saltboard.testing.settleUntil
import io.github.saltboard.testing.shows
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A render such as `settings-reset` holds the open question over the dimmed settings. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "en-rUS-w411dp-h914dp-notnight-mdpi",
)
class QaSettingsQuestionTest {
    @get:Rule
    val locales = LocaleRule()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    /** A new question of the settings needs a screen in the job. */
    @Test
    fun everyQuestionHasAScreen() = assertEquals(
        SettingsQuestion.entries,
        QaSettingsQuestion.SCREENS.values.toList(),
    )

    @Test
    fun theFirstRowIsReachedToo() = assertDialogIsOnTheImage("settings-replace-key")

    @Test
    fun theDialogIsOnTheImage() = assertDialogIsOnTheImage("settings-reset")

    private fun assertDialogIsOnTheImage(key: String) {
        val screen = QaScreen.parse(key)
        val question = QaSettingsQuestion.SCREENS.getValue(screen.kind)
        val app = SyntheticApp(compose.activity)
        app.applySettings(ScreenshotRenderTest.start(screen))
        compose.mainClock.autoAdvance = false
        val route = ScreenshotRenderTest.launchRoute(screen, app.account)
        compose.setContent { SaltboardRoot(app.container, route) }
        val title = compose.activity.getString(R.string.settings_reset)
        compose.settleUntil(STEPS, title) { compose.shows(title) }

        val image = QaSettingsQuestion(compose, compose::settle).openAndCapture(question)

        assertTrue(compose.shows(compose.activity.getString(question.title)))
        assertEquals(411 to 914, image.width to image.height)
        // Down the middle: the dimmed page, the dialog, the dimmed page.
        val column = (0 until image.height).map { image.getColor(image.width / 2, it).luminance() }
        assertTrue("the page above: ${column.first()}", column.first() < DIMMED)
        assertTrue("the page below: ${column.last()}", column.last() < DIMMED)
        val dialog = column.count { it > DIMMED }
        assertTrue("the dialog is $dialog px high", dialog in DIALOG_HEIGHT)
    }

    @Test
    fun theDialogTakesNoScrollPosition() {
        for (kind in QaSettingsQuestion.SCREENS.keys) {
            val inputs = mapOf("screen" to kind.key, "scroll_to" to "end")
            assertThrows(kind.key, QaInputException::class.java) { QaRequest.parse(inputs) }
        }
    }

    private companion object {
        const val STEPS = 40

        /** A title, a text and two buttons; far less than the page. */
        val DIALOG_HEIGHT = 120..500

        /** Between the light surface of a dialog and the same surface under the scrim. */
        const val DIMMED = 0.6f
    }
}
