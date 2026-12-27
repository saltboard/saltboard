// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import io.github.saltboard.core.ui.LocalAppClock
import io.github.saltboard.testing.FakeClock
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/** Which [BeachScene] the steps card shows at a time, and when it moves on to the next one. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class BeachSceneTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var zone: ZoneId = ZoneId.of("UTC")
    private var now = 0L
    private val clock = FakeClock({ error("not read") }, { now }, { zone })
    private var shown: BeachScene? = null

    private fun setClock(text: String) {
        now = LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()
    }

    @Test
    fun everyHourHasItsScene() {
        val expected = (0..23).associateWith {
            when (it) {
                in 5..7 -> BeachScene.Dawn
                in 8..15 -> BeachScene.Day
                16, 17 -> BeachScene.Golden
                18 -> BeachScene.Dusk
                else -> BeachScene.Night
            }
        }
        assertEquals(expected, (0..23).associateWith { BeachScene.at(LocalTime.of(it, 0)) })
    }

    @Test
    fun aSceneEndsWithTheMinuteBeforeTheNext() {
        val scenes = BeachScene.entries
        scenes.forEachIndexed { i, scene ->
            assertEquals(scene, BeachScene.at(scene.from))
            val before = scenes[(i + scenes.size - 1) % scenes.size]
            assertEquals(before, BeachScene.at(scene.from.minusNanos(1)))
        }
        assertEquals(BeachScene.Dusk, BeachScene.at(LocalTime.of(17, 30)))
        assertEquals(BeachScene.Night, BeachScene.at(LocalTime.MAX))
        assertEquals(BeachScene.Night, BeachScene.at(LocalTime.MIDNIGHT))
    }

    @Test
    fun theWaitEndsWhenTheNextSceneBegins() {
        fun wait(text: String): Duration {
            setClock(text)
            return Duration.ofMillis(clock.millisToNextBeachScene())
        }
        assertEquals(Duration.ofMinutes(18), wait("2026-12-17T15:42:00"))
        assertEquals(Duration.ofMinutes(90), wait("2026-12-17T16:00:00"))
        // The night goes on past midnight.
        assertEquals(Duration.ofHours(6), wait("2026-12-17T23:00:00"))
        assertEquals(Duration.ofHours(5), wait("2026-12-18T00:00:00"))
        assertEquals(Duration.ofSeconds(1), wait("2026-12-18T04:59:59.900"))
    }

    /** The clocks go forward at 2:00 and back at 3:00: the night is an hour shorter or longer. */
    @Test
    fun theWaitCountsTheHourOfAClockChange() {
        zone = ZoneId.of("Europe/Berlin")
        setClock("2026-03-29T01:00:00")
        assertEquals(Duration.ofHours(3).toMillis(), clock.millisToNextBeachScene())
        setClock("2026-10-25T01:00:00")
        assertEquals(Duration.ofHours(5).toMillis(), clock.millisToNextBeachScene())
    }

    private fun show() {
        compose.setContent {
            CompositionLocalProvider(LocalAppClock provides clock) { shown = rememberBeachScene() }
        }
        compose.waitForIdle()
    }

    /** Lets [time] pass, for the phone's clock and for the effects, which wait on the test's. */
    private fun pass(time: Duration) {
        now += time.toMillis()
        compose.mainClock.advanceTimeBy(time.toMillis())
        compose.waitForIdle()
    }

    @Test
    fun aScreenThatStaysOpenMovesOnWithTheHour() {
        setClock("2026-12-17T15:42:00")
        show()
        assertEquals(BeachScene.Day, shown)
        pass(Duration.ofMinutes(17))
        assertEquals(BeachScene.Day, shown)
        pass(Duration.ofMinutes(1))
        assertEquals(BeachScene.Golden, shown)
        pass(Duration.ofMinutes(90))
        assertEquals(BeachScene.Dusk, shown)
        pass(Duration.ofMinutes(90))
        assertEquals(BeachScene.Night, shown)
        pass(Duration.ofHours(10))
        assertEquals(BeachScene.Dawn, shown)
    }

    @Test
    fun aResumedScreenShowsThePresentTimeAndZone() {
        setClock("2026-12-17T12:00:00")
        show()
        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        setClock("2026-12-17T18:00:00")
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitForIdle()
        assertEquals(BeachScene.Dusk, shown)

        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        zone = ZoneId.of("Asia/Tokyo")
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitForIdle()
        assertEquals("03:00 of the next day", BeachScene.Night, shown)
    }

    /** The phone tells the app of a new time or zone; the screen stays resumed. */
    private fun announce(action: String) {
        compose.activity.sendBroadcast(Intent(action))
        ShadowLooper.idleMainLooper()
        compose.waitForIdle()
    }

    @Test
    fun anOpenScreenFollowsANewTimeAndZone() {
        setClock("2026-12-17T12:00:00")
        show()
        assertEquals(BeachScene.Day, shown)
        zone = ZoneId.of("Asia/Tokyo")
        announce(Intent.ACTION_TIMEZONE_CHANGED)
        assertEquals("21:00", BeachScene.Night, shown)
        setClock("2026-12-17T16:30:00")
        announce(Intent.ACTION_TIME_CHANGED)
        assertEquals(BeachScene.Golden, shown)
        // The wait for the next scene starts anew from there.
        pass(Duration.ofHours(1))
        assertEquals(BeachScene.Dusk, shown)
    }
}
