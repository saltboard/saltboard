// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.architecture

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The top bars and the floating tab bar share one translucent material
 * (android/docs/translucent-bars.md §3 "Change the material"): only [DRAWING] reads its numbers and
 * blurs, and `TranslucentBackground` takes no parameter for them, so no bar can have its own.
 */
class BarMaterialRulesTest {
    private val root: File = listOf(File("src/main/kotlin"), File("app/src/main/kotlin"))
        .first { it.isDirectory }
        .resolve("io/github/saltboard")

    @Test
    fun onlyTheSharedBackgroundDrawsTheMaterial() {
        val found = root.walkTopDown().filter { it.extension == "kt" }
            .filter { drawsMaterial(it.readText()) }
            .map { it.relativeTo(root).invariantSeparatorsPath }.toList()
        assertEquals("Draw a bar's material with TranslucentBackground", listOf(DRAWING), found)
    }

    @Test
    fun theSharedBackgroundTakesNoValueOfTheMaterial() {
        val parameters = BACKGROUND.findAll(root.resolve(DRAWING).readText())
            .map { found ->
                PARAMETER.findAll(found.groupValues[1]).map { it.groupValues[1] }.toList()
            }
            .toList()
        assertEquals(listOf(listOf("shape", "modifier")), parameters)
    }

    @Test
    fun theRuleFindsNumbersAndBlursButNotTheEdgeOrComments() {
        assertTrue(drawsMaterial("val tint = TranslucentMaterial.TINT"))
        assertTrue(drawsMaterial("import x.TranslucentMaterial.BAND"))
        assertTrue(drawsMaterial("import x.TranslucentMaterial.*"))
        assertTrue(drawsMaterial("    RenderEffect.createBlurEffect(1f, 1f, mode)"))
        assertTrue(drawsMaterial("Modifier.blur(8.dp)"))
        assertFalse(drawsMaterial("TranslucentMaterial.edgeColor(outline, variant)"))
        assertFalse(drawsMaterial(" * [TranslucentMaterial.TINT]\n// TranslucentMaterial.BAND"))
    }

    private fun drawsMaterial(text: String): Boolean = text.lines().any { raw ->
        val line = raw.trim()
        !line.startsWith("*") && !line.startsWith("/") && MATERIAL.containsMatchIn(line)
    }

    private companion object {
        const val DRAWING = "core/ui/translucent/Translucent.kt"

        /** The numbers of the material (its edge is the tab bar's own) and every way to blur. */
        val MATERIAL = Regex(
            """\bTranslucentMaterial\.(?!edgeColor\b)|\bcreateBlurEffect\b|""" +
                """\bBlurEffect\(|\.blur\(""",
        )
        val BACKGROUND = Regex("""fun TranslucentBackground\(([^)]*)\)""")
        val PARAMETER = Regex("""(\w+)\s*:""")
    }
}
