// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.architecture

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * All bars share one translucent material (android/docs/translucent-bars.md §3 "Change the
 * material"): only [DRAWING] reads its numbers and blurs, and `TranslucentBackground` takes no
 * parameter for them, so no bar can have its own. A screen's bottom bar sits on the shared band
 * (§1 "The rule for a fixed bar").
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

    @Test
    fun everyBottomBarSitsOnTheSharedBand() {
        val bars = root.walkTopDown().filter { it.extension == "kt" }
            .associate { it.relativeTo(root).invariantSeparatorsPath to it.readText() }
            .filterValues { SLOT.containsMatchIn(it) }
        assertTrue("the rule finds the bars", bars.size >= 2)
        val own = bars.filterValues(::hasBarOfItsOwn).keys
        assertEquals("Use TranslucentBottomBarContainer", emptySet<String>(), own)
    }

    @Test
    fun theRuleFindsABarOfItsOwn() {
        assertTrue(hasBarOfItsOwn("bottomBar = { ShareBar(onShare) },"))
        assertTrue(hasBarOfItsOwn("bottomBar = { if (shown) BottomAppBar { } },"))
        assertTrue(hasBarOfItsOwn("bottomBar = bar,"))
        assertTrue(hasBarOfItsOwn("bottomBar = { $BAND { } }\nbottomBar = { Surface { } }"))
        assertTrue(hasBarOfItsOwn("bottomBar = { $BAND { }\n Surface { } },"))
        assertTrue(hasBarOfItsOwn("bottomBar = { if (a) $BAND { } else Surface { } },"))
        assertTrue(hasBarOfItsOwn("bottomBar = { if (a) { $BAND { }\n Surface { } } },"))
        assertFalse(hasBarOfItsOwn("bottomBar = { $BAND { Share() } },"))
        assertFalse(hasBarOfItsOwn("bottomBar = { if (a) $BAND { Share() } },"))
        assertFalse(hasBarOfItsOwn("bottomBar = {\n  if (a != null) {\n    $BAND { }\n  }\n},"))
    }

    private fun hasBarOfItsOwn(text: String): Boolean =
        SLOT.findAll(text).any { !isSharedBand(text.substring(it.range.last + 1)) }

    /** Whether the slot at the start of [text] holds only the shared band, maybe after an `if`. */
    private fun isSharedBand(text: String): Boolean {
        val slot = block(text)?.first?.trim() ?: return false
        val shown = slot.replaceFirst(CONDITION, "")
        val bar = if (shown.startsWith("{")) onlyBlock(shown)?.trim().orEmpty() else shown
        return bar.startsWith(BAND) && onlyBlock(bar.removePrefix(BAND)) != null
    }

    /** The inside of the `{ }` that [text] consists of; null when it is anything else. */
    private fun onlyBlock(text: String): String? =
        block(text)?.takeIf { (_, rest) -> rest.isBlank() }?.first

    /** The inside of the `{ }` that [text] starts with, and what follows it; null without one. */
    private fun block(text: String): Pair<String, String>? {
        val start = text.trimStart()
        if (!start.startsWith("{")) return null
        var depth = 0
        val end = start.indexOfFirst { char ->
            if (char == '{') depth++
            if (char == '}') depth--
            depth == 0
        }
        return if (end < 0) null else start.substring(1, end) to start.substring(end + 1)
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
        const val BAND = "TranslucentBottomBarContainer"

        /** The slot of a Scaffold, and a condition at its start. */
        val SLOT = Regex("""\bbottomBar\s*=(?!=)""")
        val CONDITION = Regex("""^if \([^)]*\)\s*""")
        val PARAMETER = Regex("""(\w+)\s*:""")
    }
}
