// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.testing

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.FormatSymbols
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.feature.metricdetail.ChoiceLabelFit
import io.github.saltboard.navigation.ShortNavBarLabelsRenderTest
import io.github.saltboard.qa.QaRequest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.rules.TestRule
import org.junit.runners.model.Statement
import org.robolectric.RuntimeEnvironment

/*
 * Cards in windows of several widths and font sizes in one composition, measured in the real fonts:
 * the harness of the tests that say no text of a card is ever cut.
 */

/** A window [widthDp] wide at [fontScale]; its text is the tag of what is shown in it. */
data class WindowSize(val widthDp: Int, val fontScale: Float) {
    /** Any node inside this window. */
    fun holds(): SemanticsMatcher = hasAnyAncestor(hasTestTag(toString()))
}

/** Sets the phone's language and direction before the activity of a compose rule starts. */
fun phoneLanguage(language: String) = TestRule { base, _ ->
    object : Statement() {
        override fun evaluate() {
            RuntimeEnvironment.setQualifiers(ShortNavBarLabelsRenderTest.qualifiers(language))
            base.evaluate()
        }
    }
}

/** Shows [content] once per size of [sizes] between the gutters of a window of that size. */
fun ComposeContentTestRule.showInWindows(
    language: String,
    sizes: List<WindowSize>,
    content: @Composable () -> Unit,
) {
    AppLocale.load(
        FakeAppLanguage(system = listOf(QaRequest.systemLocale(language).toLanguageTag())),
    )
    FormatSymbols.load(RuntimeEnvironment.getApplication().resources)
    setContent {
        Column(Modifier.testTag(ROOT).verticalScroll(rememberScrollState())) {
            sizes.forEach { InWindow(it, content) }
        }
    }
    onNodeWithTag(ROOT).assertExists()
    waitForIdle()
}

/** Undoes what [showInWindows] loaded. */
fun unloadLanguage() {
    AppLocale.unload()
    FormatSymbols.use()
}

@Composable
private fun InWindow(size: WindowSize, content: @Composable () -> Unit) {
    val density = LocalDensity.current.density
    CompositionLocalProvider(
        LocalDensity provides Density(density, size.fontScale),
        LocalWindowInfo provides Window((size.widthDp * density).toInt()),
    ) {
        SaltboardTheme(darkTheme = false, dynamicColor = false) {
            Column(
                Modifier
                    .testTag(size.toString())
                    .requiredWidth(size.widthDp.dp)
                    .padding(horizontal = SaltboardSpacing.gutter),
            ) { content() }
        }
    }
}

private class Window(widthPx: Int) : WindowInfo {
    override val isWindowFocused: Boolean = true
    override val containerSize: IntSize = IntSize(widthPx, 2 * widthPx)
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
