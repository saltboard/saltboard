// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.art.rememberAnimatorDurationScale
import io.github.saltboard.core.ui.theme.SaltboardLightTopicColors
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.testing.FakeAppLanguage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The goal bar and the number of the steps card move when data replaces the hint card and on the
 * day's first show, but not when "Remove animations" is switched off later (#253). The bar and the
 * number are measured together by the pixels in the card's text colour, frame by frame on a paused
 * clock. Synthetic values.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = "en-rGB-w411dp-h891dp-mdpi",
    application = android.app.Application::class,
)
class TodayMotionTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var motion by mutableStateOf(HeroMotion())
    private var seenScale = -1f

    @Before
    fun setUp() {
        AppLocale.load(FakeAppLanguage(system = listOf("en-GB")))
    }

    @After
    fun tearDown() {
        setScale(1f)
        AppLocale.unload()
    }

    @Test
    fun switchingAnimationsBackOnDoesNotPlayAgain() {
        setScale(0f)
        motion = HeroMotion(countUp = true)
        show()
        assertEquals("animations are off", 0f, seenScale, 0f)
        val full = inkPixels()
        setScale(1f)
        val frames = nextFrames()
        assertEquals("the card saw the change", 1f, seenScale, 0f)
        assertEquals("ink per frame", List(FRAMES) { full }, frames)
    }

    /** The counterpart: shows that the measurement above sees the bar fill. */
    @Test
    fun dataThatReplacesTheHintFillsTheBarAgain() {
        setScale(1f)
        show()
        val full = inkPixels()
        motion = HeroMotion(countUp = true)
        val frames = nextFrames()
        assertTrue("full bar $full, frames $frames", frames.min() < full - BAR_PIXELS)
    }

    @Test
    fun theBarFillsOnTheFirstShowOfTheDay() {
        setScale(1f)
        motion = HeroMotion(fill = true)
        compose.mainClock.autoAdvance = false
        compose.setContent { Card() }
        val first = nextFrames().first()
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        val full = inkPixels()
        assertTrue("first $first, full $full", first < full - BAR_PIXELS)
    }

    private fun setScale(scale: Float) {
        val resolver = compose.activity.contentResolver
        val key = Settings.Global.ANIMATOR_DURATION_SCALE
        Settings.Global.putFloat(resolver, key, scale)
        resolver.notifyChange(Settings.Global.getUriFor(key), null)
    }

    /** Shows the card at rest, then pauses the clock. */
    private fun show() {
        compose.setContent { Card() }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
    }

    @Composable
    private fun Card() {
        SaltboardTheme(darkTheme = false, dynamicColor = false) {
            seenScale = rememberAnimatorDurationScale()
            Box(Modifier.testTag(TAG)) {
                StepsCard(StepsModel(7_412, 8_000, 5_400.0), onOpen = {}, motion = motion)
            }
        }
    }

    /** The ink in each of the next [FRAMES] frames. */
    private fun nextFrames(): List<Int> = List(FRAMES) {
        compose.waitForIdle()
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        inkPixels()
    }

    /** Pixels of the card in its text colour: the bar's filled part, the number, the badge. */
    private fun inkPixels(): Int {
        val image = compose.onNodeWithTag(TAG).captureToImage()
        val pixels = IntArray(image.width * image.height)
        image.readPixels(pixels)
        val ink = INK.toArgb()
        return pixels.count { it == ink }
    }

    private companion object {
        const val TAG = "steps"

        /** Enough frames for the fill to start, few enough that the bar is still short. */
        const val FRAMES = 4

        /** Half of the bar: 12 dp high, about 220 dp long. */
        const val BAR_PIXELS = 1_300

        /** The text colour of the card in the light theme, in either colour style. */
        val INK = SaltboardLightTopicColors.hero.content
    }
}
