// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.i18n

import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.unitStandsFirst
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/**
 * The string resources of every shipped language (docs/ux-i18n.md 6). A missing translation is
 * not an error: Android shows the English string instead. What must never happen is a
 * translation that crashes or misleads at runtime, so this checks that
 *
 * - every translated key exists in English and is not `translatable="false"`;
 * - a translation has the same placeholders (index and type) as English, so `%1$d` never meets
 *   a string argument; strings with two or more placeholders number them (`%1$s`, `%2$s`), so a
 *   translation can reorder them;
 * - plurals give every form the language needs (Polish: one, few, many, other);
 * - no key is defined twice and no English key is unused;
 * - the shipped languages agree in `AppLocale.SHIPPED`, `res/xml/locales_config.xml`,
 *   the `values-*` folders (`values-b+zh+Hans` is `zh-Hans`, `values-pt` is `pt-BR`:
 *   [TranslationFolders]) and `localeFilters`, which lists each folder's qualifier (`b+pt+PT`)
 *   so that aapt2 keeps it, and the regioned Chinese folders of the libraries
 *   ([LIBRARY_LOCALES]);
 * - a regional overlay (`values-b+pt+PT`) holds only strings its base (`values-pt`) has, each
 *   with a different text, so it stays a minimal list of what differs;
 * - every translated string file says in its header comment that it is [AI_TRANSLATED] (every
 *   translation is made by AI), and no English file does;
 * - French, Italian and Dutch text uses the typographic apostrophe ’, never the straight `'`, and
 *   French a narrow no-break space (U+202F) before `; : ? !` and inside « »;
 * - no text writes a number itself: numbers are placeholders that the code fills through
 *   `Format`, so they take the locale's digits (Arabic-Indic in Arabic) (#193);
 * - no Spanish or Portuguese text puts an article before a placeholder for a time: one o'clock
 *   takes the singular ("a la 1:10", "à 1:10") and every other hour the plural (#338);
 * - no Italian text puts one before a number that changes: it depends on the hour ("all’1:10",
 *   "alle 2:10"), the day ("l’8 dicembre", "il 7 dicembre") and the count ("gli 11", "i 12 mesi");
 * - no Korean text puts a particle with two forms (은/는, 이/가, 을/를, 와/과, 로/으로) behind a
 *   placeholder: the form depends on the last sound of the value ("3이", "2가");
 * - Sinhala writes its joined letters (ක්‍ර, ව්‍ය) with a zero-width joiner, without which the font
 *   draws them apart, and no Tamil text puts a case ending behind a placeholder: it depends on the
 *   last sound of the value;
 * - the time on the waves and the time in the water have different words;
 * - no text contains an emoji: TalkBack reads its name aloud;
 * - no English text says how Garmin Connect works, what Garmin does not publish or what does not
 *   change its numbers (AGENTS.md, "No guesses about Garmin").
 */
class StringResourcesTest {
    private val res: File = listOf(File("src/main/res"), File("app/src/main/res"))
        .first { it.isDirectory }
    private val sources: File = res.resolveSibling("kotlin")
    private val buildScript: File = res.resolve("../../../build.gradle.kts")

    /** A `<string>` or `<plurals>`; [items] maps a plural quantity ("" for a string) to text. */
    private data class Entry(
        val kind: String,
        val name: String,
        val file: String,
        val translatable: Boolean,
        val formatted: Boolean,
        val items: Map<String, String>,
    )

    private fun entries(folder: String): List<Entry> {
        val dir = File(res, folder)
        val files = dir.listFiles { f -> f.name.startsWith("strings") && f.extension == "xml" }
            .orEmpty().sortedBy { it.name }
        val factory = DocumentBuilderFactory.newInstance()
        return files.flatMap { file ->
            val root = factory.newDocumentBuilder().parse(file).documentElement
            val children = root.childNodes
            (0 until children.length).mapNotNull { children.item(it) as? Element }.mapNotNull { e ->
                val items = when (e.tagName) {
                    "string" -> mapOf("" to e.textContent)

                    "plurals" -> e.getElementsByTagName("item").let { list ->
                        (0 until list.length).associate {
                            val item = list.item(it) as Element
                            item.getAttribute("quantity") to item.textContent
                        }
                    }

                    else -> return@mapNotNull null
                }
                Entry(
                    kind = e.tagName,
                    name = e.getAttribute("name"),
                    file = "$folder/${file.name}",
                    translatable = e.getAttribute("translatable") != "false",
                    formatted = e.getAttribute("formatted") != "false",
                    items = items,
                )
            }
        }
    }

