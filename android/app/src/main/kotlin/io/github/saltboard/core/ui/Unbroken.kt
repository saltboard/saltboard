// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

/**
 * [value], a formatted number with its unit, with its parts held together in a sentence: on one
 * line and in their order ([Bidi.inSentence]). No-break spaces do that where words are parted by
 * spaces; Chinese, Japanese and Korean lines may end between any two characters ("1時 / 間11分"), so there
 * a joiner without a width stands between all of them. One stands after a slash, too,
 * where a line may end in any language ("km/ / h"), and with a plain space behind a Sinhala letter,
 * as the no-break space of Noto Sans Sinhala is far wider ("පැ 1 මිනි 19"). For the eye only: TalkBack
 * reads the plain value.
 */
fun unbroken(value: String): String {
    val spaced = value.replace(' ', NO_BREAK_SPACE)
    val joined = spaced.any(::endsLinesAnywhere)
    val held = if (joined) spaced.toList().joinToString(JOINER) else spaced.replace("/", "/$JOINER")
    return Bidi.inSentence(held.replace(SINHALA_NO_BREAK_SPACE, " $JOINER"))
}

/**
 * [label], which ends in a unit with a slash, with that unit held together as by [unbroken]: a
 * header "Pace /100 yd" may only break before "/100 yd". A line never ends before a slash of its own
 * accord, not even after a space, so a space without a width stands there and allows it. Unchanged
 * without a slash.
 */
fun unbrokenUnit(label: String): String {
    val slash = label.indexOf('/')
    if (slash < 0) return label
    val unit = label.lastIndexOf(' ', slash) + 1
    val held = unbroken(label.substring(unit))
    val before = if (unit > 0 && held.startsWith('/')) BREAK else ""
    return label.substring(0, unit) + before + held
}

/** Whether a line may end before and after [char], as in Chinese, Japanese and Korean. */
private fun endsLinesAnywhere(char: Char): Boolean =
    Character.UnicodeScript.of(char.code) in SCRIPTS_THAT_END_LINES

private val SCRIPTS_THAT_END_LINES = setOf(
    Character.UnicodeScript.HAN,
    Character.UnicodeScript.HIRAGANA,
    Character.UnicodeScript.KATAKANA,
    Character.UnicodeScript.HANGUL,
)

private const val NO_BREAK_SPACE = '\u00A0'

/** A no-break space behind a Sinhala letter or sign, which is drawn in the font of that letter. */
private val SINHALA_NO_BREAK_SPACE = Regex("(?<=[\u0D80-\u0DFF])\u00A0")

/**
 * U+FEFF, in the line breaking class of the word joiner (U+2060). Unlike that one it is also known
 * to the `java.text.BreakIterator` of the JVM, with which the tests measure the narrowest width.
 */
private const val JOINER = "\uFEFF"

/** U+200B, a space without a width: a line may end here. */
private const val BREAK = "\u200B"
