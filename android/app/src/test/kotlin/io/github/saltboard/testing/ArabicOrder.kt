// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.testing

import androidx.compose.ui.text.TextLayoutResult

/** The middle of the character at [offset], in px from the left. */
fun TextLayoutResult.x(offset: Int): Float = getBoundingBox(offset).center.x

/**
 * The Arabic words and numbers that do not stand to the left of the one before on their line: a
 * line is drawn in its reading order, from right to left, when there is none.
 */
fun TextLayoutResult.outOfArabicOrder(): List<String> {
    val text = layoutInput.text.text
    return TOKEN.findAll(text).toList().zipWithNext().filter { (before, next) ->
        val arabic = listOf(before, next).none { it.value.contains(LATIN) }
        val sameLine = getLineForOffset(before.range.first) == getLineForOffset(next.range.first)
        arabic && sameLine && x(next.range.first) >= x(before.range.first)
    }.map { (before, next) -> "\"${before.value}\" then \"${next.value}\" in \"$text\"" }
}

/** A number or time of day with its separators, or a word. */
private val TOKEN = Regex("""\p{Nd}(?:[\p{Nd}٫٬.,،:]*\p{Nd})?|\p{L}[\p{L}\p{M}]*""")
private val LATIN = Regex("""\p{IsLatin}""")
