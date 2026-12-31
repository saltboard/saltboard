// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.i18n

import io.github.saltboard.testing.Abbreviations
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import org.w3c.dom.NodeList

/**
 * The pairs of a short label and its spoken form in whole words (`R.array.spoken_labels`,
 * docs/ux-i18n.md 4) in every language: every text with an abbreviation has one, also a whole
 * sentence, and no spoken form has an abbreviation or a unit symbol. `SpokenLabelsScreensTest`
 * checks that the screens use them.
 */
class SpokenLabelsTest {
    private val res: File = listOf(File("src/main/res"), File("app/src/main/res"))
        .first { it.isDirectory }

    /** Each folder is read once, because a test asks for its strings with every text. */
    private val stringsByFolder = mutableMapOf<String, Map<String, String>>()

    private class LabelPair(val key: String, val spoken: String)

    private fun elements(folder: String): List<Element> {
        val factory = DocumentBuilderFactory.newInstance()
        return File(res, folder).listFiles { f -> f.name.startsWith("strings") }.orEmpty()
            .sortedBy { it.name }
            .flatMap { factory.newDocumentBuilder().parse(it).documentElement.childNodes.all() }
    }

    private fun NodeList.all(): List<Element> = (0 until length).mapNotNull { item(it) as? Element }

    /** The strings of [folder] by key, as the file writes them. */
    private fun strings(folder: String): Map<String, String> = stringsByFolder.getOrPut(folder) {
        elements(folder)
            .filter { it.tagName == "string" }
            .associate { it.getAttribute("name") to it.textContent }
    }

    private fun pairs(folder: String): List<LabelPair> {
        val array = elements(folder).single { it.getAttribute("name") == "spoken_labels" }
        val items = array.childNodes.all().map { it.textContent }
        assertTrue("$folder: a label without its spoken form", items.size % 2 == 0)
        return items.chunked(2).map { (label, spoken) ->
            assertTrue("$folder: $label is no string", label.startsWith(REFERENCE))
            LabelPair(label.removePrefix(REFERENCE), spoken)
        }
    }

    /** Without its own list a language would read the English words of the base list. */
    @Test
    fun everyLanguageHasItsList() {
        val folders = res.listFiles { f -> File(f, "strings_units.xml").isFile }.orEmpty()
            .map { it.name }.filter { it != REGIONAL }
        assertEquals(Abbreviations.BY_FOLDER.keys.sorted(), folders.sorted())
        folders.forEach { pairs(it) }
    }

    @Test
    fun everyTextWithAnAbbreviationHasItsSpokenForm() {
        val missing = Abbreviations.BY_FOLDER.keys.flatMap { folder ->
            val spoken = pairs(folder).map { it.key }.toSet()
            shown(folder).filter { (key, text) ->
                key !in spoken && !key.startsWith("unit_") && key !in NOT_READ &&
                    Abbreviations.inText(folder, text).isNotEmpty()
            }.map { (key, text) -> "$folder $key: $text" }
        }
        assertEquals("in R.array.spoken_labels", emptyList<String>(), missing)
    }

    /** The strings of [folder], for Portuguese also what Portugal says differently. */
    private fun shown(folder: String): List<Pair<String, String>> {
        val base = strings(folder).toList()
        return if (folder == REGIONAL_BASE) base + strings(REGIONAL).toList() else base
    }

    /**
     * A text with a value and a unit that one language reads in words is read in words wherever it
     * has the symbol, and no spoken form has the symbol itself.
     */
    @Test
    fun aValueWithAUnitIsReadAlikeInEveryLanguage() {
        val folders = Abbreviations.BY_FOLDER.keys
        val withUnit = folders.associateWith { folder ->
            shown(folder).filter { (_, text) -> hasUnit(folder, text) }.map { it.first }.toSet()
        }
        val inWords = folders.flatMap { folder ->
            pairs(folder).map { it.key }.filter { it in withUnit.getValue(folder) }
        }.toSet()
        assertTrue("$inWords", "act_zones_source_default" in inWords)
        val missing = folders.flatMap { folder ->
            val spoken = pairs(folder)
            val symbols = spoken.filter { hasUnit(folder, it.spoken) }.map { it.key }
            val unpaired =
                (inWords intersect withUnit.getValue(folder)) - spoken.map { it.key }.toSet()
            (unpaired + symbols).map { "$folder $it" }
        }
        assertEquals("reads the symbol", emptyList<String>(), missing)
    }

