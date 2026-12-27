// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuite
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.qa.QaRequest
import io.github.saltboard.testing.InWindow
import io.github.saltboard.testing.ShippedLanguageRule
import io.github.saltboard.testing.WindowSize
import io.github.saltboard.testing.shippedLanguages
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The M3E navigation bar and rail show every tab's whole label ([TabLabelChecks]), in every shipped
 * language, drawn in the real fonts on Android 12 (the minSdk): the short bar at 320, 360 and
 * 411 dp, the bar with labels beside the icons on a phone on its side, and the rail of a tablet, at
 * 100, 130 and 200 % font. A failure names the label with its measurements.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [31], application = android.app.Application::class)
class ShortNavBarLabelsRenderTest(private val language: String) {
    private val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(ShippedLanguageRule(language)).around(compose)

    @Test
    fun everyTabShowsItsWholeLabel() {
        compose.setContent {
            // A phone's density: at 1 px to the dp, rounding would decide.
            CompositionLocalProvider(LocalDensity provides Density(DENSITY)) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    CASES.forEach { (size, type) -> InWindow(size) { Suite(type) } }
                }
            }
        }
        compose.waitForIdle()
        val checks = TabLabelChecks(compose, compose.activity)
        CASES.forEach { (size, type) ->
            val compact = type == NavigationSuiteType.ShortNavigationBarCompact
            val gap = if (compact) TabLabels.SideGap.value else 0f
            checks.check("$language $size", "$size", gap)
        }
    }

    /** The bar or rail of [type] as the app draws it, with the last tab selected. */
    @Composable
    private fun Suite(type: NavigationSuiteType) {
        Box(Modifier.height(HEIGHT)) {
            TabBarShell(
                shown = true,
                asRail = type == NavigationSuiteType.WideNavigationRailCollapsed,
                gap = 0.dp,
                bar = {
                    NavigationSuite(type) {
                        SaltboardNavigationItems(
                            current = TopLevelDestination.entries.last(),
                            navigationType = type,
                            onTab = {},
                        )
                    }
                },
                content = {},
            )
        }
    }

    companion object {
        private const val WIDTH_DP = 360
        private const val HEIGHT_DP = 640
        private const val DENSITY = 3f
        private val HEIGHT = 600.dp

        private val CASES: Map<WindowSize, NavigationSuiteType> =
            WindowSize.PHONES.associateWith { NavigationSuiteType.ShortNavigationBarCompact } +
                listOf(1f, 1.3f, 2f).flatMap {
                    listOf(
                        WindowSize(640, it) to NavigationSuiteType.ShortNavigationBarMedium,
                        WindowSize(840, it) to NavigationSuiteType.WideNavigationRailCollapsed,
                    )
                }

        /** Resource qualifiers of a shipped [language] on a 360 dp mdpi phone (1 px = 1 dp). */
        fun qualifiers(language: String): String {
            val locale = when (language) {
                "zh-Hans" -> "b+zh+Hans+CN"

                "zh-Hant" -> "b+zh+Hant+TW"

                else -> QaRequest.systemLocale(language).let {
                    if (it.country.isEmpty()) it.language else "${it.language}-r${it.country}"
                }
            }
            val direction = if (language == "ar") "ldrtl" else "ldltr"
            return "$locale-$direction-w${WIDTH_DP}dp-h${HEIGHT_DP}dp-mdpi"
        }

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun languages(): List<Array<Any>> = shippedLanguages()
    }
}
