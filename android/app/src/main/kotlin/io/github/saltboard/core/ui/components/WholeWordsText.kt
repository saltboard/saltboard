// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.currentFontScale
import java.util.Locale

/**
 * Text on as many lines as it needs, broken only between words. Where one word is wider than the
 * line (a long German or Russian word at 200 % font on a narrow phone), the text gets smaller until
 * the word fits, never below its size at 100 % font.
 */
@Composable
fun WholeWordsText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
) = BasicText(
    text = text,
    modifier = modifier,
    style = style.copy(
        color = color.takeOrElse { style.color.takeOrElse { LocalContentColor.current } },
    ),
    autoSize = WholeWordsSize(
        max = style.fontSize,
        min = (style.fontSize.value / currentFontScale().coerceAtLeast(1f)).sp,
        locale = Format.locale(),
    ),
)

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
