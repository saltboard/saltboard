// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.i18n

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Numbers on screen go through `core/ui/Format` in the app's locale (docs/ux-i18n.md 3.4), so the
 * decimal separator, grouping and digits always match the language (#159: `1,7 km` in German).
 * Code review would otherwise have to catch these in the UI code (`core/ui`, `feature`,
 * `navigation`):
 *
 * - `String.format`, a format string's `.format(...)` without `Format.locale()`, and
 *   `DecimalFormat`/`NumberFormat` without a locale use the process default, which a per-app
 *   language replaces and which has no region;
 * - `toString()` on a rounded or counted number, or `abs(…)` printed in a string template, writes
 *   Latin digits and no grouping.
 *
 * `Format.kt` itself is the one place that builds number formats.
 */
class NumberFormatRulesTest {
    private val sources: File = listOf(File("src/main/kotlin"), File("app/src/main/kotlin"))
        .first { it.isDirectory }
        .resolve("io/github/saltboard")
    private val uiCode: List<File> by lazy {
        listOf("core/ui", "feature", "navigation").flatMap { dir ->
            File(sources, dir).walkTopDown().filter { it.extension == "kt" }.toList()
        }.filterNot { it.name == "Format.kt" }
    }

    private fun violations(rule: Regex): List<String> = uiCode.flatMap { file ->
        file.readLines().mapIndexedNotNull { i, line ->
            rule.find(line)?.let { "${file.name}:${i + 1}: ${line.trim()}" }
        }
    }

    @Test
    fun noFormatStringsWithoutTheAppLocale() {
        val bad = violations(STRING_FORMAT) + violations(FORMAT_STRING_WITHOUT_LOCALE)
        assertTrue("Use Format (the app locale):\n${bad.joinToString("\n")}", bad.isEmpty())
    }

    @Test
    fun noNumberFormatsWithoutALocale() {
        val bad = violations(NUMBER_FORMAT_WITHOUT_LOCALE)
        assertTrue("Use Format.integer/decimal:\n${bad.joinToString("\n")}", bad.isEmpty())
    }

    @Test
    fun noToStringOnShownNumbers() {
        val bad = violations(NUMBER_TO_STRING) + violations(ABS_IN_TEMPLATE)
        assertTrue("Use Format.integer:\n${bad.joinToString("\n")}", bad.isEmpty())
    }

    private companion object {
        val STRING_FORMAT = Regex("""\bString\.format\(""")

        /** `"%.1f".format(x)`: a number pattern formatted without `locale()` as first argument. */
        val FORMAT_STRING_WITHOUT_LOCALE = Regex(
            """"[^"]*%[-+ 0,(#]*\d*(\.\d+)?[dfeg][^"]*"\.format\(""" +
                """(?!\s*(Format\.)?locale\(\))""",
        )

        val NUMBER_FORMAT_WITHOUT_LOCALE = Regex(
            """\bDecimalFormat\(|\bNumberFormat\.get(Number|Integer|Percent)?Instance\(\s*\)""",
        )

        /** Rounded numbers and the counts and ordinals the screens show, printed with toString. */
        val NUMBER_TO_STRING = Regex(
            """(roundTo(Int|Long)\(\)|toInt\(\)|toLong\(\)|""" +
                """\.(number|swolf|avgHr|power|age|maxBpm|size|count|score|bpm|min|max)\??)""" +
                """\.toString\(\)""",
        )

        /** `"−${abs(delta)}"`: a magnitude printed by its own `toString()`. */
        val ABS_IN_TEMPLATE = Regex("""\$\{(kotlin\.math\.)?abs\(""")
    }
}
