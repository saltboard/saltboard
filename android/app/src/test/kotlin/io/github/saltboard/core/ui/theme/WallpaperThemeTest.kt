// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.theme

import androidx.activity.ComponentActivity
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import io.github.saltboard.data.model.ColorStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * "Use wallpaper colors" in the theme: Calm's buttons take the system's secondary pair, everything
 * else and all of Vivid is the system's scheme as it is.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class WallpaperThemeTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun onlyTheButtonsOfCalmAreQuieterThanTheSystems() {
        val drawn = mutableMapOf<Pair<ColorStyle, Boolean>, ColorScheme>()
        compose.setContent {
            for (style in ColorStyle.entries) {
                for (dark in listOf(false, true)) {
                    SaltboardTheme(dark, dynamicColor = true, colorStyle = style) {
                        drawn[style to dark] = MaterialTheme.colorScheme
                    }
                }
            }
        }
        compose.waitForIdle()
        listOf(
            false to dynamicLightColorScheme(compose.activity),
            true to dynamicDarkColorScheme(compose.activity),
        ).forEach { (dark, system) ->
            assertNotEquals(system.primary, system.secondary)
            val quiet = system.copy(
                primary = system.secondary,
                onPrimary = system.onSecondary,
                surfaceTint = system.secondary,
            )
            assertEquals(roles(quiet), roles(drawn.getValue(ColorStyle.Calm to dark)))
            assertEquals(roles(system), roles(drawn.getValue(ColorStyle.Vivid to dark)))
        }
    }

    /** A [ColorScheme] is equal only to itself; its text names every role with its colour. */
    private fun roles(scheme: ColorScheme) = scheme.toString()
}
