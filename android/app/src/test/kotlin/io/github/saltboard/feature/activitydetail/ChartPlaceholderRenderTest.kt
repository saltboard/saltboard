// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.SaltboardSizes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A details chart placeholder has the height of the real chart card it stands in for, note line
 * included, also when the note wraps (360 dp, 200 % font, a long translation), so nothing moves
 * when the details arrive. Rendered on Android 12 (API 31, the minSdk); synthetic text only.
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [31],
    application = android.app.Application::class,
    qualifiers = "w360dp-h640dp-mdpi",
)
class ChartPlaceholderRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun withoutANoteTheHeightsMatch() {
        show(fontScale = 1f) {
            Real(note = null)
            Placeholder(note = null)
        }
        assertEquals(height(REAL), height(PLACEHOLDER))
    }

    @Test
    fun withAOneLineNoteTheHeightsMatch() {
        show(fontScale = 1f) {
            Real(note = SHORT_NOTE)
            Placeholder(note = SHORT_NOTE)
        }
        assertEquals(height(REAL), height(PLACEHOLDER))
    }

    @Test
    fun aLongNoteAtTwiceTheFontSizeKeepsTheHeightsEqual() {
        show(fontScale = 2f) {
            Real(note = LONG_NOTE)
            Placeholder(note = LONG_NOTE)
        }
        assertEquals(height(REAL), height(PLACEHOLDER))
    }

    /**
     * A note of several lines: the line break makes the second line certain whatever the test
     * fonts measure, and the placeholder lays out the same text, so it grows with it.
     */
    @Test
    fun aNoteOfSeveralLinesKeepsTheHeightsEqual() {
        show(fontScale = 2f) {
            Real(note = TWO_LINE_NOTE)
            Placeholder(note = TWO_LINE_NOTE)
            Box(Modifier.testTag(ONE_LINE)) { ChartCard(TITLE, SHORT_NOTE) { Chart() } }
        }
        assertTrue("two lines are taller than one", height(REAL) > height(ONE_LINE))
        assertEquals(height(REAL), height(PLACEHOLDER))
    }

    private fun show(fontScale: Float, content: @Composable () -> Unit) {
        compose.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale)) {
                MaterialTheme {
                    // Scrollable: the cards never share the window's height.
                    Column(Modifier.width(360.dp).verticalScroll(rememberScrollState())) {
                        content()
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    @Composable
    private fun Real(note: String?) {
        Box(Modifier.testTag(REAL)) { ChartCard(TITLE, note) { Chart() } }
    }

    @Composable
    private fun Placeholder(note: String?) {
        Box(Modifier.testTag(PLACEHOLDER)) { ChartPlaceholder("Loading chart", TITLE, note) }
    }

    /** Stands in for the line chart, which is exactly [SaltboardSizes.chartOnDetail] tall. */
    @Composable
    private fun Chart() {
        Box(Modifier.fillMaxWidth().height(SaltboardSizes.chartOnDetail))
    }

    private fun height(tag: String): Int =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().size.height

    private companion object {
        const val REAL = "real"
        const val PLACEHOLDER = "placeholder"
        const val ONE_LINE = "one-line"
        const val TITLE = "Heart rate"
        const val SHORT_NOTE = "Runs shaded"
        const val LONG_NOTE = "Wrist heart rate in water is often too low or too high · " +
            "The shaded areas mark the single runs of this session"
        const val TWO_LINE_NOTE = "Wrist heart rate in water is often too low or too high\n" +
            "The shaded areas mark the single runs of this session"
    }
}
