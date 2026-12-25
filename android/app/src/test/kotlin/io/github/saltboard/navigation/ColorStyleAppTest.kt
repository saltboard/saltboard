// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import io.github.saltboard.R
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.FormatSymbols
import io.github.saltboard.core.ui.theme.LookColors
import io.github.saltboard.data.model.ColorStyle
import io.github.saltboard.data.prefs.LookSettings
import io.github.saltboard.qa.QaAppSettings
import io.github.saltboard.qa.QaClock
import io.github.saltboard.qa.QaContainer
import io.github.saltboard.qa.QaDataSet
import io.github.saltboard.qa.QaStart
import io.github.saltboard.qa.QaState
import io.github.saltboard.qa.SyntheticAccount
import io.github.saltboard.qa.SyntheticGarminRepository
import io.github.saltboard.testing.settle
import io.github.saltboard.testing.settleUntil
import io.github.saltboard.testing.showsLoading
import java.nio.file.Files
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The colour style in the whole app: a cold start draws no frame in a style that is not the stored
 * one, however late the look settings are read, and a change in Settings applies at once. The
 * strong card of Today, by its colour, tells the style.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "en-rUS-w411dp-h914dp-notnight-mdpi",
)
class ColorStyleAppTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    /** The app, whose look settings come only when the test hands them over. */
    private class LateLook(activity: ComponentActivity) :
        QaContainer(
            activity,
            SyntheticGarminRepository(
                SyntheticAccount(QaDataSet.TypicalDay, QaClock.Test),
                QaState.Loaded,
            ),
            Locale.US,
            signedIn = true,
            dir = Files.createTempDirectory("qa-prefs").toFile(),
            clock = QaClock.Test,
        ) {
        override val look = MutableStateFlow<LookSettings?>(null)

        suspend fun readLook() {
            look.value = preferences.look.first()
        }
    }

    @Test
    fun aColdStartWithVividDrawsNoCalmFrame() = assertOnlyVivid(dark = false)

    @Test
    @Config(qualifiers = "+night")
    fun aColdStartWithVividDrawsNoCalmFrameInTheDark() = assertOnlyVivid(dark = true)

    private fun assertOnlyVivid(dark: Boolean) {
        val app = open("color_style=vivid")
        // Everything else is read, and still nothing is drawn.
        compose.settle(STEPS)
        val waiting = pixels()
        assertEquals("one empty surface", 1, waiting.distinct().size)
        runBlocking { app.readLook() }
        val calm = card(ColorStyle.Calm, dark)
        val vivid = card(ColorStyle.Vivid, dark)
        repeat(STEPS) { step ->
            compose.settle(1)
            assertTrue("a Calm card in step $step", pixels().none { it == calm })
        }
        compose.settleUntil(STEPS, "the steps in Vivid") { shows(vivid) }
        assertTrue("a Calm card", pixels().none { it == calm })
    }

    @Test
    fun calmIsTheDefaultAndAChangeAppliesAtOnce() {
        val app = open("")
        runBlocking { app.readLook() }
        compose.settleUntil(STEPS, "the steps in Calm") { shows(card(ColorStyle.Calm, false)) }
        runBlocking {
            app.preferences.setColorStyle(ColorStyle.Vivid)
            app.readLook()
        }
        compose.settleUntil(1, "the steps in Vivid") { shows(card(ColorStyle.Vivid, false)) }
        assertTrue(pixels().none { it == card(ColorStyle.Calm, false) })
    }

    /** The app's own state behind the root: read by itself, and new after each write. */
    @Test
    fun theLookFollowsTheStoredSettings() = runBlocking {
        val app = QaContainer(
            compose.activity,
            SyntheticGarminRepository(
                SyntheticAccount(QaDataSet.TypicalDay, QaClock.Test),
                QaState.Loaded,
            ),
            Locale.US,
            signedIn = true,
            dir = Files.createTempDirectory("qa-prefs").toFile(),
            clock = QaClock.Test,
        )
        assertEquals(ColorStyle.Calm, app.look.filterNotNull().first().colorStyle)
        app.preferences.setColorStyle(ColorStyle.Vivid)
        val changed =
            withTimeout(WAIT_MILLIS) { app.look.first { it?.colorStyle != ColorStyle.Calm } }
        assertEquals(ColorStyle.Vivid, changed?.colorStyle)
    }

    /** The window before the first frame has the page colour of the default style. */
    @Test
    fun theWindowHasThePageColourOfCalm() = assertWindowIsThePage(dark = false)

    @Test
    @Config(qualifiers = "+night")
    fun theWindowHasThePageColourOfCalmInTheDark() = assertWindowIsThePage(dark = true)

    private fun assertWindowIsThePage(dark: Boolean) = assertEquals(
        LookColors.of(ColorStyle.Calm, dark).scheme.background,
        Color(compose.activity.getColor(R.color.saltboard_window_background)),
    )

    private fun open(settings: String): LateLook {
        val app = LateLook(compose.activity)
        AppLocale.load(app.appLanguage)
        FormatSymbols.load(compose.activity.resources)
        runBlocking { app.applySettings(QaAppSettings.parse(settings), QaStart()) }
        compose.mainClock.autoAdvance = false
        compose.setContent { SaltboardRoot(app) }
        return app
    }

    private fun card(style: ColorStyle, dark: Boolean): Int =
        LookColors.of(style, dark).topics.hero.container.toArgb()

    /** The strong card, loaded, covers a good part of the window. */
    private fun shows(color: Int): Boolean =
        !compose.showsLoading() && pixels().count { it == color } > CARD_PIXELS

    private fun pixels(): IntArray {
        val image = compose.onRoot().captureToImage()
        return IntArray(image.width * image.height).also { image.readPixels(it) }
    }

    private companion object {
        const val STEPS = 20

        /** Until a write in the settings must have reached the look. */
        const val WAIT_MILLIS = 10_000L

        /** 100 x 100 dp of the card free of text. */
        const val CARD_PIXELS = 10_000
    }
}
