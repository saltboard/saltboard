// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.SaltboardTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The attribution line keeps its height when the device model arrives after the screen is shown
 * (#191), also at 200 % font on a narrow line, and TalkBack still reads the whole line once.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class, fontScale = 2.0f)
class GarminSourceLabelTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun aModelThatArrivesLaterKeepsTheHeightOfTheGenericLine() {
        var model by mutableStateOf<String?>(null)
        compose.setContent {
            SaltboardTheme(dynamicColor = false) {
                Box(Modifier.width(220.dp)) {
                    GarminSourceLabel(Modifier.testTag(TAG), deviceModel = model)
                }
            }
        }
        val before = compose.onNodeWithTag(TAG).fetchSemanticsNode().boundsInRoot
        compose.onAllNodesWithText("Data from Garmin").assertCountEquals(1)

        model = LONG_MODEL
        compose.waitForIdle()

        val after = compose.onNodeWithTag(TAG).fetchSemanticsNode().boundsInRoot
        assertEquals(before.height, after.height, 0.5f)
        // The whole line for TalkBack, once, even where the screen ends it in an ellipsis.
        compose.onAllNodesWithText("Data from Garmin $LONG_MODEL").assertCountEquals(1)
    }

    @Test
    fun aGarminConnectLineKeepsAllItsLines() {
        compose.setContent {
            SaltboardTheme(dynamicColor = false) {
                Box(Modifier.width(120.dp)) {
                    GarminSourceLabel(Modifier.testTag(TAG), viaConnectOnly = true)
                }
            }
        }
        compose.onAllNodesWithText("Data via Garmin Connect").assertCountEquals(1)
        // Wrapped, never cut to the lines of the shorter generic text.
        val layout = textLayout("Data via Garmin Connect")
        assertTrue("one line only", layout.lineCount > 1)
        assertFalse("cut", layout.isLineEllipsized(layout.lineCount - 1))
    }

    /** The text layout of the attribution's own text node (not the merged TalkBack node). */
    private fun textLayout(text: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(text, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.single()
    }

    private companion object {
        const val TAG = "source"
        const val LONG_MODEL = "Forerunner 965 Solar Titanium Edition"
    }
}
