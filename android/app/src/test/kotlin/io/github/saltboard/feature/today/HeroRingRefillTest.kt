// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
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
 * The hero's rings fill again when data replaces the hint card, but not when "Remove animations"
 * is switched off later (#253). The arc is measured by the pixels in the steps colour, frame by
 * frame on a paused clock. Synthetic values.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = "en-rGB-w411dp-h891dp-mdpi",
    application = android.app.Application::class,
)
class HeroRingRefillTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var countUp by mutableStateOf(false)
    private var seenScale = -1f
    private var stepsColor = 0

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
    fun switchingAnimationsBackOnDoesNotFillTheRingsAgain() {
        setScale(0f)
        countUp = true
        show()
        assertEquals("animations are off", 0f, seenScale, 0f)
        val full = arcPixels()
        setScale(1f)
        val frames = nextFrames()
        assertEquals("the card saw the change", 1f, seenScale, 0f)
        assertEquals("arc pixels per frame", List(FRAMES) { full }, frames)
    }

    /** The counterpart: shows that the measurement above sees a refill. */
    @Test
    fun dataThatReplacesTheHintFillsTheRingsAgain() {
        setScale(1f)
        show()
        val full = arcPixels()
        countUp = true
        val frames = nextFrames()
        assertTrue("full arc $full, frames $frames", frames.min() < full / 2)
    }

    private fun setScale(scale: Float) {
        val resolver = compose.activity.contentResolver
        val key = Settings.Global.ANIMATOR_DURATION_SCALE
        Settings.Global.putFloat(resolver, key, scale)
        resolver.notifyChange(Settings.Global.getUriFor(key), null)
    }

    /** Shows the card at rest, then pauses the clock. */
    private fun show() {
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                stepsColor = SaltboardTheme.colors.seriesSteps.toArgb()
                seenScale = rememberAnimatorDurationScale()
                Box(Modifier.testTag(TAG)) { HeroCard(HERO, countUp = countUp) }
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
    }

    /** The arc's pixels in each of the next [FRAMES] frames. */
    private fun nextFrames(): List<Int> = List(FRAMES) {
        compose.waitForIdle()
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        arcPixels()
    }

    /** Pixels of the card in the steps colour: the ring's arc and its small icon. */
    private fun arcPixels(): Int {
        val image = compose.onNodeWithTag(TAG).captureToImage()
        val pixels = IntArray(image.width * image.height)
        image.readPixels(pixels)
        return pixels.count { it == stepsColor }
    }

    private companion object {
        const val TAG = "hero"

        /** Enough frames for a refill to start, few enough that its arc is still short. */
        const val FRAMES = 4

        val HERO = HeroModel(
            steps = 8_412,
            stepGoal = 10_000,
            stepsTrend = null,
            intensityMinutes = 90,
            intensityGoal = 150,
            intensityIsWeekly = true,
            bodyBattery = 64,
            distanceMeters = 6_400.0,
            activeKcal = 487,
            calories = CaloriesModel(total = 2_087, active = 487, resting = 1_600),
        )
    }
}
