// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.testing

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.feature.metricdetail.ChoiceLabelFit
import io.github.saltboard.qa.QaRequest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

/*
 * What the tests need that say no text of a card is ever cut: cards in windows of several widths and
 * font sizes in one composition, and the check of each text in the real fonts. The language comes
 * from [ShippedLanguageRule].
 */

/** Any node inside this window of [showInWindows]. */
fun WindowSize.holds(): SemanticsMatcher = hasAnyAncestor(hasTestTag(toString()))

/** Shows [content] once per size of [sizes] between the gutters of a window of that size. */
fun ComposeContentTestRule.showInWindows(
    sizes: List<WindowSize>,
    content: @Composable () -> Unit,
) {
    setContent {
        Column(Modifier.testTag(ROOT).verticalScroll(rememberScrollState())) {
            sizes.forEach { size ->
                InWindow(size) {
                    Column(Modifier.padding(horizontal = SaltboardSpacing.gutter)) { content() }
                }
            }
        }
    }
    onNodeWithTag(ROOT).assertExists()
    waitForIdle()
}

private const val ROOT = "root"

/** A node that draws text. */
val HAS_LAYOUT: SemanticsMatcher =
    SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult)

fun SemanticsNode.textLayout(): TextLayoutResult {
    val layouts = mutableListOf<TextLayoutResult>()
    config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
    return layouts.single()
}

/** Whether this node lies inside [outer] on all sides. */
fun SemanticsNode.isInside(outer: SemanticsNode): Boolean {
    val (x, y) = positionInRoot - outer.positionInRoot
    return x >= 0 && y >= 0 && x + size.width <= outer.size.width &&
        y + size.height <= outer.size.height
}

/**
 * Fails unless this text shows whole: every line and its full width in the text's own size, broken
 * only between the words of [language].
 */
fun SemanticsNode.assertTextIsWhole(where: String, language: String) {
    val layout = textLayout()
    val what = "$where: \"${layout.layoutInput.text}\""
    val lines = 0 until layout.lineCount
    val width = lines.maxOf { layout.getLineRight(it) - layout.getLineLeft(it) }
    assertFalse("$what drops lines", layout.multiParagraph.didExceedMaxLines)
    assertTrue("$what: $width in $size", width <= size.width + 0.5f)
    assertTrue(
        "$what: ${layout.multiParagraph.height} in $size",
        layout.multiParagraph.height <= size.height + 0.5f,
    )
    assertTrue(
        "$what breaks inside a word: " + lines.map {
            layout.layoutInput.text.substring(layout.getLineStart(it), layout.getLineEnd(it))
        },
        ChoiceLabelFit.fits(layout, Int.MAX_VALUE, QaRequest.systemLocale(language)),
    )
}
