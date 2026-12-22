// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.units.ClockFormat
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.testing.FakeAppLanguage
import io.github.saltboard.testing.assertReadsOnly
import io.github.saltboard.testing.talkBackText
import java.time.YearMonth
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The shared controls whose TalkBack text says more than their label are read once (#285): the
 * unit and clock toggles, the months of the month picker and "Open Garmin Connect" read their
 * description, and never the visible label after it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [35],
    qualifiers = "en-rGB-w411dp-h914dp-mdpi",
    application = android.app.Application::class,
)
class SharedControlsTalkBackTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun setUp() {
        AppLocale.load(FakeAppLanguage(system = listOf("en-GB")))
    }

    @After
    fun tearDown() {
        AppLocale.unload()
    }

    @Test
    fun theUnitToggleReadsEachSystemOnce() {
        val buttons = show { UnitSystemToggle(UnitSystem.Metric, onSelect = {}) }
        assertEquals(2, buttons.size)
        buttons[0].assertReadsOnly("Metric, km, kg, ml, °C")
        buttons[1].assertReadsOnly("Imperial, mi, lb, fl oz, °F")
    }

    @Test
    fun theClockToggleReadsEachFormatOnce() {
        val buttons = show { ClockFormatToggle(ClockFormat.System, onSelect = {}) }
        assertEquals(3, buttons.size)
        listOf("System", "12-hour", "24-hour").zip(buttons).forEach { (label, button) ->
            val spoken = button.talkBackText()
            button.assertReadsOnly(spoken)
            assertTrue(spoken, spoken.startsWith("$label, for example "))
        }
    }

    @Test
    fun theMonthPickerReadsEachMonthOnce() {
        val shown = YearMonth.of(2026, 11)
        val months = show {
            SaltboardMonthPicker(
                selected = shown,
                min = YearMonth.of(2026, 1),
                max = YearMonth.of(2026, 12),
                onPick = {},
                onCurrent = {},
                onDismiss = {},
            )
        }.filter { "2026" in it.talkBackText() }
        assertEquals(12, months.size)
        months[1].assertReadsOnly("February 2026")
        // The toggle's own state says "selected", so the text does not say it again.
        months[10].assertReadsOnly("November 2026")
        assertEquals(ToggleableState.On, months[10].config[SemanticsProperties.ToggleableState])
    }

    @Test
    fun openGarminConnectIsReadOnce() {
        val button = show { SaltboardOpenGarminConnectButton(onClick = {}) }.single()
        button.assertReadsOnly("Open Garmin Connect, opens another app")
    }

    /** Shows [content] and returns its tap targets in order. */
    private fun show(content: @Composable () -> Unit): List<SemanticsNode> {
        compose.setContent { SaltboardTheme(darkTheme = false, dynamicColor = false) { content() } }
        return compose.onAllNodes(hasClickAction(), useUnmergedTree = true).fetchSemanticsNodes()
    }
}
