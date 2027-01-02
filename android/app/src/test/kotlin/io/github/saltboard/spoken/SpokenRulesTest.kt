// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.spoken

import io.github.saltboard.spoken.ReaderNode.Flag
import io.github.saltboard.testing.ShippedLanguageRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Each of the [SpokenRules] finds what it is about, and an exception goes with its fault. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class SpokenRulesTest {
    @get:Rule
    val locales = ShippedLanguageRule("en")

    private fun problems(vararg texts: String, flags: Set<Flag> = setOf(Flag.Stop)) =
        SpokenRules("en", RuntimeEnvironment.getApplication().resources)
            .problems(SpokenScreen(stop(texts.toList(), flags), windows = 1))

    private fun stop(texts: List<String>, flags: Set<Flag>): ReaderNode = ReaderNode(
        id = 1,
        written = null,
        description = null,
        state = null,
        role = null,
        before = null,
        actions = emptyMap(),
        tap = null,
        longPress = null,
        flags = flags,
        place = null,
        children = texts.mapIndexed { i, text ->
            stop(emptyList(), emptySet()).copy(id = i + 2, written = text)
        },
    )

    private fun broken(vararg texts: String) =
        problems(*texts).map { it.rule to it.what }.distinct()

    @Test
    fun theRulesFindWhatIsReadWrong() {
        assertEquals(listOf(SpokenRule.Sign to "·"), broken("Offline · saved"))
        assertEquals(listOf(SpokenRule.Range to "4 – 10"), broken("Dec 4 – 10"))
        assertEquals(listOf(SpokenRule.Unit to "km"), broken("7.8 km a day"))
        assertEquals(listOf(SpokenRule.Abbreviation to "Avg"), broken("Avg pace"))
        assertEquals(listOf(SpokenRule.Name to "VO2max"), broken("VO2max, 47"))
        assertEquals(
            listOf(SpokenRule.Twice to "Heart rate"),
            broken("Heart rate", "Heart rate 52"),
        )
        assertEquals(listOf(SpokenRule.Twice to "Pace"), broken("Pace, Pace"))
        val unnamed = problems(flags = setOf(Flag.Clickable)).map { it.rule }
        assertEquals(listOf(SpokenRule.Nameless), unnamed)
        assertEquals(listOf(SpokenRule.Decoration), problems("…").map { it.rule })
    }

    @Test
    fun theRulesLeaveWordsAlone() = listOf(
        "7.8 kilometers, 5:41 per kilometer",
        "Body Battery & stress, 45%",
        "Garmin didn't answer. Try again — in a moment.",
        "12/17/2026",
        "The map of 5 maps",
    ).forEach { assertEquals(it, emptyList<Any>(), broken(it)) }

    @Test
    fun anExceptionGoesWithItsFault() {
        fun check(vararg texts: String) =
            SpokenExceptions.check("language", "en", problems(*texts), all = true)
        assertEquals(emptyList<String>(), check("English"))
        assertTrue(check("Offline · saved").single().startsWith("Sign: "))

        val solved = SpokenExceptions.check("all-metrics", "en", problems("Steps"), all = true)
        assertTrue("$solved", solved.single().startsWith("Solved, take all-metrics out"))
    }

    /** An exception on a screen that is not written down would never be checked. */
    @Test
    fun everyExceptionIsOnATranscript() {
        val names = SpokenCases.ALL.map { it.name }.toSet()
        assertEquals(emptySet<String>(), SpokenExceptions.ALL.flatMap { it.on }.toSet() - names)
    }
}
