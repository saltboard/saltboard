// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.me

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import io.github.saltboard.testing.HAS_LAYOUT
import io.github.saltboard.testing.ShippedLanguageRule
import io.github.saltboard.testing.WindowSize
import io.github.saltboard.testing.showInWindows
import io.github.saltboard.testing.textLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Every Arabic line of the changes and the references is drawn in its reading order, from right to
 * left: hours, their sign, minutes, their sign, and the sign of a difference before its number.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class MeArabicOrderTest {
    private val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(ShippedLanguageRule("ar")).around(compose)

    @Test
    fun valuesKeepTheirOrderInEveryRow() {
        compose.showInWindows(listOf(WindowSize(360, 1f), WindowSize(600, 1f))) {
            Column {
                MeChangesCard(MeSamples.changes, onOpen = { _, _ -> })
                BelowReferenceCard(MeSamples.belowReference, onOpen = { _, _ -> })
            }
        }
        val layouts = compose.onAllNodes(HAS_LAYOUT, useUnmergedTree = true)
            .fetchSemanticsNodes().map { it.textLayout() }
        assertEquals("problems", emptyList<String>(), layouts.flatMap { it.outOfOrder() })
        val differences = layouts.filter { MINUS in it.text && it.text.any(Char::isLetter) }
        assertEquals("the sleep in two windows", 2, differences.size)
        differences.forEach {
            val number = it.text.indexOfFirst(Char::isDigit)
            assertTrue(it.text, it.x(it.text.indexOf(MINUS)) > it.x(number))
        }
    }

    private val TextLayoutResult.text: String get() = layoutInput.text.text

    private fun TextLayoutResult.x(offset: Int): Float = getBoundingBox(offset).center.x

    /** The Arabic words and numbers that do not stand to the left of the one before on their line. */
    private fun TextLayoutResult.outOfOrder(): List<String> =
        TOKEN.findAll(text).toList().zipWithNext().filter { (before, next) ->
            val arabic = listOf(before, next).none { it.value.contains(LATIN) }
            val sameLine =
                getLineForOffset(before.range.first) == getLineForOffset(next.range.first)
            arabic && sameLine && x(next.range.first) >= x(before.range.first)
        }.map { (before, next) -> "\"${before.value}\" then \"${next.value}\" in \"$text\"" }

    private companion object {
        const val MINUS = '\u2212'

        /** A number with its separators, or a word. */
        val TOKEN = Regex("""\p{Nd}(?:[\p{Nd}٫٬.,،]*\p{Nd})?|\p{L}[\p{L}\p{M}]*""")
        val LATIN = Regex("""\p{IsLatin}""")
    }
}
