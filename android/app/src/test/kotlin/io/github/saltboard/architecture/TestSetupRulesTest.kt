// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.architecture

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The tests set up the compose rule, the main dispatcher, the locale, files, the real repository
 * and the real prefetcher one way (`android/docs/patterns.md`, "Tests"): the compose rule is the
 * one of `junit4.v2`, and what a rule or builder of `testing/` does is not written by hand anywhere
 * else.
 */
class TestSetupRulesTest {
    private val root: File = listOf(File("src/test/kotlin"), File("app/src/test/kotlin"))
        .first { it.isDirectory }

    private val sources: Map<String, String> = root.walkTopDown().filter { it.extension == "kt" }
        .associate { it.name to it.readText() }

    @Test
    fun setupGoesThroughTheSharedRulesAndBuilders() {
        ONLY_IN.forEach { (call, allowed) ->
            val found = sources.filterValues(call::containsMatchIn).keys
            assertEquals("$call outside its place", emptySet<String>(), found - allowed)
            assertEquals("$call no longer in", emptySet<String>(), allowed - found)
        }
    }

    /** A test that changes the locale has the rule that puts it back. */
    @Test
    fun everyLocaleChangeIsPutBack() {
        val changing = sources.filterValues(CHANGES_LOCALE::containsMatchIn) - OWN_LOCALE
        assertTrue("the pattern finds nothing", changing.isNotEmpty())
        val withoutRule = changing.filterValues { !LOCALE_RULE.containsMatchIn(it) }.keys
        assertEquals(emptySet<String>(), withoutRule)
    }

    private companion object {
        /** A call and the only files that make it. */
        val ONLY_IN = mapOf(
            Regex("""Dispatchers\.setMain\(""") to setOf("MainDispatcherRule.kt"),
            Regex("""AppLocale\.unload\(""") to setOf("LocaleRule.kt"),
            Regex("""\bDefaultGarminRepository\(""") to setOf("GarminRepositories.kt"),
            Regex("""\bPrefetcher\(""") to setOf("Prefetchers.kt"),
            // Their `v2` variants queue coroutines as the app does (patterns.md, "Tests").
            Regex("""ui\.test\.(junit4\.(create\w*ComposeRule|\*)|run\w*ComposeUiTest)""") to
                emptySet(),
            // Folders that outlive one test: of the whole JVM, or of an app that still writes.
            Regex("""createTemp(Directory|File)\(""") to setOf(
                "TestContext.kt",
                "PictureServer.kt",
                "SyntheticApp.kt",
                "ColorStyleAppTest.kt",
                "ScreenshotRenderTest.kt",
            ),
        )

        /** Everything [LocaleRule][io.github.saltboard.testing.LocaleRule] puts back. */
        val CHANGES_LOCALE = Regex(
            """\bLocale\.setDefault\(|AppLocale\.(load\(|shipped = )|""" +
                """(Format|Unit)Symbols\.(load|use)\(|\bSyntheticApp\(""",
        )
        val LOCALE_RULE = Regex("""\b(LocaleRule|ShippedLanguageRule|ArabicPhoneRule)\(""")

        /**
         * The synthetic app itself, and the render job, whose phone's settings are its own rule.
         */
        val OWN_LOCALE = setOf("SyntheticApp.kt", "ScreenshotRenderTest.kt")
    }
}
