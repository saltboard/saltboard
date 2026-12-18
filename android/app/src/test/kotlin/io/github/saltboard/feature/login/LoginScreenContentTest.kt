// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.login

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.units.ClockFormat
import io.github.saltboard.core.units.UnitSystem
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** [LoginScreenContent] from a fixed state, without a ViewModel (#17). */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [35],
    qualifiers = "w411dp-h1400dp",
    application = android.app.Application::class,
)
class LoginScreenContentTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun showsTheErrorAndReportsEveryTap() {
        var signIns = 0
        var pastes = 0
        val units = mutableListOf<UnitSystem>()
        val formats = mutableListOf<ClockFormat>()
        // The scene's animations never end: the clock moves only when the test says so.
        compose.mainClock.autoAdvance = false
        compose.setContent {
            SaltboardTheme(dynamicColor = false) {
                LoginScreenContent(
                    state = LoginUiState(key = "key", error = LoginError.Rejected),
                    onKeyChange = {},
                    onPaste = { pastes++ },
                    onSignIn = { signIns++ },
                    onUnitSystem = { units += it },
                    onClockFormat = { formats += it },
                )
            }
        }
        compose.mainClock.advanceTimeBy(SETTLE_MILLIS)

        compose.onNodeWithText(REJECTED).assertExists()
        compose.onNodeWithText("Sign in").performClick()
        compose.onNodeWithText("Imperial").performClick()

        assertEquals(1, signIns)
        assertEquals(0, pastes)
        assertEquals(listOf(UnitSystem.Imperial), units)
        assertEquals(emptyList<ClockFormat>(), formats)
    }

    private companion object {
        const val SETTLE_MILLIS = 2_000L
        const val REJECTED = "Garmin rejected this key. Check it or create a new one."
    }
}
