// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.FormatSymbols
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.units.UnitSymbols
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The Sleep card's stage legend with native text layout on a 360 dp phone at 100 % font (four
 * columns) and 200 % font (2 × 2), in the languages whose durations are longest: every stage
 * duration shows its hours and its minutes whole, inside its card, never cut (#178: Japanese
 * showed "1時間" for "1時間 11分"). Synthetic night: 1 h 11 min deep, 3 h 46 min light, 1 h 23 min
 * REM, 22 min awake; mdpi, so 1 px = 1 dp.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class SleepStageLegendRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val sleep = SleepModel(
        score = 82,
        qualifier = "GOOD",
        scoreTrend = null,
        sleepSeconds = 23_400,
        deepSeconds = 4_260,
        lightSeconds = 13_560,
        remSeconds = 4_980,
        awakeSeconds = 1_320,
    )

    @Test
    @Config(qualifiers = "ja-ldltr-w360dp-h2000dp-mdpi")
    fun japanese() = assertDurationsWhole(hour = "時間")

    @Test
    @Config(qualifiers = "b+zh+Hans+CN-ldltr-w360dp-h2000dp-mdpi")
    fun simplifiedChinese() = assertDurationsWhole(hour = "小时")

    @Test
    @Config(qualifiers = "b+zh+Hant+TW-ldltr-w360dp-h2000dp-mdpi")
    fun traditionalChinese() = assertDurationsWhole(hour = "小時")

    @Test
    @Config(qualifiers = "ru-ldltr-w360dp-h2000dp-mdpi")
    fun russian() = assertDurationsWhole(hour = "ч")

    @Test
    @Config(qualifiers = "de-ldltr-w360dp-h2000dp-mdpi")
    fun german() = assertDurationsWhole(hour = "h")

    @Test
    @Config(qualifiers = "ar-ldrtl-w360dp-h2000dp-mdpi")
    fun arabic() = assertDurationsWhole(hour = "س")

    @Test
    fun theLegendSplitsADurationIntoItsHoursAndMinutes() {
        assertEquals(listOf("1h", "11m"), stageDurationParts(4_260))
        assertEquals(listOf("22m"), stageDurationParts(1_320))
        assertEquals(listOf("3h", "46m"), stageDurationParts(13_560))
    }

    @Test
    fun durationsRoundToTheNearestMinuteOnce() {
        assertEquals(1L to 11L, sleepHoursMinutes(4_260))
        assertEquals(1L to 0L, sleepHoursMinutes(3_570))
        assertEquals(0L to 1L, sleepHoursMinutes(89))
        assertEquals(0L to 0L, sleepHoursMinutes(29))
    }

    @After
    fun tearDown() {
        FormatSymbols.use()
        UnitSymbols.use(emptyMap())
    }

    /** Renders the card at each font scale; [hour] = the language's hour symbol. */
    private fun assertDurationsWhole(hour: String) {
        // The language's "h" and "min" (時間, 分 in Japanese), as MainActivity loads them.
        FormatSymbols.load(RuntimeEnvironment.getApplication().resources)
        assertTrue(
            "the hours read in the language: ${stageDurationParts(4_260)}",
            stageDurationParts(4_260).first().contains(hour),
        )
        compose.setContent { Cards() }
        compose.waitForIdle()
        val stages =
            listOf(sleep.deepSeconds, sleep.lightSeconds, sleep.remSeconds, sleep.awakeSeconds)
        for (seconds in stages) {
            val expected = if (seconds >= 3_600) 2 else 1
            val count = stageDurationParts(seconds).size
            assertEquals("hours and minutes of $seconds s", expected, count)
        }
        val parts = stages.flatMap { stageDurationParts(it) }
        for (scale in FONT_SCALES) {
            val card = compose.onNodeWithTag("card$scale").fetchSemanticsNode().boundsInRoot
            parts.forEach { assertPartWhole(it, scale, card) }
        }
    }

    /** The card between the gutters of a 360 dp phone, once per font scale. */
    @Composable
    private fun Cards() {
        val density = LocalDensity.current.density
        Column {
            FONT_SCALES.forEach { scale ->
                CompositionLocalProvider(LocalDensity provides Density(density, scale)) {
                    SaltboardTheme(darkTheme = false, dynamicColor = false) {
                        Box(
                            Modifier
                                .width(360.dp)
                                .padding(horizontal = SaltboardSpacing.gutter)
                                .testTag("card$scale"),
                        ) { SleepCard(sleep) }
                    }
                }
            }
        }
    }

    /** [part] of a duration is shown in the card at [scale], on one line, uncut, inside [card]. */
    private fun assertPartWhole(part: String, scale: Float, card: Rect) {
        val nodes = compose.onAllNodes(
            hasText(part) and hasAnyAncestor(hasTestTag("card$scale")),
            useUnmergedTree = true,
        ).fetchSemanticsNodes()
        assertTrue("font $scale: \"$part\" is shown", nodes.isNotEmpty())
        for (node in nodes) {
            val results = mutableListOf<TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
            val layout = results.single()
            assertEquals("font $scale: \"$part\" on one line", 1, layout.lineCount)
            // Laid out on one unbroken line (softWrap = false), so its own width says whether
            // the box shows all of it.
            val needed = layout.multiParagraph.intrinsics.maxIntrinsicWidth
            assertTrue(
                "font $scale: \"$part\" is cut (${layout.size.width} < $needed px)",
                layout.size.width + 0.5f >= needed,
            )
            val bounds = node.boundsInRoot
            assertTrue(
                "font $scale: \"$part\" inside the card ($bounds, $card)",
                bounds.left >= card.left - 0.5f && bounds.right <= card.right + 0.5f,
            )
        }
    }

    private companion object {
        val FONT_SCALES = listOf(1f, 2f)
    }
}
