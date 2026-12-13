// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The choices of `.github/workflows/qa-screenshots.yml` match what the render test knows: every
 * screen, data set and state offered exists, every one that exists is offered, and the defaults
 * parse. A new metric, data set or state therefore fails here until the workflow lists it.
 */
class QaWorkflowTest {
    /** The workflow file, from the module folder (Gradle's working folder for tests). */
    private val workflow: List<String> = File(
        "../../.github/workflows/qa-screenshots.yml",
    ).readLines()

    /** The values of a choice input's `options:` list, and its `default:`. */
    private fun choice(input: String): Pair<List<String>, String> {
        val start = workflow.indexOf("      $input:")
        assertTrue("input $input in the workflow", start >= 0)
        val block = workflow.drop(start + 1).takeWhile { it.startsWith("        ") }
        val options = block.mapNotNull { OPTION.matchEntire(it)?.groupValues?.get(1) }
        val default = block.firstNotNullOf { DEFAULT.matchEntire(it)?.groupValues?.get(1) }
        return options.map(::unquote) to unquote(default)
    }

    private fun unquote(value: String) = value.trim().removeSurrounding("\"")

    @Test
    fun screensMatch() {
        val (options, default) = choice("screen")
        assertEquals(QaScreen.ALL.map { it.key }, options)
        QaScreen.parse(default)
    }

    @Test
    fun dataSetsMatch() {
        val (options, default) = choice("data_set")
        assertEquals(QaDataSet.entries.map { it.key }, options)
        QaDataSet.parse(default)
    }

    @Test
    fun statesMatch() {
        val (options, default) = choice("state")
        assertEquals(QaState.entries.map { it.key }, options)
        QaState.parse(default)
    }

    @Test
    fun defaultsParse() {
        val system = choice("system").second
        val request = QaRequest.parse(
            mapOf(
                "system" to system,
                "languages" to choice("languages").second,
            ),
        )
        assertEquals(listOf(QaWindow(411, 914)), request.system.screens)
    }

    private companion object {
        val OPTION = Regex("^ {10}- (.+)$")
        val DEFAULT = Regex("^ {8}default: (.+)$")
    }
}
