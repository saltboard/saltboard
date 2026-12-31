// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.architecture

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Fully rounded elements have round ends whatever "Smooth corners" says (android/docs/design.md
 * §2.3): every button and toggle takes its shapes from [SOURCE], and only `SaltboardCorners.Full`
 * is a pill by its percentage. The outline of a corner of half the shorter side is held by
 * `SmoothCornersTest`.
 *
 * It reads the source as text. It does not see a pill with a fixed radius a little below half its
 * height, a shape that reaches a button through a wrapper of its own, or what Material draws inside
 * its own components. It rejects every floating action button: the app has none, so there are no
 * shapes for one in [SOURCE].
 */
class ButtonShapeRulesTest {
    private val root: File = listOf(File("src/main/kotlin"), File("app/src/main/kotlin"))
        .first { it.isDirectory }
        .resolve("io/github/saltboard")

    @Test
    fun buttonsTogglesAndPillsHaveNoShapeOfTheirOwn() {
        val found = root.walkTopDown().filter { it.extension == "kt" }.flatMap { file ->
            violations(file.relativeTo(root).invariantSeparatorsPath, file.readText())
        }.toList()
        assertEquals(
            "Use the shapes of $SOURCE, and SaltboardCorners.Full for a pill",
            emptyList<String>(),
            found,
        )
    }

    @Test
    fun theRuleFindsEveryShapeOfItsOwn() {
        fun found(code: String) = violations("feature/x/A.kt", code).size
        assertEquals(0, found("Button(onClick = { go(1) }, shapes = saltboardButtonShapes()) {"))
        assertEquals(0, found("// Button(onClick)\nfun Button(shape: Shape)"))
        assertEquals(0, found("RadioButton(selected, null)"))
        assertEquals(1, found("Button(onClick = onClick) { Text(a) }"))
        assertEquals(1, found("TextButton(\n  onClick = { f(a, b) },\n  shape = tile,\n)"))
        assertEquals(1, found("ToggleButton(on, change, shapes = shapes)"))
        assertEquals(1, found("FloatingActionButton(onClick, shape = tile)"))
        assertEquals(1, found("val own = ButtonShapes(tile, tile)"))
        assertEquals(1, found("val own = ToggleButtonDefaults.shapesFor(size)"))
        assertEquals(1, found("corners.shape(half, half, CornerSize(50), half)"))
        assertEquals(0, found("shape.copy(bottomEnd = CornerSize(0.dp))"))
        assertEquals(0, violations(PASSES_ON, "ToggleButton(on, change, shapes = shapes)").size)
    }

    private fun violations(path: String, text: String): List<String> {
        if (path == SOURCE) return emptyList()
        // Comments blanked, so that the line numbers stay.
        val code = text.lines().joinToString("\n") { line ->
            if (COMMENT.containsMatchIn(line)) "" else line
        }
        val calls = BUTTON.findAll(code).filterNot { call ->
            val shapes = SHAPES.findAll(arguments(code, call.range.last + 1)).toList()
            shapes.any() && shapes.all {
                val value = it.groupValues[2]
                it.groupValues[1] == "shapes" &&
                    (OF_THE_APP.matches(value) || (path == PASSES_ON && value == "shapes"))
            }
        }
        return (calls + OWN_SHAPE.findAll(code)).map { call ->
            "$path:${code.take(call.range.first).count { it == '\n' } + 1} ${call.value}"
        }.toList()
    }

    /** The arguments of the call whose bracket opens before [start], without nested ones. */
    private fun arguments(code: String, start: Int): String = buildString {
        var depth = 0
        for (char in code.drop(start)) {
            if (char in ")}]") depth--
            if (depth < 0) break
            if (depth == 0) append(char)
            if (char in "({[") depth++
        }
    }

    private companion object {
        const val SOURCE = "core/ui/components/ComponentShapes.kt"

        /** Gives its private button the shapes of [SOURCE] through a parameter. */
        const val PASSES_ON = "core/ui/components/ConnectedChoiceRow.kt"

        val COMMENT = Regex("""^\s*(?:\*|/[/*])""")
        val BUTTON = Regex(
            """(?<![\w.]|fun )(?:Elevated|Filled|FilledTonal|Outlined|Text)?""" +
                """(?:(?:Icon)?(?:Toggle)?|""" +
                """(?:Small|Medium|Large|Extended)?FloatingAction)Button\(""",
        )

        /** An argument that names a shape, and the first word of its value. */
        val SHAPES = Regex("""\b(shapes?)\s*=\s*(\w+)""")
        val OF_THE_APP = Regex("""saltboard\w+Shapes""")
        val OWN_SHAPE = Regex(
            """\b(?:Icon)?(?:Toggle)?ButtonShapes\(|""" +
                """\bButtonGroupDefaults\.connected\w+Shapes?\b|""" +
                """\b(?:Icon)?(?:Toggle)?ButtonDefaults\.\w*[sS]hape\w*|""" +
                """\bCornerSize\(\s*(?:percent\s*=\s*)?\d+\s*\)""",
        )
    }
}
