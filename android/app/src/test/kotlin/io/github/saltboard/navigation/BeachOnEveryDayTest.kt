// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.Lifecycle
import io.github.saltboard.core.ui.art.BeachScene
import io.github.saltboard.qa.QaScreen
import io.github.saltboard.qa.ScreenshotRenderTest
import io.github.saltboard.qa.SyntheticApp
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.LocaleRule
import io.github.saltboard.testing.beachScenes
import io.github.saltboard.testing.pixels
import io.github.saltboard.testing.settle
import io.github.saltboard.testing.settleUntil
import io.github.saltboard.testing.showsLoading
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/**
 * The beach on the steps card has the light of now on every day (docs/ux-art.md section 2.1), in the
 * whole app: on Today, on the days before it and on the day opened from Trends, also while two days
 * stand side by side during a swipe and when the phone's clock moves on under an open day.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "en-rUS-ldltr-w411dp-h914dp-notnight-xhdpi",
)
class BeachOnEveryDayTest {
    @get:Rule
    val locales = LocaleRule()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var zone: ZoneId = ZoneId.of("UTC")
    private var now = 0L
    private val clock = FakeClock(
        { Instant.ofEpochMilli(now).atZone(zone).toLocalDate() },
        { now },
        { zone },
    )

    @Test
    fun todayAndEveryDayBeforeShowTheSameLight() {
        open(TODAY, "2026-12-17T12:00:00")
        assertFollowsTheClock("today")
        previousDay()
        assertFollowsTheClock("yesterday")
        repeat(OLDER_DAYS) { previousDay() }
        assertFollowsTheClock("an old day")
    }

    @Test
    fun yesterdayComesInWithTheLightOfToday() {
        open(TODAY, "2026-12-17T18:00:00")
        assertOneLightDuringASwipe(BeachScene.Dusk)
    }

    @Test
    fun theDayOpenedFromTrendsAndTheOneBeforeItShareTheLight() {
        open(DAY, "2026-12-17T22:00:00")
        assertOneLightDuringASwipe(BeachScene.Night)
    }

    @Test
    fun anOpenPastDayMovesOnWithTheClock() {
        open(DAY, "2026-12-17T15:59:58")
        assertLight(BeachScene.Day, "before the scene ends")
        setClock("2026-12-17T16:00:00")
        assertLight(BeachScene.Golden, "when the next scene begins")
        returnAt("2026-12-17T18:00:00")
        assertLight(BeachScene.Dusk, "back in the app")
        zone = ZoneId.of("Asia/Tokyo")
        announce(Intent.ACTION_TIMEZONE_CHANGED)
        assertLight(BeachScene.Night, "in a time zone where it is 03:00")
        setClock("2026-12-18T12:00:00")
        announce(Intent.ACTION_TIME_CHANGED)
        assertLight(BeachScene.Day, "after the phone's time was set")
    }

    /** Today becomes yesterday at midnight and keeps its night, until the dawn. */
    @Test
    fun theNightGoesOnPastMidnight() {
        open(TODAY, "2026-12-17T23:59:00")
        assertLight(BeachScene.Night, "before midnight")
        returnAt("2026-12-18T00:01:00")
        assertLight(BeachScene.Night, "the new day")
        previousDay()
        assertLight(BeachScene.Night, "the day that has just ended")
        returnAt("2026-12-18T05:00:00")
        assertLight(BeachScene.Dawn, "the same day in the morning")
    }

    private fun setClock(text: String) {
        now = LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()
    }

    private fun open(screen: String, at: String) {
        setClock(at)
        val app = SyntheticApp(compose.activity, clock = clock)
        val shown = QaScreen.parse(screen)
        app.applySettings(ScreenshotRenderTest.start(shown))
        val route = ScreenshotRenderTest.launchRoute(shown, app.account)
        compose.mainClock.autoAdvance = false
        compose.setContent { SaltboardRoot(app.container, route) }
        compose.settleUntil(STEPS, "the loaded $screen") {
            !compose.showsLoading() && previousDays().fetchSemanticsNodes().isNotEmpty()
        }
    }

    /** The app is left and opened again [at] a later time. */
    private fun returnAt(at: String) {
        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        setClock(at)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
    }

    /** The phone tells the app of a new time or zone; the screen stays resumed. */
    private fun announce(action: String) {
        compose.activity.sendBroadcast(Intent(action))
        ShadowLooper.idleMainLooper()
    }

    private fun assertLight(expected: BeachScene, case: String) {
        compose.settleUntil(STEPS, "$expected $case") {
            compose.pixels().beachScenes() == listOf(expected)
        }
    }

    private fun assertFollowsTheClock(day: String) = BeachScene.entries.forEach { scene ->
        setClock("2026-12-17T${scene.from}")
        announce(Intent.ACTION_TIME_CHANGED)
        assertLight(scene, "on $day")
    }

    /**
     * Drags the pages until half of both beaches is in the window and holds them there: from the
     * first frame both have the [expected] light, and one wait for the clock serves all pages.
     */
    private fun assertOneLightDuringASwipe(expected: BeachScene) {
        assertLight(expected, "at rest")
        compose.onRoot().performTouchInput {
            down(Offset(GUTTER_DP * density, height / 3f))
            repeat(DRAG_FRAMES) { moveBy(Offset(DRAG_DP * density / DRAG_FRAMES, 0f)) }
        }
        compose.mainClock.advanceTimeByFrame()
        val image = compose.pixels()
        val middle = image.width / 2
        assertEquals("the day before", listOf(expected), image.beachScenes(to = middle))
        assertEquals("the shown day", listOf(expected), image.beachScenes(from = middle))
        val receivers = shadowOf(RuntimeEnvironment.getApplication()).registeredReceivers
            .count { it.intentFilter.hasAction(Intent.ACTION_TIMEZONE_CHANGED) }
        assertEquals("receivers of the phone's clock", 1, receivers)
    }

    private fun previousDay() {
        previousDays()[0].performClick()
        compose.settle(STEPS)
    }

    private fun previousDays() = compose.onAllNodes(
        hasClickAction() and SemanticsMatcher("the day before") { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
                .any { it.startsWith("Previous day") }
        },
    )

    private companion object {
        /** Screens of the QA job: the tab, and yesterday as Trends opens it. */
        const val TODAY = "today"
        const val DAY = "day"
        const val OLDER_DAYS = 5

        /** 2.5 seconds, longer than the wait for a scene that begins in two. */
        const val STEPS = 50
        const val GUTTER_DP = 8f

        /** The scene is 112 dp wide, 28 dp from the page's end. */
        const val DRAG_DP = 92f
        const val DRAG_FRAMES = 10
    }
}
