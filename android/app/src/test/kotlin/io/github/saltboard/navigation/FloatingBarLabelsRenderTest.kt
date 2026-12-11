// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import android.content.res.Configuration
import android.text.TextUtils
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.theme.SaltboardTheme
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The floating bar's labels in every shipped language on a 360 dp phone at 100 % font, rendered
 * with the app's typography (Roboto Flex): every label shows, in the emphasized selected style
 * and the regular one, and none is ellipsized with its inset from the pill's ends
 * ([FloatingTabBarDefaults.labelInset]).
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [31],
    application = android.app.Application::class,
    qualifiers = "w360dp-h4800dp-mdpi",
)
class FloatingBarLabelsRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun noShippedLanguageEllipsizesALabelAt360dp() {
        val base = compose.activity
        compose.setContent {
            CompositionLocalProvider(
                LocalWindowInfo provides FixedWindow(IntSize(WIDTH_DP, HEIGHT_DP)),
                LocalDensity provides Density(1f, 1f),
            ) {
                SaltboardTheme(darkTheme = false, dynamicColor = false) {
                    Column {
                        AppLocale.SHIPPED.forEach { tag ->
                            val locale = Locale.forLanguageTag(tag)
                            val config = Configuration(base.resources.configuration)
                            config.setLocale(locale)
                            val rtl = TextUtils.getLayoutDirectionFromLocale(locale) ==
                                View.LAYOUT_DIRECTION_RTL
                            CompositionLocalProvider(
                                LocalContext provides base.createConfigurationContext(config),
                                LocalConfiguration provides config,
                                LocalLayoutDirection provides
                                    if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
                            ) {
                                // Each tab once selected (emphasized label), the others regular.
                                TopLevelDestination.entries.forEach { selected ->
                                    FloatingTabBar(
                                        current = selected,
                                        minimized = false,
                                        onSelect = {},
                                        onExpand = {},
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        val labels = compose
            .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult))
            .fetchSemanticsNodes()
            .map { node ->
                val results = mutableListOf<TextLayoutResult>()
                node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
                results.single()
            }
        val tabs = TopLevelDestination.entries.size
        assertEquals(AppLocale.SHIPPED.size * tabs * tabs, labels.size)
        val ellipsized = labels
            .filter { it.isLineEllipsized(0) || it.hasVisualOverflow }
            .map { it.layoutInput.text.text }
        assertEquals(emptyList<String>(), ellipsized)
    }

    /** A window of a fixed size: the width [io.github.saltboard.core.ui.windowWidthDp] reads. */
    private class FixedWindow(private val size: IntSize) : WindowInfo {
        override val isWindowFocused: Boolean = true
        override val containerSize: IntSize get() = size
    }

    private companion object {
        const val WIDTH_DP = 360
        const val HEIGHT_DP = 4800
    }
}
