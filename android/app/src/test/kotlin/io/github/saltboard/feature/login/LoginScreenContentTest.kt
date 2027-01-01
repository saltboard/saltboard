// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.login

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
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
                    onRemoveJoined = {},
                )
            }
        }
        compose.mainClock.advanceTimeBy(SETTLE_MILLIS)

        compose.onNodeWithText(REJECTED).assertExists()
        compose.onNodeWithText("Sign in").performClick()
        compose.onNodeWithContentDescription("Imperial", substring = true).performClick()
        compose.mainClock.advanceTimeByFrame()

        assertEquals(1, signIns)
        assertEquals(0, pastes)
        assertEquals(listOf(UnitSystem.Imperial), units)
        assertEquals(emptyList<ClockFormat>(), formats)
    }

    /**
     * The last notes say the app is unofficial and built with AI (#157): plain text, one
     * accessibility node each, so TalkBack reads each line once.
     */
    @Test
    fun showsTheUnofficialAndAiNotesOnce() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            SaltboardTheme(dynamicColor = false) {
                LoginScreenContent(
                    state = LoginUiState(),
                    onKeyChange = {},
                    onPaste = {},
                    onSignIn = {},
                    onUnitSystem = {},
                    onClockFormat = {},
                    onRemoveJoined = {},
                )
            }
        }
        compose.mainClock.advanceTimeBy(SETTLE_MILLIS)

        compose.onNodeWithText("Remove joined sessions").assertDoesNotExist()
        for (note in listOf(UNOFFICIAL, AI_NOTE)) {
            val merged = compose.onAllNodes(hasText(note)).fetchSemanticsNodes()
            assertEquals(note, 1, merged.size)
            val unmerged = compose.onAllNodes(hasText(note), useUnmergedTree = true)
                .fetchSemanticsNodes()
            assertEquals(note, 1, unmerged.size)
            assertEquals(note, emptyList<String>(), merged.single().contentDescriptions())
        }
    }

    private fun SemanticsNode.contentDescriptions(): List<String> =
        config.getOrElse(SemanticsProperties.ContentDescription) { emptyList() }

    private companion object {
        const val SETTLE_MILLIS = 2_000L
        const val UNOFFICIAL = "Unofficial companion to the Garmin Connect app, which still " +
            "syncs your watch. Not affiliated with or endorsed by Garmin."
        const val AI_NOTE = "Built with AI. AI can make mistakes."
        const val REJECTED = "Garmin rejected this key. Check it or create a new one."
    }
}
