// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import io.github.saltboard.R
import io.github.saltboard.core.legal.OssLicense
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.FormatSymbols
import io.github.saltboard.navigation.SaltboardRoot
import io.github.saltboard.testing.settle
import io.github.saltboard.testing.settleUntil
import io.github.saltboard.testing.shows
import io.github.saltboard.testing.showsLoading
import java.nio.file.Files
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The QA job's scroll positions (#219) and its past day, filtered list and licence text screens
 * (#189), drawn as the job draws them ([SaltboardRoot] over a [QaContainer], on a phone-sized
 * window): a card below the window comes into view by its key, Settings reaches its end, an
 * unknown key fails the run, and the three screens open with their content.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "en-rUS-w411dp-h914dp-xxhdpi",
)
class QaScrollRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val scroller by lazy { QaScroller(compose, compose::settle) }

    @Test
    fun weekScrollsToACardBelowTheWindow() {
        render("week")
        val weight = compose.activity.getString(R.string.trends_weight_title)
        assertTrue("Weight is below the window at first", !onScreen(weight))
        scroller.scrollTo(QaScroll.parse("weight"))
        waitOnScreen("Weight", weight + "?")
    }

    @Test
    fun monthScrollsToACardByItsEnumKey() {
        render("month")
        val bodyBattery = compose.activity.getString(R.string.metric_body_battery)
        assertTrue("Body Battery is below the window at first", !onScreen(bodyBattery))
        // The card key is the enum name BodyBattery, written body-battery.
        scroller.scrollTo(QaScroll.parse("body-battery"))
        waitOnScreen("Body Battery", bodyBattery)
    }

    @Test
    fun settingsScrollsToItsEnd() {
        render("settings")
        val contributors = compose.activity.getString(R.string.settings_contributors)
        assertTrue("About is below the window at first", !onScreen(contributors))
        scroller.scrollTo(QaScroll.End)
        waitOnScreen("About", contributors)
    }

    @Test
    fun anOffsetScrollsDownByItsDp() {
        render("settings")
        assertEquals(0f, scrolled(), 0f)
        scroller.scrollTo(QaScroll.parse("300"))
        // The collapsing title bar takes its part of the first scroll, as under a finger.
        val first = scrolled()
        assertTrue("scrolled $first px", first > 0f && first <= 300 * compose.density.density + 2f)
        scroller.scrollTo(QaScroll.parse("300"))
        assertEquals(first + 310 * compose.density.density, scrolled(), 2f)
    }

    @Test
    fun anUnknownCardKeyFails() {
        render("week")
        val error = assertThrows(QaInputException::class.java) {
            scroller.scrollTo(QaScroll.parse("no-such-card"))
        }
        assertTrue(error.message, error.message.orEmpty().contains("no card with this key"))
    }

    @Test
    fun aScreenWithoutCardKeysFailsForAKey() {
        render("settings")
        val error = assertThrows(QaInputException::class.java) {
            scroller.scrollTo(QaScroll.parse("weight"))
        }
        assertTrue(error.message, error.message.orEmpty().contains("no card keys"))
    }

    @Test
    fun thePastDayOpensWithItsCards() {
        render("day")
        val strings = compose.activity
        assertTrue("title", onScreen(strings.getString(R.string.period_yesterday)))
        assertTrue("attribution", onScreen(strings.getString(R.string.source_garmin), true))
        // The rings of the hero card and the sleep card, as on Today.
        assertTrue("steps ring", onScreen(strings.getString(R.string.metric_steps)))
        assertTrue("sleep card", onScreen(strings.getString(R.string.today_sleep_title)))
    }

    @Test
    fun theFilteredActivitiesListShowsTheNewestActivity() {
        val account = render("activities-filtered")
        assertTrue(onScreen(account.activities.first().type.title))
    }

    @Test
    fun theLicenceTextOpens() {
        render("licence-text")
        assertTrue("title", onScreen(OssLicense.Apache2.title))
        // The licence's own text from the app's asset, from its first lines on.
        listOf("Version 2.0, January 2004", "TERMS AND CONDITIONS FOR USE", "1. Definitions.")
            .forEach { assertTrue(it, startsOnScreen(it)) }
    }

    /** Draws [screen] with the typical day, loaded, as the job does; returns its account. */
    private fun render(screen: String): SyntheticAccount {
        val qaScreen = QaScreen.parse(screen)
        val account =
            SyntheticAccount(QaDataSet.TypicalDay, LocalDateTime.now(), ZoneId.systemDefault())
        val container = QaContainer(
            compose.activity,
            SyntheticGarminRepository(account, QaState.Loaded),
            Locale.US,
            signedIn = true,
            dir = Files.createTempDirectory("qa-prefs").toFile(),
        )
        runBlocking {
            container.applySettings(
                QaAppSettings.parse(""),
                ScreenshotRenderTest.startTab(qaScreen),
            )
        }
        val route = ScreenshotRenderTest.launchRoute(qaScreen, account)
        AppLocale.load(container.appLanguage)
        FormatSymbols.load(compose.activity.resources)
        compose.mainClock.autoAdvance = false
        compose.setContent { SaltboardRoot(container, route) }
        val content = contentOf(screen, account)
        compose.settleUntil(SETTLE_STEPS, "$screen, loaded, with \"$content\"") {
            compose.shows(content, substring = true) && !compose.showsLoading()
        }
        return account
    }

    /** A text [screen] shows once its content is there. */
    private fun contentOf(screen: String, account: SyntheticAccount): String = when (screen) {
        "week", "month" -> compose.activity.getString(R.string.trends_totals_title)
        "day" -> compose.activity.getString(R.string.today_sleep_title)
        "settings" -> compose.activity.getString(R.string.settings_units_item)
        "activities-filtered" -> account.activities.first().type.title
        "licence-text" -> "1. Definitions."
        else -> error("no content for $screen")
    }

    /**
     * Whether a node with [text] is shown in the window: its bounds, clipped by the scrolling
     * parents (a node scrolled out of a column has no height left), have a height inside it.
     */
    private fun onScreen(text: String, substring: Boolean = false): Boolean {
        val window = compose.onRoot().fetchSemanticsNode().boundsInRoot
        return compose.onAllNodes(hasText(text, substring = substring), useUnmergedTree = true)
            .fetchSemanticsNodes()
            .map { it.boundsInRoot }
            .any { it.height > 1f && it.top >= window.top && it.bottom <= window.bottom }
    }

    /** Waits until [text] of the card [name] is in the window: a card loads on its own. */
    private fun waitOnScreen(name: String, text: String) =
        compose.settleUntil(steps = 0, "$name is in the window") { onScreen(text) }

    /** Whether a node holding [text] starts inside the window (a long text runs on below it). */
    private fun startsOnScreen(text: String): Boolean {
        val window = compose.onRoot().fetchSemanticsNode().boundsInRoot
        return compose.onAllNodes(hasText(text, substring = true), useUnmergedTree = true)
            .fetchSemanticsNodes()
            .map { it.boundsInRoot }
            .any { it.height > 1f && it.top >= window.top && it.top < window.bottom }
    }

    /** How far the screen's vertical scroller is scrolled, in px. */
    private fun scrolled(): Float = compose.onAllNodes(
        SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange),
    ).fetchSemanticsNodes().maxOf { it.config[SemanticsProperties.VerticalScrollAxisRange].value() }

    private companion object {
        const val SETTLE_STEPS = 40
    }
}
