// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import io.github.saltboard.R
import io.github.saltboard.core.ui.Bidi
import io.github.saltboard.navigation.SaltboardRoot
import io.github.saltboard.testing.Abbreviations
import io.github.saltboard.testing.ShippedLanguageRule
import io.github.saltboard.testing.settleUntil
import io.github.saltboard.testing.talkBackText
import java.time.DayOfWeek
import java.time.format.TextStyle
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * TalkBack reads no abbreviated label on any screen with values ([Abbreviations]): each one goes
 * through its spoken form (`SpokenLabels.kt`), also inside the sentence of a card. The whole app is
 * drawn as the QA job draws it, in a window that holds a whole page, in English and in Polish,
 * whose labels are shortened in other places. That every language has the spoken forms is
 * `SpokenLabelsTest`'s job.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class SpokenLabelsScreensTest(
    private val language: String,
    private val screen: String,
    private val dataSet: String,
) {
    private val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: RuleChain =
        RuleChain.outerRule(ShippedLanguageRule(language, WHOLE_PAGE)).around(compose)

    @Test
    fun noAbbreviationIsRead() {
        val qaScreen = QaScreen.parse(screen)
        val app = SyntheticApp(
            compose.activity,
            QaDataSet.parse(dataSet),
            phone = QaRequest.systemLocale(language),
        )
        app.applySettings(ScreenshotRenderTest.start(qaScreen))
        if (qaScreen.kind == QaScreen.Kind.JoinedSession) {
            val ids = app.account.activities.take(2).map { it.id }.reversed()
            runBlocking { app.container.outings.edit { it.join(ids) } }
        }
        val route = ScreenshotRenderTest.launchRoute(qaScreen, app.account)
        compose.mainClock.autoAdvance = false
        compose.setContent { SaltboardRoot(app.container, route) }
        val loading = compose.activity.getString(R.string.metric_loading_value)
        compose.settleUntil(LOAD_STEPS, "$screen, loaded") {
            compose.onAllNodes(
                SemanticsMatcher("loads") { node ->
                    node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
                        .any { it.endsWith(loading) }
                },
                useUnmergedTree = true,
            ).fetchSemanticsNodes().isEmpty()
        }

        val folder = if (language == "en") "values" else "values-$language"
        val read = compose.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes()
            .flatMap { root -> root.children.map { it.talkBackText() } }
            .map(Bidi::strip)
        assertTrue("$read", read.sumOf { it.length } > FEWEST_LETTERS)
        val short = read.map(::withoutWeekdays).flatMap { it.split(", ", ". ") }
            .filter { Abbreviations.inText(folder, it).isNotEmpty() }
        assertEquals("read as written", emptyList<String>(), short.distinct())
    }

    /**
     * [text] without the short names of its weekdays, alone between two commas or as a range: they
     * come from the date formats and can look like a label ("śr." is also Polish for Wednesday).
     */
    private fun withoutWeekdays(text: String): String {
        val locale = QaRequest.systemLocale(language)
        val day = DayOfWeek.entries.joinToString("|", "(?:", ")") {
            Regex.escape(it.getDisplayName(TextStyle.SHORT, locale))
        }
        // The spaces around the dash of a range are not the usual ones.
        return text.replace(Regex("""$day\p{Z}*\p{Pd}\p{Z}*$day"""), "")
            .split(", ").filterNot { it.matches(Regex(day)) }.joinToString(", ")
    }

    companion object {
        private const val LOAD_STEPS = 40
        private const val WHOLE_PAGE = "w411dp-h6000dp-mdpi"

        /** Fewer would be a page that has not come up. */
        private const val FEWEST_LETTERS = 150

        private val SCREENS = listOf(
            "today" to QaDataSet.TypicalDay,
            "week" to QaDataSet.TypicalDay,
            "me" to QaDataSet.ChangingMonths,
            "all-metrics" to QaDataSet.TypicalDay,
            "activities" to QaDataSet.EverySport,
            "activity-detail" to QaDataSet.RunWithLaps,
            "activity-detail" to QaDataSet.WakesurfSession,
            "activity-detail" to QaDataSet.PoolSwim,
            "activity-detail" to QaDataSet.RoadRide,
            "joined-session" to QaDataSet.TwoWakesurfSessions,
            "share-screen" to QaDataSet.RunWithLaps,
            "arrange-today" to QaDataSet.TypicalDay,
            "settings" to QaDataSet.TypicalDay,
            "metric-heart-rate" to QaDataSet.TypicalDay,
            "metric-body-battery" to QaDataSet.TypicalDay,
            "metric-sleep" to QaDataSet.TypicalDay,
            "metric-vo2-max-all" to QaDataSet.Vo2MaxSixYears,
            "metric-fitness-age" to QaDataSet.TypicalDay,
        )

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0} {1} {2}")
        fun screens(): List<Array<Any>> = listOf("en", "pl").flatMap { language ->
            SCREENS.map { (screen, dataSet) -> arrayOf<Any>(language, screen, dataSet.key) }
        }
    }
}
