// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.testing

import android.content.Context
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
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import io.github.saltboard.core.ui.components.ChoiceLabelFit
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.qa.QaRequest
import org.junit.Assert.assertEquals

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

/** How this node lays out its text; fails when it has no layout or several. */
fun SemanticsNode.textLayout(): TextLayoutResult =
    checkNotNull(textLayoutOrNull()) { "not exactly one text layout: $config" }

/** [textLayout], or null when this node has no layout or several. */
fun SemanticsNode.textLayoutOrNull(): TextLayoutResult? {
    val layouts = mutableListOf<TextLayoutResult>()
    val _ = config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
    return layouts.singleOrNull()
}

/** Measures texts outside a composition, in the language the test has set. */
fun textMeasurer(context: Context, density: Density, direction: LayoutDirection) = TextMeasurer(
    createFontFamilyResolver(context),
    LocaleList(android.os.LocaleList.getDefault().toLanguageTags()),
    density,
    direction,
)

/** Whether this node lies inside [outer] on all sides. */
fun SemanticsNode.isInside(outer: SemanticsNode): Boolean {
    val (x, y) = positionInRoot - outer.positionInRoot
    return x >= 0 && y >= 0 && x + size.width <= outer.size.width &&
        y + size.height <= outer.size.height
}

/**
 * What keeps this text from showing whole, empty when nothing does: every line and its full width in
 * the text's own size, broken only between the words of [language].
 */
fun SemanticsNode.textProblems(language: String): List<String> {
    val layout = textLayout()
    val text = layout.layoutInput.text
    val lines = 0 until layout.lineCount
    val width = lines.maxOf { layout.getLineRight(it) - layout.getLineLeft(it) }
    val height = layout.multiParagraph.height
    val split = lines.map { text.substring(layout.getLineStart(it), layout.getLineEnd(it)) }
    return listOfNotNull(
        "drops lines".takeIf { layout.multiParagraph.didExceedMaxLines },
        "is $width wide in $size".takeIf { width > size.width + 1f },
        "is $height high in $size".takeIf { height > size.height + 0.5f },
        "breaks inside a word: $split".takeUnless {
            ChoiceLabelFit.fits(layout, Int.MAX_VALUE, QaRequest.systemLocale(language))
        },
    ).map { "\"$text\" $it" }
}

/** Fails with all [problems] at once, so one run shows every text to look at. */
fun assertNoProblems(problems: List<String>) =
    assertEquals("", problems.distinct().joinToString("\n"))
