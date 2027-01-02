// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.spoken

import android.content.res.Resources
import io.github.saltboard.R
import io.github.saltboard.core.units.MeasureUnit
import io.github.saltboard.qa.QaRequest
import io.github.saltboard.spoken.ReaderNode.Flag
import io.github.saltboard.testing.Abbreviations
import java.time.DayOfWeek
import java.time.format.TextStyle

/** What holds for every stop of every screen in every language. */
internal enum class SpokenRule(val says: String) {
    Sign("a sign that a voice reads as a word or leaves out"),
    Range("a dash or a tilde for “to”"),
    Abbreviation("an abbreviation that has whole words"),
    Unit("a unit as a symbol, which has whole words"),
    Name("a name that a voice reads as one odd word"),
    Twice("the same twice"),
    Nameless("can be tapped and has no name"),
    Decoration("a stop without anything to say"),
    Unheard("a description that is not heard, because the written text is read"),
    Renamed("a tap gives its own button a new name, which is read before the news"),
    StrayAction("an action that the menu of no stop lists"),
}

/** [stop] breaks [rule] with [what]. */
internal data class SpokenProblem(val rule: SpokenRule, val what: String, val stop: SpokenStop) {
    override fun toString(): String = "${rule.name}: ${rule.says}: “$what” in “${stop.spoken}”"
}

/** The rules for the stops of a screen in [language], whose [resources] the app uses. */
internal class SpokenRules(private val language: String, private val resources: Resources) {
    private val folder = when (language) {
        "en" -> "values"
        "pt-BR", "pt-PT" -> "values-pt"
        "zh-Hans", "zh-Hant" -> "values-b+${language.replace('-', '+')}"
        else -> "values-$language"
    }

    private val units: List<String> = (
        MeasureUnit.entries.map { it.symbol } + UNITS.map(resources::getString)
        ).distinct().filter { ABBREVIATED.containsMatchIn(it) }

    private val weekday = DayOfWeek.entries.joinToString("|", "(?:", ")") {
        Regex.escape(it.getDisplayName(TextStyle.SHORT, QaRequest.systemLocale(language)))
    }

    fun problems(screen: SpokenScreen): List<SpokenProblem> = screen.stops.flatMap { stop ->
        val spoken = stop.spoken
        fun List<String>.breaking(rule: SpokenRule) = map { SpokenProblem(rule, it, stop) }
        SIGN.findAll(spoken).map { it.value }.distinct().toList().breaking(SpokenRule.Sign) +
            listOfNotNull(RANGE.find(spoken)?.value).breaking(SpokenRule.Range) +
            abbreviations(spoken).breaking(SpokenRule.Abbreviation) +
            units.filter { spoken.hasUnit(it) }.breaking(SpokenRule.Unit) +
            NAMES[language].orEmpty().filter { it in spoken }.breaking(SpokenRule.Name) +
            twice(stop).breaking(SpokenRule.Twice) +
            listOf("").filter { stop.isNameless() }.breaking(SpokenRule.Nameless) +
            listOf("").filter { stop.isDecoration() }.breaking(SpokenRule.Decoration) +
            stop.unread.mapNotNull { it.description }.breaking(SpokenRule.Unheard) +
            stop.strayActions.breaking(SpokenRule.StrayAction)
    }

    /** What is read after a step: the same rules, and no new name before the news (#541). */
    fun problems(change: SpokenChange): List<SpokenProblem> =
        change.shown?.let(::problems).orEmpty() +
            listOfNotNull(change.renamed).filter { change.said.size > 1 }
                .map { SpokenProblem(SpokenRule.Renamed, it.words, it) }

    private fun SpokenStop.isNameless() =
        Flag.Clickable in node && Flag.AtSide !in node && words.none(Char::isLetterOrDigit)

    private fun SpokenStop.isDecoration() =
        Flag.Clickable !in node && spoken.none(Char::isLetterOrDigit)

    private fun String.hasUnit(symbol: String) =
        Regex("""\d\p{Z}*${Regex.escape(symbol)}(?![\p{L}\p{M}])""").containsMatchIn(this)

    private fun abbreviations(spoken: String): List<String> =
        withoutWeekdays(spoken).split(", ", ". ")
            .flatMap { Abbreviations.inText(folder, it) }.distinct()

    /**
     * [text] without the short names of its weekdays, alone between two commas or as a range: they
     * come from the date formats and can look like a label ("śr." is also Polish for Wednesday).
     */
    private fun withoutWeekdays(text: String): String =
        // The spaces around the dash of a range are not the usual ones.
        text.replace(Regex("""$weekday\p{Z}*\p{Pd}\p{Z}*$weekday"""), "")
            .split(", ").filterNot { it.matches(Regex(weekday)) }.joinToString(", ")

    /**
     * A part that starts as an earlier one of the stop, and the same words twice in a row. A title
     * of one word can start the sentence under it: "Maps, Maps are loaded from".
     */
    private fun twice(stop: SpokenStop): List<String> {
        val parts = stop.texts.filter { ' ' in it }
        val again = parts.filterIndexed { i, text ->
            parts.drop(i + 1).any { it.startsWith(text, ignoreCase = true) }
        }
        val inRow = stop.spoken.split(", ", ". ", ": ").zipWithNext()
            .filter { (a, b) -> a.any(Char::isLetter) && a.equals(b, ignoreCase = true) }
            .map { it.first }
        return (again + inRow).distinct()
    }

    private companion object {
        /**
         * Signs of the written text. A "/" between two numbers is a date. The percent sign is not
         * here: voices read it as the word it stands for. Nor is a dash between two sentences.
         */
        val SIGN = Regex("""[·•|→←↑↓▲▼≈±×*#_<>=]|(?<!\p{Nd}\p{Cf}?)/|/(?!\p{Nd})""")

        /** From one number, day or month to another. */
        val RANGE = Regex("""[\p{L}\p{N}.)]+[\p{Z}\p{Cf}]*[–~][\p{Z}\p{Cf}]*[\p{L}\p{N}(]+""")

        /** Names that a voice of the language was heard to read wrong. */
        val NAMES = mapOf("en" to listOf("VO2max"))

        /** A symbol of letters that is no word: the scripts of China and Japan write words. */
        val ABBREVIATED = Regex("""[\p{IsLatin}\p{IsCyrillic}°]""")

        val UNITS = listOf(
            R.string.unit_bpm,
            R.string.unit_ms,
            R.string.unit_kcal,
            R.string.unit_min,
            R.string.unit_h,
            R.string.unit_vo2max,
            R.string.unit_spm,
            R.string.unit_rpm,
        )
    }
}
