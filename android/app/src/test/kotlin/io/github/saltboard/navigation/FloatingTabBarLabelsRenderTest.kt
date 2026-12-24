// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.testing.InWindow
import io.github.saltboard.testing.ShippedLanguageRule
import io.github.saltboard.testing.WindowSize
import io.github.saltboard.testing.wholeBounds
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
 * The floating tab bar shows every tab's whole label ([TabLabelChecks]) inside its pill, in every
 * shipped language, drawn in the real fonts on Android 12 (the minSdk), at 320, 360 and 411 dp and
 * 100, 130 and 200 % font. It is exactly as high as the screens leave room for.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [31], application = android.app.Application::class)
class FloatingTabBarLabelsRenderTest(private val language: String) {
    private val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(ShippedLanguageRule(language)).around(compose)

    @Test
    fun everyTabShowsItsWholeLabel() {
        val layouts = mutableMapOf<WindowSize, FloatingTabBarLayout>()
        compose.setContent {
            // A phone's density: at 1 px to the dp, rounding would decide.
            CompositionLocalProvider(LocalDensity provides Density(DENSITY)) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    WindowSize.PHONES.forEach { size ->
                        InWindow(size) {
                            val layout = rememberFloatingTabBarLayout()
                            layouts[size] = layout
                            val current = TopLevelDestination.entries.last()
                            FloatingTabBar(current, layout, onSelect = {})
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        val checks = TabLabelChecks(compose, compose.activity)
        WindowSize.PHONES.forEach { size ->
            val where = "$language $size"
            // Only a 320 dp phone may need the smallest size.
            checks.check(where, "$size", smallest = if (size.widthDp < 360) 11f else 12f)
            val tabs = checks.tabs("$size").map { it.wholeBounds }
            assertHeight(where, checkNotNull(layouts[size]), tabs)
        }
    }

    /** The tabs fill the height the layout promises, less the bar's inner padding. */
    private fun assertHeight(where: String, layout: FloatingTabBarLayout, tabs: List<Rect>) {
        val inner = layout.height - FloatingTabBarDefaults.InnerPadding * 2
        tabs.forEach { assertEquals("$where: height", inner.value * DENSITY, it.height, 1.5f) }
        assertTrue("$where: clearance", layout.clearance > layout.height)
    }

    companion object {
        private const val DENSITY = 3f

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun languages(): List<Array<Any>> = AppLocale.SHIPPED.map { arrayOf<Any>(it) }
    }
}
