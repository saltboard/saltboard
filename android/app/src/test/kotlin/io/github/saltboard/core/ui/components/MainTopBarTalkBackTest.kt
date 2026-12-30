// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import io.github.saltboard.R
import io.github.saltboard.core.ui.PeriodKind
import io.github.saltboard.testing.InWindow
import io.github.saltboard.testing.ShippedLanguageRule
import io.github.saltboard.testing.WindowSize
import io.github.saltboard.testing.assertReadsOnly
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * What TalkBack reads and offers on the top bar: title and date as one heading that opens the
 * picker, read again when the period changes; arrows that name the day they go to; and a way back
 * to today also where no button shows it.
 */
@RunWith(RobolectricTestRunner::class)
// Whether a button fits is measured in the real fonts.
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class MainTopBarTalkBackTest {
    private val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(ShippedLanguageRule("en")).around(compose)

    private var title by mutableStateOf("Dec 21")
    private val done = mutableListOf<String>()

    private fun show(size: WindowSize, isCurrent: Boolean = false) {
        compose.setContent {
            InWindow(size) {
                SaltboardMainTopBar(
                    title = title,
                    subtitle = "Monday",
                    period = BarPeriod(
                        order = 1,
                        kinds = listOf(PeriodKind.Day),
                        isCurrent = isCurrent,
                        canGoBack = true,
                        canGoForward = !isCurrent,
                        labels = dayBarLabels(LocalDate.parse("2026-12-21")),
                        actions = BarPeriodActions(
                            onOpenPicker = { done += "picker" },
                            onPrevious = { done += "previous" },
                            onNext = { done += "next" },
                            onGoToCurrent = { done += "current" },
                        ),
                    ),
                )
            }
        }
        compose.waitForIdle()
    }

    private fun headings(): List<SemanticsNode> = compose.onAllNodes(
        SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading),
        useUnmergedTree = true,
    ).fetchSemanticsNodes()

    private fun string(id: Int) = compose.activity.getString(id)

    @Test
    fun titleAndDateAreOneHeadingThatOpensThePicker() {
        show(PHONE)
        val heading = headings().single()
        heading.assertReadsOnly("Dec 21, Monday")
        assertEquals(Role.Button, heading.config[SemanticsProperties.Role])
        val click = heading.config[SemanticsActions.OnClick]
        assertEquals(string(R.string.period_choose_day), click.label)
        compose.runOnUiThread { click.action?.invoke() }
        assertEquals(listOf("picker"), done)
    }

    /** The title of an activity is the name a person gave it. */
    @Test
    fun aTitleIsReadAsWritten() {
        title = "Max"
        show(PHONE)
        headings().single().assertReadsOnly("Max, Monday")
    }

    @Test
    fun aNewPeriodIsReadPolitely() {
        show(PHONE)
        assertEquals(
            LiveRegionMode.Polite,
            headings().single().config.getOrNull(SemanticsProperties.LiveRegion),
        )
        title = "Dec 20"
        compose.waitForIdle()
        headings().single().assertReadsOnly("Dec 20, Monday")
    }

    @Test
    fun theArrowsNameTheDayTheyGoTo() {
        show(PHONE)
        compose.onNodeWithContentDescription("Previous day, Sunday, December 20")
            .assertIsEnabled().performClick()
        compose.onNodeWithContentDescription("Next day, Tuesday, December 22")
            .assertIsEnabled().performClick()
        assertEquals(listOf("previous", "next"), done)
    }

    @Test
    fun theWayBackToTodayIsATitleActionWhereNoButtonShowsIt() {
        title = "Dec 28, 2026 – Jan 3, 2027"
        show(PHONE)
        val label = string(R.string.period_go_to_today)
        compose.onNodeWithContentDescription(label).assertDoesNotExist()
        val action = headings().single().config[SemanticsActions.CustomActions].single()
        assertEquals(label, action.label)
        compose.runOnUiThread { assertTrue(action.action()) }
        assertEquals(listOf("current"), done)
    }

    @Test
    fun aShortDateLeavesRoomForTheWayBackOnASmallPhone() = assertButtonOnly(PHONE)

    @Test
    fun aWidePhoneShowsTheWayBackAsAButtonOnly() = assertButtonOnly(WindowSize(411, 1f))

    @Test
    fun aNarrowPhoneShowsTheWayBackBesideAShortDate() = assertButtonOnly(WindowSize(320, 1f))

    private fun assertButtonOnly(size: WindowSize) {
        show(size)
        assertNull(headings().single().config.getOrNull(SemanticsActions.CustomActions))
        compose.onNodeWithContentDescription(string(R.string.period_go_to_today)).performClick()
        assertEquals(listOf("current"), done)
    }

    @Test
    fun todayHasNoWayBackAndNoNextDay() {
        show(WindowSize(411, 1f), isCurrent = true)
        compose.onNodeWithContentDescription(string(R.string.period_go_to_today))
            .assertDoesNotExist()
        assertNull(headings().single().config.getOrNull(SemanticsActions.CustomActions))
        compose.onNodeWithContentDescription("Next day, Tuesday, December 22").assertIsNotEnabled()
    }

    @Test
    fun aScreenWithoutPeriodsHasAHeadingAndNoButtonOnIt() {
        compose.setContent {
            InWindow(PHONE) {
                SaltboardMainTopBar("Me", "Since May 2022", onSettings = { done += "settings" })
            }
        }
        val heading = headings().single()
        heading.assertReadsOnly("Me, Since May 2022")
        assertNull(heading.config.getOrNull(SemanticsActions.OnClick))
        assertNull(heading.config.getOrNull(SemanticsProperties.LiveRegion))
        compose.onNodeWithContentDescription(string(R.string.settings_title))
            .assertIsEnabled().performClick()
        assertEquals(listOf("settings"), done)
    }

    private companion object {
        val PHONE = WindowSize(360, 1f)
    }
}
