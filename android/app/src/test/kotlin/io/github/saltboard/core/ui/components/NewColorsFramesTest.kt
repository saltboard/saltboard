// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import android.app.UiModeManager
import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.data.model.ColorStyle
import io.github.saltboard.testing.RefusedDraws
import io.github.saltboard.testing.assertOneStep
import io.github.saltboard.testing.shownFrames
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * New colours reach every component in the same frame, also those that fade from colour to colour
 * when something is selected; selecting keeps its fade, and nothing on the page is lost. Frame by
 * frame on a paused clock.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    shadows = [RefusedDraws::class],
    qualifiers = "en-rUS-w411dp-h914dp-notnight-mdpi",
)
class NewColorsFramesTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var dark by mutableStateOf(false)
    private var dynamic by mutableStateOf(false)
    private var style by mutableStateOf(ColorStyle.Calm)
    private var chosen by mutableStateOf(true)
    private var configuration by mutableStateOf<Configuration?>(null)
    private val focus = FocusRequester()

    @Test
    fun darkAndLightArriveInOneFrame() {
        show()
        assertArrivesInOneFrame("dark") { dark = true }
        assertArrivesInOneFrame("light") { dark = false }
    }

    @Test
    fun vividAndCalmArriveInOneFrame() {
        show()
        assertArrivesInOneFrame("Vivid") { style = ColorStyle.Vivid }
        assertArrivesInOneFrame("Calm") { style = ColorStyle.Calm }
    }

    @Test
    fun wallpaperColoursArriveInOneFrame() {
        show()
        assertArrivesInOneFrame("wallpaper") { dynamic = true }
        assertArrivesInOneFrame("wallpaper, dark") { dark = true }
        assertArrivesInOneFrame("no wallpaper") { dynamic = false }
    }

    @Test
    fun moreContrastArrivesInOneFrame() {
        show()
        val manager = shadowOf(compose.activity.getSystemService(UiModeManager::class.java))
        assertArrivesInOneFrame("more contrast") { manager.setContrast(1f) }
        assertArrivesInOneFrame("standard contrast") { manager.setContrast(0f) }
    }

    /** All settings at once, as a change of several of them does. */
    @Test
    fun severalSettingsArriveInOneFrame() {
        show()
        assertArrivesInOneFrame("dark, Vivid, wallpaper") {
            dark = true
            style = ColorStyle.Vivid
            dynamic = true
        }
    }

    /**
     * Each change brings new colours before the ones before it have arrived. A fade that is under way
     * may go on to the last ones, so the end is given more time.
     */
    @Test
    fun coloursThatChangeInEveryFrameDoNotStopTheWindow() {
        show()
        val before = pixels(PAGE)
        val changes = listOf(
            { dark = true },
            { style = ColorStyle.Vivid },
            { dynamic = true },
            { dark = false },
            { style = ColorStyle.Calm },
            { dark = true },
        )
        val frames = compose.shownFrames(changes.size + 2 * FRAMES, changes) { pixels(PAGE) }
        settle()
        assertTrue("nothing changed", !pixels(PAGE).contentEquals(before))
        assertArrayEquals("the last colours", pixels(PAGE), frames.last())
    }

    /** Resizing the window, for example, reads the colours of the wallpaper anew. */
    @Test
    fun aNewConfigurationWithTheSameWallpaperHoldsNoFrame() {
        dynamic = true
        show()
        val wider = Configuration(compose.activity.resources.configuration)
        wider.screenWidthDp += 100
        val frames = compose.shownFrames(FRAMES, { configuration = wider }) {}
        assertEquals("frames shown", FRAMES, frames.size)
    }

    @Test
    fun selectingARowFades() {
        show()
        assertFades { chosen = false }
        // And still does after new colours.
        assertArrivesInOneFrame("dark") { dark = true }
        assertFades { chosen = true }
    }

    /** The colours arrive while the switch that brought them is on its way. */
    @Test
    fun theSwitchThatBringsNewColoursStillMoves() {
        show()
        val before = rowEdge()
        val frames = compose.shownFrames(
            FRAMES,
            {
                chosen = false
                dark = true
            },
        ) { rowEdge() to pixels(SWITCH) }
        settle()
        val rows = frames.map { it.first }.distinct() - before
        assertEquals("colours of the row", listOf(rowEdge()), rows)
        val moving = frames.map { it.second.toList() }.distinct()
        assertTrue("${moving.size} pictures of the switch", moving.size > MOVING_FRAMES)
    }

    @Test
    fun thePageKeepsItsFocus() {
        show()
        compose.runOnUiThread { focus.requestFocus() }
        settle()
        compose.onNodeWithTag(FOCUSED).assertIsFocused()
        compose.shownFrames(FRAMES, { dark = true }) {}
        compose.onNodeWithTag(FOCUSED).assertIsFocused()
    }

    private fun assertArrivesInOneFrame(name: String, change: () -> Unit) {
        val before = pixels(PAGE)
        val frames = compose.shownFrames(FRAMES, change) { pixels(PAGE) }
        settle()
        assertOneStep(name, before, frames, pixels(PAGE))
    }

    private fun assertFades(change: () -> Unit) {
        val before = rowEdge()
        val frames = compose.shownFrames(FRAMES, change) { rowEdge() }
        settle()
        val between = frames.distinct() - setOf(before, rowEdge())
        assertTrue("colours of the row: $frames", between.isNotEmpty())
    }

    private fun settle() {
        compose.mainClock.advanceTimeBy(SETTLE_MILLIS)
        compose.waitForIdle()
    }

    private fun pixels(tag: String): IntArray {
        val image = compose.onNodeWithTag(tag).captureToImage()
        return IntArray(image.width * image.height).also { image.readPixels(it) }
    }

    /** The colour of the chosen row halfway down its side, clear of texts and corners. */
    private fun rowEdge(): Int {
        val image = compose.onNodeWithTag(ROW).captureToImage()
        val pixel = IntArray(1)
        image.readPixels(pixel, startX = 4, startY = image.height / 2, width = 1, height = 1)
        return pixel.single()
    }

    private fun show() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(
                LocalConfiguration provides (configuration ?: LocalConfiguration.current),
            ) {
                SaltboardTheme(darkTheme = dark, dynamicColor = dynamic, colorStyle = style) {
                    Page()
                }
            }
        }
        settle()
    }

    /** What changes its colours when it is selected, checked or typed in, on and off. */
    @Composable
    private fun Page() {
        Surface(
            Modifier.testTag(PAGE),
            color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Rows()
                ConnectedChoiceRow(listOf("One", "Two"), "One", { it }, {})
                Row {
                    for (on in listOf(true, false)) {
                        ChoiceChip(on, {}, { Text("Chip") })
                        RadioButton(on, {})
                        Checkbox(on, {})
                    }
                }
                Row {
                    for (on in listOf(true, false)) {
                        Tab(on, {}, Modifier.weight(1f), text = { Text("Tab") })
                    }
                }
                SaltboardCard { Text("Card") }
                OutlinedTextField("Typed", {}, label = { Text("Field") })
                Box(Modifier.size(8.dp).testTag(FOCUSED).focusRequester(focus).focusable())
            }
        }
    }

    @Composable
    private fun Rows() = SegmentedGroup {
        row { shapes ->
            SegmentedListItem(
                selected = chosen,
                onClick = {},
                shapes = shapes,
                modifier = Modifier.testTag(ROW),
            ) { Text("Row") }
        }
        row { shapes ->
            SegmentedListItem(selected = false, onClick = {}, shapes = shapes) { Text("Row") }
        }
        row { shapes ->
            Box(Modifier.testTag(SWITCH)) {
                SwitchListItem("Switch", "Hint", chosen, {}, groupShapes = shapes)
            }
        }
    }

    private companion object {
        const val PAGE = "page"
        const val ROW = "row"
        const val SWITCH = "switch"
        const val FOCUSED = "focused"

        /** 160 ms, more than twice as long as a list item fades from colour to colour. */
        const val FRAMES = 10

        /** Long enough for every animation to end. */
        const val SETTLE_MILLIS = 2_000L

        /** More pictures than a switch that jumps from one end to the other has. */
        const val MOVING_FRAMES = 3
    }
}
