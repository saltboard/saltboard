// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.SemanticsNodeInteractionCollection
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import io.github.saltboard.R
import io.github.saltboard.qa.QaStart
import io.github.saltboard.qa.SyntheticApp
import io.github.saltboard.qa.SyntheticPicture
import io.github.saltboard.testing.LocaleRule
import io.github.saltboard.testing.settleUntil
import io.github.saltboard.testing.shows
import io.github.saltboard.testing.showsLoading
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The own profile picture in the whole app, drawn: in the top bar of Me, on the Me tab of both bars
 * and of the rail, and beside the account in the settings; nowhere while the setting is off. It is
 * found by the colours of [SyntheticPicture], which nothing else has.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "en-rUS-w411dp-h914dp-mdpi",
)
class ProfilePictureAppTest {
    @get:Rule
    val locales = LocaleRule()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun open(settings: String, tab: TopLevelDestination = TopLevelDestination.Me) {
        val app = SyntheticApp(compose.activity)
        app.applySettings(QaStart(tab), settings)
        compose.mainClock.autoAdvance = false
        compose.setContent { SaltboardRoot(app.container) }
        compose.settleUntil(STEPS, "$tab") {
            tabs().fetchSemanticsNodes().isNotEmpty() && !compose.showsLoading()
        }
    }

    private fun tabs(): SemanticsNodeInteractionCollection =
        compose.onAllNodes(TabLabelChecks.IS_TAB)

    private fun meTab(): Rect = tabs().fetchSemanticsNodes().last().boundsInRoot

    /** How many pixels of [area], or of everything, have a colour of the picture. */
    private fun seen(area: Rect? = null): Int {
        val image: Bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        val xs = area?.let { it.left.toInt() until it.right.toInt() } ?: (0 until image.width)
        val ys = area?.let { it.top.toInt() until it.bottom.toInt() } ?: (0 until image.height)
        return ys.sumOf { y -> xs.count { x -> isOfPicture(image.getPixel(x, y)) } }
    }

    /** Scaling may round a colour. */
    private fun isOfPicture(pixel: Int): Boolean =
        listOf(SyntheticPicture.FIRST, SyntheticPicture.SECOND).any { colour ->
            listOf(0, 8, 16).all { abs((pixel shr it and 0xFF) - (colour shr it and 0xFF)) <= 4 }
        }

    @Test
    fun offThereIsNoPicture() {
        open("")
        assertEquals(0, seen())
    }

    @Test
    fun meShowsItInTheTopBarAndOnTheTab() {
        open(STANDARD)
        val tab = seen(meTab())
        assertTrue("on the tab: $tab", tab > 150)
        val top = seen(Rect(0f, 0f, 80f, 120f))
        assertTrue("in the top bar: $top", top > 700)
        assertEquals("nowhere else", tab + top, seen())
    }

    @Test
    fun theFloatingBarShowsItToo() {
        open("$ON, use_translucent_bars=on")
        assertTrue(seen(meTab()) > 150)
    }

    @Test
    @Config(qualifiers = "en-rUS-w840dp-h1200dp-mdpi")
    fun theRailShowsItToo() {
        open(STANDARD)
        assertTrue(seen(meTab()) > 150)
    }

    /** The other tabs keep their glyphs. */
    @Test
    fun onAnotherTabOnlyTheTabShowsIt() {
        open(ON, TopLevelDestination.Activities)
        assertEquals(seen(meTab()), seen())
    }

    @Test
    fun theStandardBarNeverDrawsARing() = assertRingWhenSelected(STANDARD, expected = false)

    @Test
    @Config(qualifiers = "en-rUS-w840dp-h1200dp-mdpi")
    fun theRailNeverDrawsARing() = assertRingWhenSelected(STANDARD, expected = false)

    @Test
    fun theFloatingBarDrawsARingOnItsDarkPill() =
        assertRingWhenSelected("$ON, use_translucent_bars=on", expected = true)

    @Test
    @Config(qualifiers = "en-rUS-w411dp-h914dp-night-mdpi")
    fun theFloatingBarDrawsNoRingOnItsLightPill() =
        assertRingWhenSelected("$ON, use_translucent_bars=on", expected = false)

    /** A ring covers the rim of the picture; without one a selected Me shows all of it. */
    private fun assertRingWhenSelected(settings: String, expected: Boolean) {
        open(settings, TopLevelDestination.Activities)
        val unselected = seen(meTab())
        assertTrue("a ring on another tab: $unselected", unselected > WHOLE)
        tabs()[TopLevelDestination.Me.ordinal].performClick()
        compose.settleUntil(STEPS, "Me") { !compose.showsLoading() }
        val selected = seen(meTab())
        assertTrue("$selected of $unselected", (selected < WHOLE) == expected)
    }

    /** The label beside it says it: nothing to stop at, nothing read twice. */
    @Test
    fun talkBackReadsNothingMore() {
        open(ON)
        val named = hasContentDescription("picture", substring = true, ignoreCase = true)
        compose.onAllNodes(named, useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun theSettingsShowItAndTheSwitchTakesItAwayAtOnce() {
        open("")
        val gear = compose.activity.getString(R.string.settings_title)
        compose.onNode(hasContentDescription(gear)).performClick()
        val name = compose.activity.getString(R.string.settings_profile_picture)
        compose.settleUntil(STEPS, name) { compose.shows(name) }
        assertEquals(0, seen())
        compose.onNode(hasText(name)).performClick()
        compose.settleUntil(STEPS, "the picture beside the account") { seen() > 700 }
        compose.onNode(hasText(name)).performClick()
        compose.settleUntil(STEPS, "the glyph") { seen() == 0 }
    }

    private companion object {
        const val ON = "show_profile_picture=on"

        /** With the standard tab bar, a rail on a wide window. */
        const val STANDARD = "$ON, use_translucent_bars=off"
        const val STEPS = 20

        /** A circle of 24 dp has 452 px, about 60 of them on its soft edge; a ring takes 138. */
        const val WHOLE = 350
    }
}
