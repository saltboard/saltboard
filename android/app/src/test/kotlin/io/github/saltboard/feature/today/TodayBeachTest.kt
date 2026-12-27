// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import io.github.saltboard.core.ui.LocalAppClock
import io.github.saltboard.core.ui.UiState
import io.github.saltboard.core.ui.art.ArtPaint
import io.github.saltboard.core.ui.art.BeachScene
import io.github.saltboard.core.ui.art.StepsBeachScenes
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.testing.FakeClock
import java.io.IOException
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The beach on the steps card of today follows the clock; on a past day it is always the day's. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = "w411dp-h914dp-xhdpi",
    application = android.app.Application::class,
)
class TodayBeachTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val day = LocalDate.of(2026, 12, 3)

    @Test
    fun onlyTodayFollowsTheTimeOfDay() {
        val shownOn = BeachScene.entries.map { it.from } + LocalTime.MIDNIGHT
        val cases = shownOn.flatMap { listOf(day to it, day.plusDays(1) to it) }
        var case by mutableStateOf(cases.first())
        compose.setContent {
            val (today, time) = case
            val now = today.atTime(time).toInstant(ZoneOffset.UTC)
            val clock = FakeClock(today, now.toEpochMilli())
            CompositionLocalProvider(LocalAppClock provides clock) {
                SaltboardTheme(darkTheme = false, dynamicColor = false) { Day(today, time) }
            }
        }
        cases.forEach { next ->
            case = next
            compose.waitForIdle()
            val (today, time) = next
            val expected = if (today == day) BeachScene.at(time) else BeachScene.Day
            val image = compose.onRoot().captureToImage().asAndroidBitmap()
                .copy(Bitmap.Config.ARGB_8888, false)
            assertEquals("$next", listOf(expected), image.scenes())
        }
    }

    @Composable
    private fun Day(today: LocalDate, now: LocalTime) {
        val error = GarminException.Network(IOException("synthetic"))
        val model = TodayModelBuilder.unknown(day, error)
            .copy(steps = TodaySamples.steps, summaryError = null, hasWellness = true)
        val state = TodayUiState(date = day, today = today, content = UiState(data = model))
        DayCards(
            model,
            state,
            state.dayState(now),
            now,
            HeroMotion(),
            rememberLazyListState(),
            ACTIONS,
        )
    }

    /** The scenes whose deep water, a large plain area, is in the image. */
    private fun Bitmap.scenes(): List<BeachScene> {
        val pixels = IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }
        return BeachScene.entries.filter { scene ->
            val water = StepsBeachScenes.getValue(scene).light.sea.last() as ArtPaint.Solid
            pixels.count { it == water.argb.toInt() } > WATER_PIXELS
        }
    }

    private companion object {
        const val WATER_PIXELS = 1_000

        val ACTIONS = DayActions(
            open = {},
            activity = ActivityActions(open = {}, share = {}, openDay = {}),
            refresh = {},
            today = {},
            arrange = {},
        )
    }
}
