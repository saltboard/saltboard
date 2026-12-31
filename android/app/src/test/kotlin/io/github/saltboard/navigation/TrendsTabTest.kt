// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import io.github.saltboard.R
import io.github.saltboard.feature.trends.TrendsPeriod
import io.github.saltboard.qa.QaStart
import io.github.saltboard.qa.SyntheticApp
import io.github.saltboard.testing.LocaleRule
import io.github.saltboard.testing.settle
import io.github.saltboard.testing.settleUntil
import io.github.saltboard.testing.shows
import io.github.saltboard.testing.showsLoading
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The Trends tab in the whole app: its two lengths are one page that changes in place, so TalkBack
 * keeps its focus on the button that was tapped; the length is kept over a tab change and for the
 * next start; a rotation keeps the length and the period, the end of the process the length; and
 * the tab names of a build with a tab for each length open Trends with it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "en-rUS-w411dp-h891dp-xhdpi",
)
class TrendsTabTest {
    @get:Rule
    val locales = LocaleRule()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun theLengthChangesInPlace() {
        open { applySettings(QaStart(TrendsPeriod.Week)) }
        waitFor(R.string.period_this_week)
        val week = length(R.string.trends_length_week)
        val month = length(R.string.trends_length_month)
        week.assertIsSelected()
        month.assertIsNotSelected()
        assertInAGroup(month.fetchSemanticsNode())
        val before = month.fetchSemanticsNode()

        month.performClick()
        waitFor(R.string.period_this_month)
        month.assertIsSelected()
        week.assertIsNotSelected()
        val after = month.fetchSemanticsNode()
        assertEquals("the button is another one", before.id, after.id)
        assertEquals("the button moved", before.positionInRoot, after.positionInRoot)

        week.performClick()
        waitFor(R.string.period_this_week)
        week.assertIsSelected()
        assertEquals("back again", before.id, month.fetchSemanticsNode().id)
    }

    /** Six weeks back, to the month that holds that week, and back to the same week. */
    @Test
    fun anOlderWeekLeadsToItsMonthAndBack() {
        open { applySettings(QaStart(TrendsPeriod.Week)) }
        waitFor(R.string.period_this_week)
        repeat(6) {
            previous().performClick()
            compose.settle(SETTLE_STEPS)
        }
        val month = length(R.string.trends_length_month)
        val button = month.fetchSemanticsNode().id
        val week = previousPeriod()
        month.performClick()
        waitForCards()
        month.assertIsSelected()
        assertEquals("the button is another one", button, month.fetchSemanticsNode().id)
        assertNotEquals("the arrow still names a week", week, previousPeriod())
        length(R.string.trends_length_week).performClick()
        waitForCards()
        assertEquals("another week", week, previousPeriod())
        assertEquals("the button is another one", button, month.fetchSemanticsNode().id)
    }

    @Test
    fun theLengthIsKeptOverATabChangeAndStored() {
        val app = open { applySettings(QaStart(TrendsPeriod.Week)) }
        waitFor(R.string.period_this_week)
        length(R.string.trends_length_month).performClick()
        waitFor(R.string.period_this_month)
        tab(R.string.nav_today).performClick()
        waitFor(R.string.period_today)
        tab(R.string.nav_trends).performClick()
        waitFor(R.string.period_this_month)
        length(R.string.trends_length_month).assertIsSelected()
        assertStored(app, "Month")
    }

    @Test
    fun aRotationKeepsTheMonth() {
        val app = openAnOlderMonth()
        val month = previousPeriod()
        RuntimeEnvironment.setQualifiers("+w891dp-h411dp-land")
        compose.activityRule.scenario.recreate()
        show(app)
        val restored = hasClickAction() and hasContentDescription(month)
        compose.settleUntil(SETTLE_STEPS, "the month after \"$month\"") {
            compose.onAllNodes(restored).fetchSemanticsNodes().isNotEmpty()
        }
        waitForCards()
        assertMonthsOfTrends()
        assertEquals("another month", month, previousPeriod())
    }

