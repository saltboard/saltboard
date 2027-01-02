// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.spoken

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.qa.QaDataSet
import io.github.saltboard.testing.ShippedLanguageRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The [SpokenRules] in every shipped language, on the screens with the most values, in the units of
 * the language's region. English has them on every screen in kilometers ([SpokenTranscriptsTest]);
 * Polish, whose labels are shortened in the most places, has more screens than the others.
 *
 * The cases are dealt out to the subclasses, which Gradle can run in a process each.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
abstract class SpokenLanguagesTest(private val language: String, private val name: String) {
    private val case = (SCREENS + MORE_SCREENS).single { it.name == name }

    private val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain
        .outerRule(ShippedLanguageRule(language, "w411dp-h${case.height}dp-mdpi"))
        .around(ScreenReaderRule())
        .around(compose)

    @Test
    fun theRulesHold() {
        val screen = SpokenStage(compose, language).show(case)
        val read = screen.stops.map { it.spoken }
        assertTrue("$read", read.sumOf { it.length } > FEWEST_LETTERS)
        val problems = SpokenRules(language, compose.activity.resources).problems(screen)
        // In English the exceptions are also about the steps, which are not taken here.
        val all = language != SpokenTranscriptsTest.LANGUAGE
        val broken = SpokenExceptions.check(name, language, problems, all)
        assertEquals("", broken.joinToString("\n"))
        WORDS[language to name].orEmpty().forEach { words ->
            assertTrue("“$words” in $read", read.any { it.contains(words, ignoreCase = true) })
        }
    }

    internal companion object {
        const val PARTS = 3

        /** Fewer would be a page that has not come up. */
        private const val FEWEST_LETTERS = 150

        private fun screen(screen: String, dataSet: QaDataSet = QaDataSet.TypicalDay) =
            SpokenCase(screen, dataSet, settings = "")

        private val SCREENS = listOf(
            screen("today"),
            screen("week"),
            screen("me", QaDataSet.ChangingMonths),
            screen("activity-detail", QaDataSet.RunWithLaps),
            screen("metric-sleep"),
            screen("metric-weight"),
            screen("settings"),
        )

        private val MORE_SCREENS = listOf(
            screen("all-metrics"),
            screen("activities", QaDataSet.EverySport).copy(height = 1300),
            screen("activity-detail", QaDataSet.WakesurfSession),
            screen("activity-detail", QaDataSet.PoolSwim),
            screen("activity-detail", QaDataSet.RoadRide),
            screen("joined-session", QaDataSet.TwoWakesurfSessions).copy(joined = 2),
            screen("share-screen", QaDataSet.RunWithLaps),
            screen("arrange-today"),
            screen("metric-heart-rate"),
            screen("metric-body-battery"),
            screen("metric-vo2-max-all", QaDataSet.Vo2MaxSixYears),
            screen("metric-fitness-age"),
        )

        /** Labels that are short on the screen and have to be read in whole words. */
        private val WORDS = mapOf(
            ("pl" to "today") to listOf("Tętno spoczynkowe"),
            ("pl" to "activity-detail_run-with-laps") to listOf("Średnie tempo"),
            ("pl" to "activity-detail_wakesurf-session") to listOf("Maksymalna prędkość"),
        )

        private val CASES: List<Array<Any>> = AppLocale.SHIPPED.flatMap { language ->
            val screens = if (language == "pl") SCREENS + MORE_SCREENS else SCREENS
            screens.map { arrayOf(language, it.name) }
        }

        /** The parameters of subclass [part] (from 0). */
        fun part(part: Int): List<Array<Any>> = CASES.filterIndexed { i, _ -> i % PARTS == part }
    }
}
