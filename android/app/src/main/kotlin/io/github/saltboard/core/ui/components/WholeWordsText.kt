// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.LayoutModifier
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.currentFontScale
import io.github.saltboard.core.ui.inWords
import io.github.saltboard.core.ui.readInWords
import java.util.Locale

/**
 * Text on as many lines as it needs, broken only between words. Where one word is wider than the
 * line (a long German or Russian word at 200 % font on a narrow phone), the text gets smaller until
 * the word fits, never below its size at 100 % font. A layout that asks how narrow it can be hears
 * the width of its widest word, a hyphenated one whole. TalkBack reads a short label in whole words
 * ([readInWords]).
 *
 * @param words what TalkBack reads: [text] itself for a name that a person wrote.
 */
@Composable
fun WholeWordsText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    words: String = text.inWords(),
) = BasicText(
    text = text,
    modifier = modifier.readInWords(text, words).wholeHyphenatedWords(text, style),
    style = style.copy(
        color = color.takeOrElse { style.color.takeOrElse { LocalContentColor.current } },
    ),
    autoSize = WholeWordsSize(
        max = style.fontSize,
        min = (style.fontSize.value / currentFontScale().coerceAtLeast(1f)).sp,
        locale = Format.locale(),
    ),
)

/**
 * At least as wide as the widest word of [text] with a hyphen. The minimum width of a text counts
 * the parts of such a word on their own, but its lines can keep "Фитнес-возраст" together and then
 * end inside it.
 */
@Composable
private fun Modifier.wholeHyphenatedWords(text: String, style: TextStyle): Modifier {
    val words = text.split(' ').filter { '-' in it }
    if (words.isEmpty()) return this
    val measurer = rememberTextMeasurer()
    val width = remember(text, style, measurer) {
        words.maxOf { measurer.measure(it, style, softWrap = false, maxLines = 1).size.width }
    }
    return this then MinIntrinsicWidth(width)
}

/** Answers with [px] where a narrower content would do; it measures and places nothing itself. */
private data class MinIntrinsicWidth(val px: Int) : LayoutModifier {
    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        val placeable = measurable.measure(constraints)
        return layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(
        measurable: IntrinsicMeasurable,
        height: Int,
    ): Int = maxOf(px, measurable.minIntrinsicWidth(height))
}

/** The largest size from [max] down to [min] at which no line ends inside a word of [locale]. */
private data class WholeWordsSize(val max: TextUnit, val min: TextUnit, val locale: Locale) :
    TextAutoSize {
    override fun TextAutoSizeLayoutScope.getFontSize(
        constraints: Constraints,
        text: AnnotatedString,
    ): TextUnit {
        var size = max.value
        while (size > min.value) {
            val layout = performLayout(constraints, text, size.sp)
            if (ChoiceLabelFit.fits(layout, Int.MAX_VALUE, locale)) return size.sp
            size -= SIZE_STEP
        }
        return min
    }
}

/** The step in which a text with a long word gets smaller, sp. */
private const val SIZE_STEP = 1f