    private val english: List<Entry> by lazy { entries("values") }
    private val englishByKey: Map<Pair<String, String>, Entry> by lazy {
        english.associateBy { it.kind to it.name }
    }

    /**
     * `values-pl` → "pl", `values-b+zh+Hant` → "zh-Hant", `values-pt` → "pt-BR" for every folder
     * with translated strings (other qualifiers ignored).
     */
    private val translationFolders: Map<String, String> by lazy {
        res.listFiles { f -> f.isDirectory && f.name.startsWith("values-") }.orEmpty()
            .filter { dir -> dir.list().orEmpty().any { it.startsWith("strings") } }
            .associate { it.name to TranslationFolders.tag(it.name.removePrefix("values-")) }
    }

    @Test
    fun noTextContainsAnEmoji() {
        val folders = listOf("values") + translationFolders.keys
        val found = folders.flatMap(::entries)
            .filter { entry -> entry.items.values.any(EMOJI::containsMatchIn) }
            .map { "${it.file}: ${it.name}" }
        assertEquals("strings with an emoji", emptyList<String>(), found)
    }

    @Test
    fun noTextGuessesHowGarminWorks() {
        val found = english.filter { it.items.values.any(GARMIN_GUESS::containsMatchIn) }
            .map { "${it.file}: ${it.name}" }
        assertEquals("a guess about Garmin", emptyList<String>(), found)
        listOf(
            "Garmin Connect rounds it",
            "Garmin doesn\\'t publish the formula",
            "Water sports do not update it",
        ).forEach {
            assertTrue(it, GARMIN_GUESS.containsMatchIn(it))
        }
    }

    @Test
    fun noArticleStandsBeforeATime() {
        val found = listOf("values-es", "values-pt", "values-b+pt+PT").flatMap(::entries)
            .filter { entry -> entry.items.values.any(TIME_ARTICLE::containsMatchIn) }
            .map { "${it.file}: ${it.name}" }
        assertEquals("an article before a placeholder", emptyList<String>(), found)
        listOf(
            "a las %1\$s",
            "desde las %1\$s",
            "%1\$s às %2\$s",
            "das %1\$s até %2\$s",
            "entre as %1\$s e %2\$s",
        ).forEach {
            assertTrue(it, TIME_ARTICLE.containsMatchIn(it))
        }
    }

    @Test
    fun noItalianArticleStandsBeforeANumberThatChanges() {
        val found = entries("values-it")
            .filter { entry -> entry.items.values.any(ITALIAN_ARTICLE::containsMatchIn) }
            .map { it.name }.toSet()
        // A year takes "il" whatever its number, and the number of days is 90, always.
        val fixed = setOf(
            "fitness_vo2_change_years",
            "fitness_vo2_change_years_same",
            "fitness_vo2_change_before",
            "fitness_vo2_change_before_same",
        )
        assertEquals("an article before a placeholder", fixed, found)
        listOf("alle %1\$s", "dalle %1\$s", "Dall’%1\$s", "il %1\$s", "dei %1\$s").forEach {
            assertTrue(it, ITALIAN_ARTICLE.containsMatchIn(it))
        }
        listOf("alle ore %1\$s", "da %1\$s a %2\$s", "la parte %1\$s").forEach {
            assertFalse(it, ITALIAN_ARTICLE.containsMatchIn(it))
        }
    }

    @Test
    fun noKoreanParticleWithTwoFormsStandsBehindAPlaceholder() {
        val found = entries("values-ko")
            .filter { entry -> entry.items.values.any(KOREAN_PARTICLE::containsMatchIn) }
            .map { "${it.file}: ${it.name}" }
        assertEquals("a particle behind a placeholder", emptyList<String>(), found)
        listOf(
            "%1\$s을 불러오지 못했어요",
            "%1\$s는 없어요",
            "“%1\$s”로 표시",
            "%1\$s%%가",
            "파트 %1\$d와 비교",
            "약 %1\$s이에요.",
            "(%1\$s)이라면",
        ).forEach { assertTrue(it, KOREAN_PARTICLE.containsMatchIn(it)) }
        listOf(
            "%1\$s에서 %2\$s까지",
            "%1\$s보다 높음",
            "%1\$s의 데이터",
            "%1\$s 이상",
            "%1\$s일 평균",
            "%1\$s개를 합쳤어요",
        ).forEach { assertFalse(it, KOREAN_PARTICLE.containsMatchIn(it)) }
    }

