// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.i18n

import android.graphics.Paint
import android.graphics.Rect
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.Typography
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextStyle
import io.github.saltboard.R
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.components.SaltboardTopAppBar
import io.github.saltboard.core.ui.theme.SaltboardSystemTypography
import io.github.saltboard.core.ui.theme.mapRoles
import io.github.saltboard.core.ui.theme.typographyFor
import io.github.saltboard.core.ui.theme.usesSystemFont
import io.github.saltboard.core.ui.unbroken
import io.github.saltboard.testing.HAS_LAYOUT
import io.github.saltboard.testing.InWindow
import io.github.saltboard.testing.ShippedLanguageRule
import io.github.saltboard.testing.WindowSize
import io.github.saltboard.testing.assertNoProblems
import io.github.saltboard.testing.isInside
import io.github.saltboard.testing.textLayout
import io.github.saltboard.testing.textProblems
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Sinhala and Tamil in the real system fonts (docs/ux-i18n.md 2.4): every letter of the strings has
 * a glyph, and the lines of every text style are high enough for the vowel signs above and below
 * the letters, so those of two lines never touch, nor the edge of a top bar.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class TallScriptTextTest(private val language: String) {
    private val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(ShippedLanguageRule(language)).around(compose)

    private val words: Set<String> by lazy {
        val folder = listOf(File("src/main/res"), File("app/src/main/res"))
            .first { it.isDirectory }.resolve("values-$language")
        val factory = DocumentBuilderFactory.newInstance()
        folder.listFiles().orEmpty().flatMap {
            factory.newDocumentBuilder().parse(it).documentElement.textContent.split(SPACE)
        }.filter { it.isNotEmpty() }.toSet()
    }

    @Test
    fun everyLetterHasAGlyph() {
        val paint = Paint()
        val missing = words.flatMap { word -> word.codePoints().toArray().toList() }.toSet()
            .filterNot { it == JOINER }
            .map { String(Character.toChars(it)) }
            .filterNot(paint::hasGlyph)
        assertEquals(emptyList<String>(), missing)
    }

    @Test
    fun theSignsOfTwoLinesNeverTouch() {
        val paint = Paint().apply { textSize = SIZE }
        val bounds = words.map { word ->
            Rect().also { paint.getTextBounds(word, 0, word.length, it) }
        }
        val needed = (bounds.maxOf { it.bottom } - bounds.minOf { it.top }) / SIZE
        assertTrue("the fonts were measured: $needed", needed > 1f)
        val locale = Locale.forLanguageTag(language)
        assertTrue(usesSystemFont(locale))
        val low = styles(typographyFor(locale))
            .filter { it.lineHeight.value / it.fontSize.value < needed }
            .map { "${it.fontSize}/${it.lineHeight}" }
        assertEquals("lines lower than $needed", emptyList<String>(), low)
        assertTrue(
            "M3's own lines are too low",
            styles(SaltboardSystemTypography).any {
                it.lineHeight.value / it.fontSize.value < needed
            },
        )
    }

    /** Noto Sans Sinhala has a no-break space far wider than its space. */
    @Test
    fun aHeldSpaceIsAsWideAsAPlainOne() {
        val paint = Paint().apply { textSize = SIZE }
        val value = Format.duration(4_740)
        assertTrue(value, ' ' in value)
        assertEquals(value, paint.measureText(value), paint.measureText(unbroken(value)), 1f)
        if (language == "si") {
            val wide = paint.measureText(value.replace(' ', '\u00A0'))
            assertTrue("a no-break space is wider: $wide", wide > paint.measureText(value) + 1f)
        }
    }

    /**
     * The bar of the Share screen, whose title has two lines, and that of Settings, with its badge.
     */
    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    fun aTopBarHoldsTheSignsOfItsTitleAt200PercentFont() {
        val titles = listOf(R.string.share_title, R.string.settings_title)
            .map(compose.activity::getString)
        compose.setContent {
            InWindow(WindowSize(360, 2f)) {
                Box(Modifier.testTag(titles[0])) { TopAppBar(title = { Text(titles[0]) }) }
                Box(Modifier.testTag(titles[1])) {
                    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
                    SaltboardTopAppBar(titles[1], onBack = {}, scroll)
                }
            }
        }
        compose.waitForIdle()
        // The bar of Settings has its title twice: the large one and the one it collapses to.
        titles.zip(listOf(1, 2)).forEach { (title, count) ->
            val bar = compose.onNodeWithTag(title).fetchSemanticsNode()
            val nodes = compose.onAllNodes(hasText(title) and HAS_LAYOUT, useUnmergedTree = true)
                .fetchSemanticsNodes()
            assertEquals(title, count, nodes.size)
            nodes.forEach { node ->
                assertTrue("$title in its bar", node.isInside(bar))
                assertNoProblems(node.textProblems(language))
                assertHoldsItsInk(title, node)
            }
        }
    }

    /** The letters of [title], with the signs above and below them, lie inside [node]. */
    private fun assertHoldsItsInk(title: String, node: SemanticsNode) {
        val layout = node.textLayout()
        val size = with(layout.layoutInput) { density.run { style.fontSize.toPx() } }
        val paint = Paint().apply { textSize = size }
        val ink = Rect().also { paint.getTextBounds(title, 0, title.length, it) }
        val top = layout.getLineBaseline(0) + ink.top
        val bottom = layout.getLineBaseline(layout.lineCount - 1) + ink.bottom
        assertTrue("$title: $top above its box", top >= 0)
        assertTrue("$title: $bottom below ${node.size}", bottom <= node.size.height)
    }

    /** All 30 styles of [typography]. */
    private fun styles(typography: Typography): List<TextStyle> {
        val styles = mutableListOf<TextStyle>()
        val keep = { style: TextStyle -> style.also { styles += it } }
        typography.mapRoles(heading = keep, body = keep, label = keep)
        return styles
    }

    companion object {
        private const val SIZE = 100f

        /** U+200D, which joins letters and draws nothing. */
        private const val JOINER = 0x200D
        private val SPACE = Regex("\\s+")

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun languages(): List<Array<Any>> = listOf(arrayOf<Any>("si"), arrayOf<Any>("ta"))
    }
}
