// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import org.junit.Assert.assertEquals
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
                Column {
                    Box(Modifier.width(120.dp)) {
                        GarminSourceLabel(Modifier.testTag(TAG), viaConnectOnly = true)
                    }
                    // The same words at the width the label leaves its text, never cut.
                    val style = MaterialTheme.typography.labelMedium
                    Box(Modifier.width(120.dp - 16.dp - SaltboardSpacing.xxs)) {
                        Text(CONNECT, Modifier.testTag(FULL), style = style)
                    }
                    Text("Data", Modifier.testTag(ONE_LINE), style = style)
                }
            }
        }
        compose.onAllNodesWithText(CONNECT).assertCountEquals(2)
        val label = height(TAG)
        val full = height(FULL)
        assertTrue("one line only: $full px", full > height(ONE_LINE))
        // Wrapped, never cut to the lines of the shorter generic text.
        assertEquals(full, label, 0.5f)
    }

    private fun height(tag: String): Float =
        compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot.height

    private companion object {
        const val TAG = "source"
        const val FULL = "full"
        const val ONE_LINE = "one-line"
        const val CONNECT = "Data via Garmin Connect"
        const val LONG_MODEL = "Forerunner 965 Solar Titanium Edition"
    }
}
