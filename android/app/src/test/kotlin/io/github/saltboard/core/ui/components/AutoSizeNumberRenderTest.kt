// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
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
import org.robolectric.annotation.GraphicsMode

/**
 * [AutoSizeNumber] with native text layout at 100 % and 200 % font (design.md 8: a hero number
 * never truncates): a number that fits keeps its style's size; one too wide for its tile shrinks
 * on one line until it fits, never below the 14 sp minimum, and shows whole. mdpi, so 1 px = 1 dp.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = "en-w400dp-h2000dp-mdpi",
    application = android.app.Application::class,
)
class AutoSizeNumberRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    /** [text] in a tile [widthDp] wide at [fontScale]. */
    private data class Case(val text: String, val widthDp: Int, val fontScale: Float) {
        val tag: String get() = "$text@$widthDp@$fontScale"
    }

    /** The style's font size (sp). */
    private var styleSize = 0f

    private val cases = listOf(1f, 2f).flatMap { scale ->
        listOf(Case(SHORT, WIDE, scale), Case(LONG, NARROW, scale))
    }

    @Test
    fun aNumberThatFitsKeepsItsSizeAndAWideOneShrinksOnOneLine() {
        compose.setContent {
            val density = LocalDensity.current.density
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                styleSize = MaterialTheme.typography.displaySmall.fontSize.value
                Column {
                    cases.forEach { case ->
                        CompositionLocalProvider(
                            LocalDensity provides Density(density, case.fontScale),
                        ) {
                            Box(Modifier.width(case.widthDp.dp).testTag(case.tag)) {
                                AutoSizeNumber(case.text, MaterialTheme.typography.displaySmall)
                            }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        for (scale in listOf(1f, 2f)) {
            val fits = layout(Case(SHORT, WIDE, scale))
            val shrunk = layout(Case(LONG, NARROW, scale))
            assertEquals("font $scale: fits at its size", styleSize, size(fits), 0.01f)
            val shrunkSize = size(shrunk)
            assertTrue("font $scale: a wide one shrinks ($shrunkSize sp)", shrunkSize < styleSize)
            assertTrue("font $scale: never below 14 sp ($shrunkSize sp)", shrunkSize >= 14f)
            for (layout in listOf(fits, shrunk)) {
                assertEquals("font $scale: one line", 1, layout.lineCount)
                assertFalse("font $scale: nothing cut", layout.hasVisualOverflow)
            }
            assertTrue(
                "font $scale: the wide number fits its tile (${shrunk.size.width} px)",
                shrunk.size.width <= NARROW,
            )
        }
    }

    private fun layout(case: Case): TextLayoutResult {
        val node = compose.onNode(
            hasAnyAncestor(hasTestTag(case.tag)) and
                SemanticsMatcher.keyIsDefined(
                    SemanticsActions.GetTextLayoutResult,
                ),
        ).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
        return results.single()
    }

    /** The font size (sp) the text was laid out at. */
    private fun size(layout: TextLayoutResult): Float = layout.layoutInput.style.fontSize.value

    private companion object {
        const val SHORT = "7h 16m"
        const val LONG = "123,456,789"
        const val WIDE = 360
        const val NARROW = 170
    }
}