    @Test
    fun sinhalaJoinsItsLetters() {
        val apart = entries("values-si")
            .filter { entry -> entry.items.values.any(SINHALA_APART::containsMatchIn) }
            .map { "${it.file}: ${it.name}" }
        assertEquals("a hal kirima without U+200D", emptyList<String>(), apart)
        assertTrue(SINHALA_APART.containsMatchIn("ව\u0DCAයායාම"))
        assertFalse(SINHALA_APART.containsMatchIn("ව\u0DCA\u200Dයායාම, කාර\u0DCAය"))
    }

    /** The code knows a Sinhala unit by its text: another word would move behind its number. */
    @Test
    fun theSinhalaUnitsAreTheOnesThatStandFirst() {
        val units = setOf(
            "unit_h",
            "unit_m",
            "unit_min",
            "act_chart_time_axis",
            "fitness_unit_years",
            "share_unit_waves",
        )
        val found = entries("values-si").filter { it.name in units }
        assertEquals(units, found.map { it.name }.toSet())
        val behind = found.filterNot { it.items.values.all(::unitStandsFirst) }.map { it.name }
        assertEquals(emptyList<String>(), behind)
    }

    @Test
    fun noTamilCaseEndingStandsBehindAPlaceholder() {
        val found = entries("values-ta")
            .filter { entry -> entry.items.values.any(TAMIL_ENDING::containsMatchIn) }
            .map { it.name }.toSet()
        // 100, the top of a scale, and zone 1 never change.
        val fixed = setOf("act_zones_below", "today_vitals_of_max")
        assertEquals("a case ending behind a placeholder", fixed, found)
        listOf("%1\$s-க்கு", "%1\$s இல்", "%1\$sஐ", "“%1\$s”-இன்").forEach {
            assertTrue(it, TAMIL_ENDING.containsMatchIn(it))
        }
        listOf("%1\$s முதல்", "%1\$s இலக்கு", "%1\$s மணிக்கு", "%1\$s இரவு").forEach {
            assertFalse(it, TAMIL_ENDING.containsMatchIn(it))
        }
    }

    @Test
    fun ridingTimeIsNotTheTimeInTheWater() {
        val same = (listOf("values") + (translationFolders.keys - "values-b+pt+PT")).filter {
            val texts = entries(it).associate { entry -> entry.name to entry.items[""] }
            val riding = checkNotNull(texts["share_metric_riding_time"]) { it }
            riding.lowercase() in checkNotNull(texts["act_summary_in_water"]) { it }.lowercase()
        }
        assertEquals("the same words", emptyList<String>(), same)
    }

