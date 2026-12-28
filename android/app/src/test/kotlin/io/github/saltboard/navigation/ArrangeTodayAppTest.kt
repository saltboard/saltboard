// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import io.github.saltboard.data.model.TodayArrangement
import io.github.saltboard.data.model.TodayCard
import io.github.saltboard.qa.QaDataSet
import io.github.saltboard.qa.QaStart
import io.github.saltboard.qa.SyntheticApp
import io.github.saltboard.testing.LocaleRule
import io.github.saltboard.testing.settle
import io.github.saltboard.testing.settleUntil
import io.github.saltboard.testing.shows
import io.github.saltboard.testing.showsLoading
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * "Arrange Today" in the whole app: from the end of Today and from the settings, applied when the
 * person comes back, and with every card hidden. The window is tall, so every card is composed.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "en-rUS-w411dp-h2400dp-mdpi",
)
class ArrangeTodayAppTest {
    @get:Rule
    val locales = LocaleRule()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun aCardHiddenFromTheEndOfTodayIsGoneAndComesBack() {
        val app = open(QaStart())
        waitForCards()
        assertTrue(reads("Calories so far"))
        turnCalories()
        waitForCards()
        assertFalse("calories", reads("Calories so far"))
        assertTrue("sleep", reads("Sleep, "))
        val stored = runBlocking { app.container.preferences.todayArrangement.first() }
        assertTrue("$stored", stored == TodayArrangement(hidden = setOf(TodayCard.Calories)))
        turnCalories()
        compose.settleUntil(STEPS, "the calories again") { reads("Calories so far") }
    }

    /** Today, its page, the switch of the calories, and back. */
    private fun turnCalories() {
        button(TITLE).performClick()
        compose.settleUntil(STEPS, "the list") { compose.shows("Restore the default order") }
        compose.onNode(isToggleable() and hasContentDescription("Calories, ", substring = true))
            .performClick()
        compose.settle(STEPS)
        back()
    }

    @Test
    fun theSettingsLeadThere() {
        open(QaStart(TopLevelDestination.Me))
        val gear = hasContentDescription("Settings") and hasClickAction()
        compose.settleUntil(STEPS, "Me") {
            compose.onAllNodes(gear).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(gear).performClick()
        compose.settleUntil(STEPS, "the settings") { compose.shows(TITLE) }
        button(TITLE).performClick()
        compose.settleUntil(STEPS, "the list") { compose.shows("Restore the default order") }
        back()
        compose.settleUntil(STEPS, "the settings again") { compose.shows("Show weight") }
    }

    @Test
    fun withEveryCardHiddenTodayIsStillWhole() {
        open(QaStart(), settings = "today_hidden=all")
        waitForCards()
        assertTrue("steps", reads("Steps, "))
        assertFalse("sleep", reads("Sleep, "))
        assertFalse("vitals", reads("Resting heart rate, "))
        button(TITLE).assertExists()
    }

    /** What the phone has saved of the last weeks tells what this watch never sends. */
    @Test
    fun aCardWithoutDataStaysInTheListAndSaysSo() {
        open(QaStart(), dataSet = QaDataSet.NoSpo2)
        waitForCards()
        assertFalse(reads("Blood oxygen"))
        button(TITLE).performClick()
        compose.settleUntil(STEPS, "the note of the blood oxygen") {
            reads("Blood oxygen (SpO2), 8 of 9, No data from your watch yet")
        }
    }

    private fun open(
        start: QaStart,
        settings: String = "",
        dataSet: QaDataSet = QaDataSet.TypicalDay,
    ): SyntheticApp {
        val app = SyntheticApp(compose.activity, dataSet)
        app.applySettings(start, settings)
        compose.mainClock.autoAdvance = false
        compose.setContent { SaltboardRoot(app.container) }
        return app
    }

    private fun waitForCards() {
        compose.settleUntil(STEPS, "Today with its cards") {
            compose.shows(TITLE) && !compose.showsLoading()
        }
        compose.settle(STEPS)
    }

    private fun back() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.settle(STEPS)
    }

    private fun button(text: String) = compose.onNode(hasText(text) and hasClickAction())

    /** Whether TalkBack reads something that begins with [words]. */
    private fun reads(words: String): Boolean = compose.onAllNodes(
        SemanticsMatcher("begins with $words") { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
                .any { it.startsWith(words) }
        },
    ).fetchSemanticsNodes().isNotEmpty()

    private companion object {
        const val STEPS = 20
        const val TITLE = "Arrange Today"
    }
}
