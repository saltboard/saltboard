// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import java.util.Locale

/**
 * Bidirectional-text helpers (docs/ux-i18n.md 2.2).
 *
 * In a right-to-left line a value made of several runs (`5:32 /km`, `7h 05m`, `01:00–01:20`, a
 * signed `−20m`) can be torn apart and reordered by the Unicode bidi algorithm, because digits,
 * slashes, dashes and signs are weak or neutral. [Format] therefore wraps every such composite
 * value in a first-strong isolate (FSI … PDI): the value is laid out as one unit, in its own
 * direction, and never mixes with the sentence around it. Left-to-right languages get the text
 * unchanged, so English and Polish strings (and their tests) carry no invisible characters.
 */
object Bidi {
    /**
     * U+2068 FIRST STRONG ISOLATE: starts an isolate whose direction is its first strong letter.
     */
    const val FSI: Char = '⁨'

    /** U+2069 POP DIRECTIONAL ISOLATE: ends the isolate. */
    const val PDI: Char = '⁩'

    /** U+200F RIGHT-TO-LEFT MARK: an invisible right-to-left letter. */
    private const val RLM: Char = '\u200F'

    /** Languages written right to left (ISO 639; `iw` is Java's old code for Hebrew). */
    private val RTL_LANGUAGES =
        setOf("ar", "fa", "he", "iw", "ur", "ps", "sd", "ug", "yi", "dv", "ckb")

    /** Scripts written right to left (ISO 15924), for locales such as `pa-Arab`. */
    private val RTL_SCRIPTS = setOf("Arab", "Hebr", "Thaa", "Syrc", "Nkoo", "Adlm", "Rohg")

    /**
     * Whether text in [locale] reads right to left. Pure (no Android `TextUtils`), so JVM tests
     * and the share image agree with the screen.
     */
    fun isRtl(locale: Locale): Boolean {
        val script = locale.script
        return if (script.isNotEmpty()) script in RTL_SCRIPTS else locale.language in RTL_LANGUAGES
    }

    /**
     * [text] as one isolated run when [locale] (default: the formatting locale) is right to left;
     * unchanged otherwise, and when it is empty or already isolated.
     */
    fun isolate(text: String, locale: Locale = Format.locale()): String = when {
        text.isEmpty() || !isRtl(locale) -> text
        text.first() == FSI && text.last() == PDI -> text
        else -> "$FSI$text$PDI"
    }

    /**
     * [text], a formatted value, for a place inside a sentence. A value whose letters all read
     * right to left ("٦س ٤٨د") stands between right-to-left marks and not in an isolate: it needs
     * no direction of its own, and Android orders the parts of a deeper level wrongly on a line
     * with a number before it ("آخر ٢٨ ليلة ٦س ٤٨د": `AndroidBidi.directions` steps over the run
     * after each one it has reversed). Any other value is one isolate, as by [isolate].
     */
    fun inSentence(text: String, locale: Locale = Format.locale()): String {
        if (!isRtl(locale)) return text
        val value = strip(text)
        val letters = value.filter(Char::isLetter)
        val rightToLeft = letters.isNotEmpty() && letters.all { letter ->
            val direction = Character.getDirectionality(letter)
            direction == Character.DIRECTIONALITY_RIGHT_TO_LEFT ||
                direction == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC
        }
        return if (rightToLeft) "$RLM$value$RLM" else isolate(value, locale)
    }

    /** [text] without the isolate marks [isolate] adds (for parsing, comparisons and tests). */
    fun strip(text: String): String = text.filterNot { it == FSI || it == PDI }
}
