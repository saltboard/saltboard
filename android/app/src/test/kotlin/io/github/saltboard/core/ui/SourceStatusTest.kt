// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.ShippedLanguageRule
import java.time.LocalDateTime
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * When the age next to "Data from Garmin" appears and goes ([rememberSourceStatus]): with new data,
 * at the end of a refresh and on resume, never while someone reads; and what it says.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class SourceStatusTest {
    private val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(ShippedLanguageRule("en")).around(compose)

    private fun at(text: String) =
        LocalDateTime.parse(text).toInstant(ZoneOffset.UTC).toEpochMilli()

    private var now = at("2026-12-23T07:00:00")
    private var updatedAt by mutableStateOf<Long?>(at("2026-12-23T06:40:00"))
    private var offline by mutableStateOf(false)
    private var refreshing by mutableStateOf(false)
    private var ticks by mutableStateOf(0)
    private var status: SourceStatus? = null

    private fun show() {
        compose.setContent {
            CompositionLocalProvider(
                LocalAppClock provides FakeClock({ error("not read") }, { now }),
                LocalSystemIs24Hour provides true,
            ) {
                // Any recomposition, as a card that arrives causes.
                ticks.let { status = rememberSourceStatus(updatedAt, offline, refreshing) }
            }
        }
        compose.waitForIdle()
    }

    private fun change(block: () -> Unit) {
        compose.runOnIdle {
            block()
            ticks++
        }
        compose.waitForIdle()
    }

    @Test
    fun theAgeDoesNotAppearWhileSomeoneReads() {
        show()
        assertNull(status)
        change { now = at("2026-12-23T07:30:00") }
        assertNull(status)
        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitForIdle()
        assertEquals(SourceStatus("as of 06:40", offline = false), status)
    }

    @Test
    fun aRefreshThatFailedSettlesTheAgeAtItsEnd() {
        show()
        change {
            now = at("2026-12-23T07:30:00")
            refreshing = true
        }
        assertNull(status)
        change { refreshing = false }
        assertEquals("as of 06:40", status?.text)
    }

    @Test
    fun newDataEndsTheAge() {
        now = at("2026-12-23T09:00:00")
        show()
        assertEquals("as of 06:40", status?.text)
        change { updatedAt = now }
        assertNull(status)
    }

    @Test
    fun dataOfAnotherDayNamesTheDay() {
        updatedAt = at("2026-12-21T06:40:00")
        show()
        assertEquals("as of Dec 21, 06:40", status?.text)
        change { offline = true }
        assertEquals(SourceStatus("Offline · saved Dec 21, 06:40", offline = true), status)
    }

    @Test
    fun finalDataIsOnlyEverOffline() {
        updatedAt = null
        show()
        assertNull(status)
        change { offline = true }
        assertEquals("Offline · showing saved data", status?.text)
    }
}
