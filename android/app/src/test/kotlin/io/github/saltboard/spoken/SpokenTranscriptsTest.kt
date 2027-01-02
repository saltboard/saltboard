// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.spoken

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import io.github.saltboard.BuildConfig
import io.github.saltboard.testing.ShippedLanguageRule
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * What TalkBack reads on the screens of [SpokenCases] is what the transcripts in
 * `app/src/test/spoken/` say, and keeps the [SpokenRules]. A transcript that is missing or differs
 * fails with its new content; `-PwriteSpokenTranscripts` writes it instead
 * (android/docs/spoken-transcripts.md).
 *
 * The cases are dealt out to the subclasses, which Gradle can run in a process each.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
abstract class SpokenTranscriptsTest(private val name: String) {
    private val case = SpokenCases.ALL.single { it.name == name }

    private val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain
        .outerRule(ShippedLanguageRule(LANGUAGE, "w411dp-h${case.height}dp-mdpi"))
        .around(ScreenReaderRule())
        .around(compose)

    @Test
    fun theTranscriptIsWhatIsRead() {
        val stage = SpokenStage(compose, LANGUAGE)
        val screen = stage.show(case)
        val steps = mutableListOf<SpokenChange>()
        case.steps.forEach { steps += stage.take(it, steps.lastOrNull()?.shown ?: screen) }
        val opening = stage.firstMessages.map { "Said as it opens: $it" }.distinct()
        val text = (listOf(title()) + opening + screen.stops.joinToString("\n") + steps)
            .joinToString("\n\n", postfix = "\n")
            // Every release has another one.
            .replace(BuildConfig.VERSION_NAME, "(version)")

        val file = File(FOLDER, "$name.txt")
        if (System.getProperty(WRITE) != null) {
            FOLDER.mkdirs()
            file.writeText(text)
        }
        val rules = SpokenRules(LANGUAGE, compose.activity.resources)
        val broken = SpokenExceptions.check(
            name,
            LANGUAGE,
            rules.problems(screen) + steps.flatMap(rules::problems),
            all = true,
        )
        if (!file.exists() || file.readText() != text) {
            throw AssertionError(
                "android/$file is missing or out of date. If the new text is right, commit it " +
                    "(android/docs/spoken-transcripts.md).\n${broken.joinToString("\n")}\n" +
                    "=====BEGIN $name.txt\n$text=====END $name.txt",
            )
        }
        assertEquals("rules (SpokenRules, SpokenExceptions)", "", broken.joinToString("\n"))
    }

    private fun title() = listOfNotNull(
        "TalkBack on ${case.screen}",
        case.dataSet.key,
        case.state.key,
        "sessions joined: ${case.joined}".takeIf { case.joined > 1 },
    ).joinToString(" | ")

    internal companion object {
        const val LANGUAGE = "en"
        const val PARTS = 3
        private const val WRITE = "spokenTranscripts.write"

        /** From the module folder, Gradle's working folder for tests. */
        val FOLDER = File("src/test/spoken")

        /** The parameters of subclass [part] (from 0). */
        fun part(part: Int): List<Array<Any>> =
            SpokenCases.ALL.filterIndexed { i, _ -> i % PARTS == part }.map { arrayOf(it.name) }
    }
}