    /** Whether a value in [text] stands before a unit symbol of the language of [folder]. */
    private fun hasUnit(folder: String, text: String): Boolean {
        val strings = strings(folder)
        return UNITS.any { unit ->
            val symbol = Regex.escape(strings.getValue(unit))
            Regex("""%\d\$[sd] ?$symbol(?![\p{L}\p{M}])""").containsMatchIn(text)
        }
    }

    @Test
    fun aSpokenFormHasWholeWordsAndTheSamePlaceholders() {
        val wrong = Abbreviations.BY_FOLDER.keys.flatMap { folder ->
            val strings = strings(folder)
            pairs(folder).mapNotNull { pair ->
                val shown = strings.getValue(pair.key)
                val spoken = if (pair.spoken.startsWith(REFERENCE)) {
                    strings.getValue(pair.spoken.removePrefix(REFERENCE))
                } else {
                    pair.spoken
                }
                val problem = when {
                    Abbreviations.inText(folder, spoken).isNotEmpty() -> "an abbreviation"
                    placeholders(shown) != placeholders(spoken) -> "other placeholders"
                    shown == spoken -> "says what the label says"
                    else -> null
                }
                problem?.let { "$folder ${pair.key}: $spoken ($it)" }
            }
        }
        assertEquals(emptyList<String>(), wrong)
    }

    /** The pairs are found by the text on the screen, so one text has one spoken form. */
    @Test
    fun aTextHasOneSpokenForm() {
        val twice = Abbreviations.BY_FOLDER.keys.flatMap { folder ->
            val strings = strings(folder)
            pairs(folder).groupBy({ strings.getValue(it.key) }, { it.spoken })
                .filter { (_, spoken) -> spoken.distinct().size > 1 }
                .map { (text, spoken) -> "$folder $text: $spoken" }
        }
        assertEquals(emptyList<String>(), twice)
    }

    private fun placeholders(text: String): Set<String> =
        Regex("""%\d\$[sd]|%%""").findAll(text).map { it.value }.toSet()

    private companion object {
        const val REFERENCE = "@string/"

        /** Holds only what differs from [REGIONAL_BASE], so it takes the pairs of that. */
        const val REGIONAL = "values-b+pt+PT"
        const val REGIONAL_BASE = "values-pt"

        /** The symbols that stand behind a value in a text. */
        val UNITS = listOf("unit_bpm", "unit_kcal", "unit_min")

        /** Texts that are only drawn, with what TalkBack reads instead. */
        val NOT_READ = setOf(
            // The header of an activity's chart: the sentence of the chart.
            "act_chart_summary",
            "act_chart_summary_pace",
            // The columns of the laps table: each row says its values in words.
            "act_col_lap",
            "act_col_vs_avg",
            "act_col_avg_hr",
            "act_col_dist",
            "act_col_avg_w",
            "act_col_elev",
            // Its own plural, act_summary_active_kcal_spoken.
            "act_summary_active_kcal",
            // The names of the three tiles.
            "arrange_vitals",
            // Drawn on a chart.
            "metric_150_week",
            // Its own strings, sleep_coach_…_spoken.
            "sleep_coach_vs_baseline",
            // Its own string, today_bb_high_low_spoken.
            "today_bb_high_low",
            // The numbers beside the title of the heart rate card: the sentence of its chart.
            "today_hr_min",
            "today_hr_max",
            // The tile says "7-day average: Balanced".
            "today_vitals_seven_days",
            // Under the line of the tile, which says the highest and the lowest day.
            "trends_bb_highs",
        )
    }
}
