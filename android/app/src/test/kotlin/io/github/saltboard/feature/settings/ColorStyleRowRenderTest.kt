// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.data.model.ColorStyle
import io.github.saltboard.testing.HAS_LAYOUT
import io.github.saltboard.testing.ShippedLanguageRule
import io.github.saltboard.testing.assertNoProblems
import io.github.saltboard.testing.textProblems
import io.github.saltboard.testing.wholeBounds
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * "Colors: Calm | Vivid" in every shipped language on the narrowest phone at the phone's 200 % font:
 * every text is whole, the two buttons stand side by side, and a tap chooses.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class ColorStyleRowRenderTest(private val language: String) {
    private val compose = createAndroidComposeRule<ComponentActivity>()

    private val narrowPhone = object : ExternalResource() {
        override fun before() {
            RuntimeEnvironment.setQualifiers("+w320dp-h1200dp-xxhdpi")
            RuntimeEnvironment.setFontScale(2f)
        }
    }

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(ShippedLanguageRule(language))
        .around(narrowPhone)
        .around(compose)

    private val button =
        SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)

    @Test
    fun bothChoicesAreWholeAndSideBySide() {
        var chosen by mutableStateOf(ColorStyle.Calm)
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                Column(Modifier.padding(horizontal = SaltboardSpacing.gutter)) {
                    ColorStyleRow(chosen, { chosen = it }, index = 0, count = 1)
                }
            }
        }
        compose.waitForIdle()
        assertNoProblems(
            compose.onAllNodes(HAS_LAYOUT, useUnmergedTree = true).fetchSemanticsNodes()
                .flatMap { it.textProblems(language) },
        )
        val buttons = compose.onAllNodes(button)
        val places = buttons.fetchSemanticsNodes().map { it.wholeBounds }
        assertEquals(ColorStyle.entries.size, places.size)
        assertEquals("$language $places", 1, places.map { it.top }.distinct().size)
        buttons[0].assertIsSelected()
        buttons[1].performClick()
        compose.waitForIdle()
        assertEquals(ColorStyle.Vivid, chosen)
        buttons[1].assertIsSelected()
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun languages(): List<Array<Any>> = AppLocale.SHIPPED.map { arrayOf<Any>(it) }
    }
}
