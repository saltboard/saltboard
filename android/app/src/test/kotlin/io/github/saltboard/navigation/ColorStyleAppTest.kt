// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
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
import io.github.saltboard.testing.LocaleRule
import io.github.saltboard.testing.RefusedDraws
import io.github.saltboard.testing.assertOneStep
import io.github.saltboard.testing.settle
import io.github.saltboard.testing.settleUntil
import io.github.saltboard.testing.shownFrames
import io.github.saltboard.testing.showsLoading
import java.nio.file.Files
import java.util.Locale
import kotlin.math.abs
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
 * strong card of Today, by its colour, tells the style. "Translucent bars" changes at once, too,
 * and only the bars. New colours reach a whole page in one frame.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    shadows = [RefusedDraws::class],
    qualifiers = "en-rUS-w411dp-h914dp-notnight-mdpi",
)
class ColorStyleAppTest {
    @get:Rule
    val locales = LocaleRule()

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

    /** The cards between the bars keep their place, their colours and their corners. */
    @Test
    fun translucentBarsChangeOnlyTheBars() {
        val app = open("use_translucent_bars=off")
        runBlocking { app.readLook() }
        compose.settleUntil(STEPS, "the steps") { shows(card(ColorStyle.Calm, false)) }
        compose.settle(STEPS)
        val width = compose.onRoot().fetchSemanticsNode().size.width
        val standard = pixels().toList().chunked(width)
        val tabs = tabTop()
        runBlocking {
            app.preferences.setUseTranslucentBars(true)
            app.readLook()
        }
        compose.settle(2)
        val atOnce = pixels().toList().chunked(width)
        compose.settle(STEPS)
        val floating = pixels().toList().chunked(width)
        val pageEnd = (minOf(tabs, tabTop()) - BAR_SHADOW).toInt()
        val (page, bars) = standard.indices.partition { it in TOP_BAR until pageEnd }
        assertTrue("the tab bar is as it was", bars.any { standard[it] != floating[it] })
        val late = bars.filter { atOnce[it] != floating[it] }
        assertTrue("rows of the bars that changed later: $late", late.isEmpty())
        val changed = page.filter { standard[it] != floating[it] }
        assertTrue("rows that changed between the bars: $changed", changed.isEmpty())

        // In the gutter there is only the page: a line under the bar would stand out.
        val gutter = (TOP_BAR - 8..TOP_BAR + 8).map { Color(floating[it][4]) }
        gutter.zipWithNext().forEach { (above, below) ->
            val step = abs(above.luminance() - below.luminance())
            assertTrue("a line under the top bar: $gutter", step < LINE_LUMINANCE)
        }
    }

    /** Where the tabs begin, px from the top. */
    private fun tabTop(): Float = compose.onAllNodes(TabLabelChecks.IS_TAB).fetchSemanticsNodes()
        .minOf { it.boundsInRoot.top }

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

    @Test
    fun newColoursReachSettingsInOneFrame() = assertInOneFrame(SettingsRoute)

    @Test
    fun newColoursReachAListWithAChosenRowInOneFrame() = assertInOneFrame(LanguageRoute)

    @Test
    fun newColoursReachArrangeTodayInOneFrame() = assertInOneFrame(ArrangeTodayRoute)

    @Test
    fun newColoursReachActivitiesInOneFrame() = assertInOneFrame()

    @Test
    fun newColoursReachTheStandardBarsInOneFrame() =
        assertInOneFrame(settings = "use_translucent_bars=off")

    @Test
    fun newColoursReachTheStandardTopBarOfSettingsInOneFrame() =
        assertInOneFrame(SettingsRoute, "use_translucent_bars=off")

    /**
     * The colours change behind a page at rest, with its rows, chips and tabs: every frame shown is
     * the page in the old colours or the page in the new ones, to the pixel.
     */
    private fun assertInOneFrame(route: Any? = null, settings: String = "") {
        val app = open(settings, route, TopLevelDestination.Activities)
        runBlocking { app.readLook() }
        compose.settleUntil(STEPS, "a loaded page") {
            pixels().distinct().size > 1 && !compose.showsLoading()
        }
        compose.settle(STEPS)
        val calm = checkNotNull(app.look.value)
        val looks = listOf(
            calm.copy(colorStyle = ColorStyle.Vivid),
            calm.copy(colorStyle = ColorStyle.Vivid, dynamicColor = true),
            calm.copy(dynamicColor = true),
            calm,
        )
        looks.forEach { look ->
            val before = pixels()
            val frames = compose.shownFrames(FRAMES, { app.look.value = look }) { pixels() }
            compose.settle(STEPS)
            assertOneStep("$look", before, frames, pixels())
        }
    }

    private fun open(
        settings: String,
        route: Any? = null,
        tab: TopLevelDestination = TopLevelDestination.Today,
    ): LateLook {
        val app = LateLook(compose.activity)
        AppLocale.load(app.appLanguage)
        FormatSymbols.load(compose.activity.resources)
        runBlocking { app.applySettings(QaAppSettings.parse(settings), QaStart(tab)) }
        compose.mainClock.autoAdvance = false
        compose.setContent { SaltboardRoot(app, route) }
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

        /** 160 ms, more than twice as long as a list item fades from colour to colour. */
        const val FRAMES = 10

        /** Until a write in the settings must have reached the look. */
        const val WAIT_MILLIS = 10_000L

        /** 100 x 100 dp of the card free of text. */
        const val CARD_PIXELS = 10_000

        /** The height of the top bar, dp = px. */
        const val TOP_BAR = 64

        /** Over the tabs: the edge of either bar and the shadow of the floating one. */
        const val BAR_SHADOW = 40f

        /** Far less than a divider differs from the page. */
        const val LINE_LUMINANCE = 0.03f
    }
}
