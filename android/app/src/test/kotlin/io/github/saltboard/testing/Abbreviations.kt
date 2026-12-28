// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.testing

/**
 * The abbreviations of the app's labels that each language has a whole word for, by the folder of
 * its strings (docs/ux-i18n.md 4). TalkBack never reads one of them: a label with one has a pair in
 * `R.array.spoken_labels`. A new abbreviation of a label goes into this list. Unit symbols have
 * their own spoken forms (`UnitsText.kt`) and are not listed, except the kilocalories, which the
 * name of a metric holds.
 */
object Abbreviations {
    val BY_FOLDER: Map<String, List<String>> = mapOf(
        "values" to listOf(
            "Avg", "avg", "Max", "max", "Min", "HR", "Elev.", "Dist.", "approx.", "temp", "vs",
            "kcal",
        ),
        "values-ar" to emptyList(),
        "values-b+zh+Hans" to emptyList(),
        "values-b+zh+Hant" to emptyList(),
        "values-de" to listOf(
            "Ø", "Max.", "max.", "Min.", "min.", "HF", "Geschw.", "Dist.", "ca.", "ggü.",
            "Wassertemp.", "Std.", "kcal",
        ),
        "values-es" to listOf(
            "Máx.", "máx.", "Mín.", "mín.", "FC", "Alt.", "Dist.", "Temp.", "aprox.", "vs.",
            "kcal",
        ),
        "values-fr" to listOf(
            "Moy.", "moy.", "Max", "max", "max.", "Min", "FC", "D+", "Dén.", "Dist.", "Temp.",
            "approx.", "vs", "kcal",
        ),
        "values-in" to listOf("Maks.", "maks.", "Min.", "HR", "Elev.", "vs", "kkal"),
        "values-it" to listOf("Max", "max", "Min", "FC", "Freq.", "Dist.", "Temp.", "vs", "kcal"),
        "values-ja" to listOf("kcal"),
        "values-ko" to listOf("kcal"),
        "values-nl" to listOf(
            "Gem.", "gem.", "Max.", "max.", "Min.", "min.", "HS", "Afst.", "Watertemp.", "vs.",
            "t.o.v.", "kcal",
        ),
        "values-pl" to listOf(
            "Śr.", "śr.", "Maks.", "maks.", "Min.", "min.", "spocz.", "Okr.", "Dyst.", "Wys.",
            "Temp.", "ok.", "tyg.", "vs", "kcal",
        ),
        "values-pt" to listOf(
            "Méd.", "méd.", "Máx.", "máx.", "Mín.", "mín.", "FC", "Elev.", "elev.", "Dist.",
            "Temp.", "aprox.", "vs.", "kcal",
        ),
        "values-ru" to listOf(
            "Сред.", "сред.", "ср.", "Макс.", "макс.", "Мин.", "мин.", "Выс.", "Дист.", "Темп.",
            "прибл.", "нед.", "ккал",
        ),
        "values-si" to listOf("සාමා.", "HR", "kcal"),
        "values-ta" to listOf("HR", "kcal"),
    )

    /** A name known by its letters, whose "max" is no word of its own ("VO2 máx.", "VO2 max"). */
    private val VO2_MAX = Regex("""VO2 ?m[aá]x\.?""", RegexOption.IGNORE_CASE)

    /** The abbreviations of the language of [folder] that stand in [text] as words of their own. */
    fun inText(folder: String, text: String): List<String> {
        val plain = VO2_MAX.replace(text, "")
        return BY_FOLDER.getValue(folder).filter { word ->
            val end = if (word.last().isLetter()) """(?![\p{L}\p{M}])""" else ""
            Regex("""(?<![\p{L}\p{M}])${Regex.escape(word)}$end""").containsMatchIn(plain)
        }
    }
}