    @Test
    fun regionalOverridesAreFewAndDifferFromTheirBase() {
        val overlays = translationFolders.keys.mapNotNull { folder ->
            val base = TranslationFolders.baseOf(folder.removePrefix("values-"))
            base?.let { folder to "values-$it" }
        }
        assertEquals("overlays", listOf("values-b+pt+PT" to "values-pt"), overlays)
        // Android picks another region's string over English for a key the base lacks, so an
        // override without a base string would reach Brazilian phones.
        val problems = overlays.flatMap { (folder, base) ->
            val baseByKey = entries(base).associateBy { it.kind to it.name }
            entries(folder).mapNotNull { e ->
                val from = baseByKey[e.kind to e.name]
                val fileName = e.file.substringAfter('/')
                when {
                    from == null -> "$folder: ${e.name} is not in $base"
                    from.items == e.items -> "$folder: ${e.name} is the same as in $base"
                    from.file != "$base/$fileName" -> "$folder: ${e.name} belongs in ${from.file}"
                    else -> null
                }
            }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun noKeyIsDefinedTwice() {
        for (folder in listOf("values") + translationFolders.keys) {
            val dupes = entries(folder).groupBy { it.kind to it.name }.filterValues { it.size > 1 }
            val where = dupes.mapValues { e -> e.value.map { it.file } }
            assertTrue("$folder defines twice: $where", dupes.isEmpty())
        }
    }

    @Test
    fun everyEnglishKeyIsUsed() {
        val code = sources.walkTopDown().filter { it.extension == "kt" }
            .joinToString("\n") { it.readText() }
        val xml = res.walkTopDown().filter { it.extension == "xml" }
            .joinToString("\n") { it.readText() } +
            res.resolveSibling("AndroidManifest.xml").readText() +
            // The launcher label reaches the manifest through a placeholder set in the build
            // script.
            buildScript.readText()
        val unused = english.filter { e ->
            val type = if (e.kind == "string") "string" else "plurals"
            "R.$type.${e.name}" !in code && "@$type/${e.name}" !in xml
        }.map { it.name }
        assertTrue("Unused strings (delete them): $unused", unused.isEmpty())
    }

    @Test
    fun englishStringsWithSeveralPlaceholdersNumberThem() {
        val bad = english.filter { e ->
            e.formatted && e.items.values.any { text ->
                val args = placeholders(text)
                args.size > 1 && args.any { !it.positional }
            }
        }.map { it.name }
        assertTrue("Use %1\$s, %2\$s… so translations can reorder: $bad", bad.isEmpty())
    }

    @Test
    fun translationsOnlyHaveEnglishKeysAndTheirPlaceholders() {
        val problems = mutableListOf<String>()
        for ((folder, _) in translationFolders) {
            for (t in entries(folder)) {
                val en = englishByKey[t.kind to t.name]
                if (en == null) {
                    problems += "$folder: ${t.kind} ${t.name} is not in English"
                    continue
                }
                if (!en.translatable) {
                    problems += "$folder: ${t.name} is translatable=\"false\" in English"
                    continue
                }
                if (!en.formatted) continue
                val want = en.items.values.flatMap { args(it) }.toSet()
                val union = t.items.values.flatMap { args(it) }.toSet()
                if (union != want) problems += "$folder: ${t.name} has $union, English $want"
                val unnumbered = t.items.values.any { text ->
                    placeholders(text).let { it.size > 1 && it.any { p -> !p.positional } }
                }
                if (unnumbered) problems += "$folder: ${t.name} must number its placeholders"
            }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun pluralsHaveEveryFormTheLanguageNeeds() {
        val problems = mutableListOf<String>()
        for ((folder, language) in translationFolders + ("values" to "en")) {
            val needed = PLURAL_FORMS[language.substringBefore('-')]
            if (needed == null) {
                problems += "Add the CLDR plural forms of '$language' to PLURAL_FORMS"
                continue
            }
            for (p in entries(folder).filter { it.kind == "plurals" }) {
                val missing = needed - p.items.keys
                if (missing.isNotEmpty()) problems += "$folder: ${p.name} lacks $missing"
            }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun shippedLanguagesAgreeEverywhere() {
        val shipped = AppLocale.SHIPPED.toSet()
        assertEquals("English is the default language", "en", AppLocale.SHIPPED.first())
        assertEquals("values-* folders", shipped - "en", translationFolders.values.toSet())

        val config = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File(res, "xml/locales_config.xml"))
            .documentElement.getElementsByTagName("locale")
        val configured = (0 until config.length).map {
            (config.item(it) as Element).getAttribute("android:name")
        }.toSet()
        assertEquals("locales_config.xml", shipped, configured)

        val gradle = buildScript.readText()
        val filters = Regex("""localeFilters \+=\s*listOf\(([^)]*)\)""").find(gradle)
            ?.groupValues?.get(1)
            ?.let { list -> QUOTED.findAll(list).map { it.groupValues[1] }.toSet() }
            .orEmpty()
        // aapt2 keeps a folder with a region only for a filter with that region, and a folder
        // with a script only for a filter of that script ("zh" implies Hans), so each translation
        // is listed by its folder's qualifier: "b+pt+PT", not "pt" (PackagedLanguagesTest checks
        // the packaged resources).
        val expected = setOf("en") + translationFolders.keys.map { it.removePrefix("values-") }
        assertEquals("localeFilters", expected + LIBRARY_LOCALES + PSEUDO_LOCALES, filters)
    }

    @Test
    fun numbersInTextArePlaceholders() {
        val problems = (listOf("values") + translationFolders.keys).flatMap { folder ->
            entries(folder).filter { it.translatable }.flatMap { e ->
                e.items.values.filter(::hasLiteralDigit).map { "$folder: ${e.name}: $it" }
            }
        }
        assertTrue(
            "Write these numbers as placeholders and pass them through Format, so they take the " +
                "locale's digits (docs/ux-i18n.md 3.4):\n" + problems.joinToString("\n"),
            problems.isEmpty(),
        )
    }

    @Test
    fun literalDigitCheck() {
        assertTrue(hasLiteralDigit("Garmin's 0–100 estimate"))
        assertTrue(hasLiteralDigit("من ٠ إلى ١٠٠"))
        assertTrue(hasLiteralDigit("最長１年"))
        assertFalse(hasLiteralDigit("Last %1\$s days, %2\$d of %3\$.1f, %4\$s%%"))
        assertFalse(hasLiteralDigit("VO2max, SpO2, VO2 max"))
    }

    @Test
    fun apostrophesAreTypographic() {
        val straight = listOf("values-fr", "values-it", "values-nl").flatMap(::entries)
            .filter { e -> e.items.values.any { '\'' in it } }
            .map { "${it.file}: ${it.name}" }
        assertTrue("Write ’ instead of ' (or \\'): $straight", straight.isEmpty())
    }

    /**
     * French puts a narrow no-break space (U+202F) before `; : ? !` and inside « », so the mark
     * never wraps alone onto the next line (#149, docs/ux-i18n.md 6). A colon between digits
     * (`12:30`) or before `//` (a URL) is not punctuation and is left alone.
     */
    @Test
    fun frenchUsesNarrowNoBreakSpacesAroundPunctuation() {
        val wrong = entries("values-fr").flatMap { e ->
            e.items.values.filter { frenchSpacingProblem(it) }.map { "${e.file}: ${e.name}: $it" }
        }
        assertTrue(
            "Use U+202F before ; : ? ! and inside « » in French:\n${wrong.joinToString("\n")}",
            wrong.isEmpty(),
        )
    }

    @Test
    fun frenchSpacingCheckFindsPlainSpaces() {
        assertTrue(frenchSpacingProblem("Pourquoi ?"))
        assertTrue(frenchSpacingProblem("Pourquoi?"))
        assertTrue(frenchSpacingProblem("Dans Garmin Connect : Poids"))
        assertTrue(frenchSpacingProblem("« %1\$s\u202F»"))
        assertTrue(frenchSpacingProblem("«\u202F%1\$s »"))
        assertTrue(frenchSpacingProblem("requise\u00A0; GitHub"))
        assertFalse(frenchSpacingProblem("Pourquoi\u202F?"))
        assertFalse(frenchSpacingProblem("«\u202F%1\$s\u202F» à 12:30, https://example.org"))
    }

    /**
     * True when [text] writes a digit itself (any script's digits) outside its placeholders and
     * the names [DIGIT_NAMES] (`VO2max`, `SpO2`), which keep their digit in every language.
     */
    private fun hasLiteralDigit(text: String): Boolean =
        DIGIT_NAMES.replace(PLACEHOLDER.replace(text.replace("%%", ""), ""), "").any(Char::isDigit)

    /** Whether French [text] lacks U+202F before `; : ? !` or inside « ». */
    private fun frenchSpacingProblem(text: String): Boolean = text.indices.any { i ->
        val before = text.getOrNull(i - 1)
        val after = text.getOrNull(i + 1)
        when (text[i]) {
            ';', '?', '!', '»' -> before != NNBSP

            ':' -> {
                val time = before?.isDigit() == true && after?.isDigit() == true
                before != NNBSP && !time && !text.startsWith("//", i + 1)
            }

            '«' -> after != NNBSP

            else -> false
        }
    }

    @Test
    fun translatedFilesSayTheyAreTranslatedWithAi() {
        val problems = mutableListOf<String>()
        for (folder in listOf("values") + translationFolders.keys) {
            val files = File(res, folder)
                .listFiles { f -> f.name.startsWith("strings") && f.extension == "xml" }
                .orEmpty().sortedBy { it.name }
            for (file in files) {
                val marked = AI_TRANSLATED in file.readText().substringBefore("<resources")
                if (folder == "values" && marked) {
                    problems += "values/${file.name}: English is the source, not $AI_TRANSLATED"
                } else if (folder != "values" && !marked) {
                    problems += "$folder/${file.name}: the header comment must say $AI_TRANSLATED"
                }
            }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    /** A `%…` placeholder: its 1-based [index] (null when not numbered) and conversion [type]. */
    private data class Placeholder(val index: Int?, val type: Char) {
        val positional: Boolean get() = index != null
    }

    private fun placeholders(text: String): List<Placeholder> =
        PLACEHOLDER.findAll(text.replace("%%", "")).map {
            Placeholder(it.groupValues[1].ifEmpty { null }?.toInt(), it.groupValues[2].last())
        }.toList()

    /** Placeholders as "1d", "2s"; unnumbered ones count in order. */
    private fun args(text: String): List<String> = placeholders(text).mapIndexed { i, p ->
        "${p.index ?: (i + 1)}${if (p.type in "dx") 'd' else p.type}"
    }

    private companion object {
        val PLACEHOLDER = Regex("""%(?:(\d+)\$)?([-#+ 0,(]*\d*(?:\.\d+)?[sdfx])""")

        /** "a las %1$s", "às %1$s", "das %1$s": an article that depends on the hour. */
        val TIME_ARTICLE =
            Regex("""(?<!\p{L})(las?|às?|(d|n|pel)?as)\s+%""", RegexOption.IGNORE_CASE)

        /** "alle %1$s", "il %1$s", "dell’%1$s": an article that depends on the number behind it. */
        val ITALIAN_ARTICLE = Regex(
            """(?<!\p{L})((il?|la|le|gli|(a|da|de|ne|su)(l|i|gli|lla|lle))\s+|""" +
                """(l|(a|da|de|ne|su)ll)’)%""",
            RegexOption.IGNORE_CASE,
        )

        /** "%1$s을", "“%1$s”로", "%1$s이에요": a particle or copula that depends on the last sound. */
        val KOREAN_PARTICLE = Regex(
            """%(\d+\$)?[sd](%%)?\s?["”’)]*(은|는|이|가|을|를|과|와|으로|로|이?랑|이?나|이?라면?""" +
                """|이?라[고는]|이?에요|예요|이?며|이?고|입니다)(?!\p{IsHangul})""",
        )

        /** "්" before "ය" or "ර" without U+200D, except after "ර" ("කාර්ය"). */
        val SINHALA_APART = Regex("(?<!\u0DBB)\u0DCA(?=[\u0DBA\u0DBB])")

        /** "%1$s-க்கு", "%1$s இல்": a case ending on a value whose last sound is unknown. */
        val TAMIL_ENDING = Regex(
            """%(\d+\$)?[sd](%%)?["”’)]*[\s-]?""" +
                """(ஐ|ஐத்|க்கு|க்குக்|இல்|இன்|ஆல்|உடன்|இடம்|இலிருந்து)(?!\p{IsTamil})""",
        )

        val QUOTED = Regex("\"([^\"]+)\"")

        /** Names written with a digit in every language: `VO2max`, `VO2 max`, `SpO2`. */
        val DIGIT_NAMES = Regex("VO2|SpO2")

        /**
         * Characters drawn as emoji by default (also older ones such as ✅ and ⚡), the emoji blocks
         * from U+1F000 on, and U+FE0F, which turns a symbol into an emoji. Plain symbols such as
         * → and ★ are text.
         */
        val EMOJI = Regex("""[\p{IsEmoji_Presentation}\x{1F000}-\x{1FAFF}\x{FE0F}]""")

        /** Phrases of a text that guesses how Garmin works. A few typical ones, not every guess. */
        val GARMIN_GUESS = Regex(
            """Garmin Connect (rounds|calculates|counts|updates)|Garmin doesn\\?'t publish|""" +
                """do(es)? not update (it|VO2max)\b""",
        )

        val PSEUDO_LOCALES = setOf("en-rXA", "ar-rXB")

        /**
         * Regioned filters that keep only library strings: AndroidX writes Chinese only in
         * `values-zh-rCN`, `-rTW` and `-rHK` (`PackagedLanguagesTest` checks them).
         */
        val LIBRARY_LOCALES = setOf("zh-rCN", "zh-rTW", "zh-rHK")

        /** What the header comment of every translated string file says (docs/ux-i18n.md 5). */
        const val AI_TRANSLATED = "Translated with AI"

        /** U+202F NARROW NO-BREAK SPACE, French spacing before `; : ? !` and inside « ». */
        const val NNBSP = '\u202F'

        /**
         * Plural forms Android picks for whole numbers, per CLDR (docs/ux-i18n.md 4). "other" is
         * always required: Android falls back to it. Add a language here when it ships.
         */
        val PLURAL_FORMS: Map<String, Set<String>> = mapOf(
            "en" to setOf("one", "other"),
            "pl" to setOf("one", "few", "many", "other"),
            "ru" to setOf("one", "few", "many", "other"),
            "si" to setOf("one", "other"),
            "ta" to setOf("one", "other"),
            "ar" to setOf("zero", "one", "two", "few", "many", "other"),
            "de" to setOf("one", "other"),
            "es" to setOf("one", "many", "other"),
            "fr" to setOf("one", "many", "other"),
            "in" to setOf("other"),
            "it" to setOf("one", "many", "other"),
            "ja" to setOf("other"),
            "ko" to setOf("other"),
            "nl" to setOf("one", "other"),
            "pt" to setOf("one", "many", "other"),
            "zh" to setOf("other"),
        )
    }
}
