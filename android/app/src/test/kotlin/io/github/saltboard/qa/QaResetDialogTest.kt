// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import io.github.saltboard.R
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

/** The render `settings-reset` holds the open dialog over the dimmed settings. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "en-rUS-w411dp-h914dp-notnight-mdpi",
)
class QaResetDialogTest {
    @get:Rule
    val locales = LocaleRule()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun theDialogIsOnTheImage() {
        val screen = QaScreen.parse("settings-reset")
        val app = SyntheticApp(compose.activity)
        app.applySettings(ScreenshotRenderTest.start(screen))
        compose.mainClock.autoAdvance = false
        val route = ScreenshotRenderTest.launchRoute(screen, app.account)
        compose.setContent { SaltboardRoot(app.container, route) }
        val row = compose.activity.getString(R.string.settings_reset)
        compose.settleUntil(STEPS, row) { compose.shows(row) }

        val image = QaResetDialog(compose, compose::settle).openAndCapture()

        assertTrue(compose.shows(compose.activity.getString(R.string.settings_reset_title)))
        assertEquals(411 to 914, image.width to image.height)
        val edge = image.getColor(2, image.height / 2).luminance()
        assertTrue("the page is dimmed: $edge", edge < DIMMED)
        val area = (0 until image.width).count {
            image.getColor(it, image.height / 2).luminance() > DIMMED
        }
        assertTrue("the dialog is $area px wide", area > image.width / 2)
    }

    @Test
    fun theDialogTakesNoScrollPosition() {
        val inputs = mapOf("screen" to "settings-reset", "scroll_to" to "end")
        assertThrows(QaInputException::class.java) { QaRequest.parse(inputs) }
    }

    private companion object {
        const val STEPS = 40

        /** Between the light surface of a dialog and the same surface under the scrim. */
        const val DIMMED = 0.6f
    }
}
