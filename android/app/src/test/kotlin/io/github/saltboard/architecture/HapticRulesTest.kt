// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.architecture

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The one haptic rule for taps (android/docs/design.md §8) holds for new code, too: a page opens
 * through `TapNavigator`, a link out through `linkOut`, and every feedback type comes from
 * `SaltboardHaptic`. Navigation that no tap asks for is silent and listed in [WITHOUT_A_TAP].
 */
class HapticRulesTest {
    private val root = listOf(File("src/main/kotlin"), File("app/src/main/kotlin"))
        .first { it.isDirectory }
        .resolve("io/github/saltboard")

    /** The lines of code that [match], as "file: line", but for the files in [except]. */
    private fun lines(match: Regex, vararg except: String): List<String> =
        root.walkTopDown().filter { it.extension == "kt" }.flatMap { file ->
            val path = file.relativeTo(root).invariantSeparatorsPath
            code(file).filter { path !in except && match.containsMatchIn(it) }.map { "$path: $it" }
        }.sorted().toList()

    /** The trimmed lines of [file] without imports and comments. */
    private fun code(file: File): List<String> = file.readLines().map { it.trim() }
        .filterNot { it.startsWith("import ") || it.startsWith("*") || it.startsWith("/") }

    @Test
    fun pagesOpenThroughTheTapNavigator() = assertEquals(
        "Open a page with TapNavigator.open, which clicks; list navigation without a tap here",
        WITHOUT_A_TAP,
        lines(NAVIGATE, "navigation/TapNavigator.kt"),
    )

    @Test
    fun feedbackTypesComeFromSaltboardHaptic() = assertEquals(
        "Play a SaltboardHaptic",
        emptyList<String>(),
        lines(FEEDBACK_TYPE, "core/ui/haptics/SaltboardHaptic.kt"),
    )

    @Test
    fun linksOutClick() {
        // Browser.kt declares the links and falls back from one to the other.
        val raw = root.walkTopDown().filter { it.extension == "kt" && it.name != "Browser.kt" }
            .flatMap { file ->
                // The call is on the line of its linkOut or on the next one.
                (listOf("") + code(file)).zipWithNext()
                    .filter { (_, line) -> LINK.containsMatchIn(line) }
                    .filterNot { (before, line) -> "linkOut {" in line || "linkOut {" in before }
                    .map { (_, line) -> "${file.name}: $line" }
            }.toList()
        assertEquals("Open links with linkOut { … }, which clicks", emptyList<String>(), raw)
    }

    private companion object {
        val NAVIGATE = Regex("""\bnavigate\b""")
        val FEEDBACK_TYPE = Regex("""\bHapticFeedbackType\b|\bperformHapticFeedback\b""")
        val LINK = Regex(
            """\b(?:openInBrowser|openInGarminConnect|openActivityInGarminConnect|""" +
                """openGarminConnectApp|openEmail)\b""",
        )

        /**
         * A tab, which clicks in its button (a drag along the bar has ticked), the start page of a
         * QA render, the login after a sign-out and Today after a reset, the one activity left of
         * joined sessions, and Today after a sign-in.
         */
        val WITHOUT_A_TAP = listOf(
            "navigation/SaltboardApp.kt: " +
                "launchRoute?.takeIf { signedIn }?.let { navController.navigate(it) }",
            "navigation/SaltboardApp.kt: navigate(destination.route) {",
            "navigation/SaltboardApp.kt: navigate(route) {",
            "navigation/SaltboardNavHost.kt: navController.navigate(ActivityDetailRoute(id)) {",
            "navigation/SaltboardNavHost.kt: navController.navigate(TodayRoute) {",
        )
    }
}
