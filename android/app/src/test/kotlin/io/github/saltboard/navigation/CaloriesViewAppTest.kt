// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import io.github.saltboard.feature.trends.TrendsPeriod
import io.github.saltboard.qa.QaStart
import io.github.saltboard.qa.SyntheticApp
import io.github.saltboard.testing.LocaleRule
import io.github.saltboard.testing.settle
import io.github.saltboard.testing.settleUntil
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * What the page of the calories opens with in the whole app: the number of the card that was
 * tapped, all calories from Today and the active ones from Trends; the choice then holds on every
 * day of the page.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "en-rUS-w411dp-h2400dp-mdpi",
)
class CaloriesViewAppTest {
    @get:Rule
    val locales = LocaleRule()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun todayOpensAllCaloriesAndTheChoiceHoldsOnAnotherDay() {
        open(QaStart(), card = "Calories so far, ")
        choice("All").assertIsSelected()
        choice("Active").performClick()
        compose.settle(STEPS)
        choice("Active").assertIsSelected()
        compose.onAllNodes(hasClickAction() and hasContentDescription("Previous", substring = true))
            .onFirst().performClick()
        compose.settle(STEPS)
        choice("Active").assertIsSelected()
    }

    @Test
    fun trendsOpensTheActiveCalories() {
        open(QaStart(TrendsPeriod.Week), card = "Active kilocalories, ")
        choice("Active").assertIsSelected()
    }

    private fun open(start: QaStart, card: String) {
        val app = SyntheticApp(compose.activity)
        app.applySettings(start)
        compose.mainClock.autoAdvance = false
        compose.setContent { SaltboardRoot(app.container) }
        val tapped = compose.onAllNodes(
            hasClickAction() and hasContentDescription(card, substring = true),
        )
        compose.settleUntil(STEPS, card) { tapped.fetchSemanticsNodes().isNotEmpty() }
        tapped.onFirst().performClick()
        compose.settleUntil(STEPS, "the page of the calories") {
            choices("All").fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun choices(view: String) =
        compose.onAllNodes(isSelectable() and hasContentDescription("Calories, $view"))

    /** The choice on the shown day; the pages beside it have the same one. */
    private fun choice(view: String): SemanticsNodeInteraction = choices(view).onFirst()

    private companion object {
        const val STEPS = 20
    }
}