    /**
     * The system ended the process in Recents: only the saved state is left, no ViewModel. The tab
     * and the length are back, at the current period (docs/ux-period-navigation.md 6).
     */
    @Test
    fun theEndOfTheProcessKeepsTheLength() {
        val app = openAnOlderMonth()
        compose.activityRule.scenario.recreate()
        compose.runOnUiThread { compose.activity.viewModelStore.clear() }
        show(app)
        waitFor(R.string.period_this_month)
        assertMonthsOfTrends()
    }

    /** Trends on the month before the last one, reached from the week. */
    private fun openAnOlderMonth(): SyntheticApp {
        val app = open { applySettings(QaStart(TrendsPeriod.Week)) }
        waitFor(R.string.period_this_week)
        length(R.string.trends_length_month).performClick()
        waitFor(R.string.period_this_month)
        repeat(2) {
            previous().performClick()
            compose.settle(SETTLE_STEPS)
        }
        waitForCards()
        return app
    }

    private fun assertMonthsOfTrends() {
        length(R.string.trends_length_month).assertIsSelected()
        tab(R.string.nav_trends).assertIsSelected()
    }

    @Test
    fun theOldMonthTabOpensTrendsWithTheMonth() = opensFrom("Month", R.string.period_this_month)

    @Test
    fun theOldWeekTabOpensTrendsWithTheWeek() = opensFrom("Week", R.string.period_this_week)

    private fun opensFrom(storedTab: String, title: Int) {
        val app = open { runBlocking { container.preferences.setLastTab(storedTab) } }
        waitFor(title)
        tab(R.string.nav_trends).assertIsSelected()
        assertStored(app, storedTab)
    }

    private fun assertStored(app: SyntheticApp, length: String) {
        val preferences = app.container.preferences
        compose.settleUntil(steps = 0, "Trends and $length, stored") {
            runBlocking {
                preferences.lastTab.first() == "Trends" &&
                    preferences.trendsLength.first() == length
            }
        }
    }

    private fun open(prepare: SyntheticApp.() -> Unit): SyntheticApp {
        val app = SyntheticApp(compose.activity)
        app.prepare()
        compose.mainClock.autoAdvance = false
        show(app)
        return app
    }

    /** As `MainActivity` does, so it can be done again after a recreation. */
    private fun show(app: SyntheticApp) = compose.runOnUiThread {
        compose.activity.setContent { SaltboardRoot(app.container) }
    }

    /** Waits for the screen with [title] in its bar and all its cards. */
    private fun waitFor(title: Int) {
        val text = compose.activity.getString(title)
        compose.settleUntil(SETTLE_STEPS, text) { compose.shows(text) }
        waitForCards()
    }

    private fun waitForCards() {
        compose.settleUntil(SETTLE_STEPS, "all cards") { !compose.showsLoading() }
        compose.settle(SETTLE_STEPS)
    }

    /** The ‹ of the top bar, whose name says which period it goes to. */
    private fun previous() = compose.onNode(
        hasClickAction() and hasContentDescription("Previous ", substring = true),
    )

    private fun previousPeriod(): String = previous().fetchSemanticsNode()
        .config[SemanticsProperties.ContentDescription].single()

    private fun length(label: Int) = compose.onNode(withRole(Role.RadioButton, label))

    private fun tab(label: Int) = compose.onNode(withRole(Role.Tab, label))

    private fun withRole(role: Role, label: Int) =
        SemanticsMatcher.expectValue(SemanticsProperties.Role, role) and
            hasText(compose.activity.getString(label))

    /** In a selectable group, Android gives a button its "1 of 2". */
    private fun assertInAGroup(button: SemanticsNode) {
        val group = generateSequence(button.parent) { it.parent }
            .firstOrNull { it.config.getOrNull(SemanticsProperties.SelectableGroup) != null }
        assertNotNull("no group", group)
        assertEquals(2, checkNotNull(group).children.size)
    }

    private companion object {
        const val SETTLE_STEPS = 20
    }
}
