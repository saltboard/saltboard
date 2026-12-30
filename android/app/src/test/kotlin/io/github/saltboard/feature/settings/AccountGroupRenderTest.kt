// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import io.github.saltboard.R
import io.github.saltboard.testing.ShippedLanguageRule
import io.github.saltboard.testing.WindowSize
import io.github.saltboard.testing.assertNoProblems
import io.github.saltboard.testing.holds
import io.github.saltboard.testing.showInWindows
import io.github.saltboard.testing.textProblems
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The person's picture in Settings leaves the note on the key its room: in German, whose words are
 * long ("Personal-API-Schlüssel"), no word breaks in the middle, up to 200 % font.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class AccountGroupRenderTest {
    private val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(ShippedLanguageRule("de")).around(compose)

    @Test
    fun theNoteOnTheKeyIsWholeAtEveryFontSize() {
        val sizes = listOf(320, 360, 411).flatMap { width ->
            listOf(1f, 1.3f, 1.5f, 2f).map { WindowSize(width, it) }
        }
        compose.showInWindows(sizes) {
            AccountGroup(showPicture = false, onShowPicture = {}, onReplaceKey = {})
        }
        val note = hasText(compose.activity.getString(R.string.settings_key_note))
        assertNoProblems(
            sizes.flatMap { size ->
                compose.onNode(note.and(size.holds()), useUnmergedTree = true).fetchSemanticsNode()
                    .textProblems("de").map { "$size: $it" }
            },
        )
    }
}
