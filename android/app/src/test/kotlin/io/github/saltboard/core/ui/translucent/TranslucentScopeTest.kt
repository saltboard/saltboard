// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.translucent

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.LocalSaltboardLook
import io.github.saltboard.core.ui.theme.SaltboardLook
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Translucent chrome samples only its own destination's content (#117): while the NavHost keeps
 * the outgoing screen composed during a transition, both screens' layers are registered in the
 * shell's [TranslucentBackdrop], and a bar that drew them all showed the previous screen (for
 * example the selected button glowing under Settings' top bar) under the new screen's bar.
 * Screens are tagged with their destination through [LocalTranslucentScope], as
 * `SaltboardDestinationFrame` provides it for every NavHost entry.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [31], application = android.app.Application::class)
class TranslucentScopeTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val backdrop = TranslucentBackdrop()

    /** Composes one screen ([SaltboardScreenContent]) per entry of [destinations]. */
    private fun setScreens(destinations: List<Any?>) {
        compose.setContent {
            CompositionLocalProvider(
                LocalSaltboardLook provides SaltboardLook.TranslucentBars,
                LocalTranslucentBackdrop provides backdrop,
            ) {
                Box(Modifier.size(100.dp)) {
                    destinations.forEach { destination ->
                        CompositionLocalProvider(LocalTranslucentScope provides destination) {
                            SaltboardScreenContent(PaddingValues(0.dp)) {
                                Box(Modifier.size(10.dp))
                            }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun aTopBarSamplesOnlyItsOwnDestinationDuringATransition() {
        // Settings is leaving, App language is entering: both are composed.
        setScreens(listOf(SETTINGS, LANGUAGE))
        compose.runOnIdle {
            assertEquals(2, backdrop.sources.size)
            assertEquals(listOf(LANGUAGE), backdrop.sourcesFor(LANGUAGE).map { it.scope })
            assertEquals(listOf(SETTINGS), backdrop.sourcesFor(SETTINGS).map { it.scope })
        }
    }

    @Test
    fun theTabBarSamplesTheDestinationOnTopOfTheBackStack() {
        setScreens(listOf(SETTINGS, LANGUAGE))
        compose.runOnIdle {
            backdrop.current = LANGUAGE
            assertEquals(listOf(LANGUAGE), backdrop.sourcesFor(null).map { it.scope })
            // Back to Settings: the tab bar follows from the first frame.
            backdrop.current = SETTINGS
            assertEquals(listOf(SETTINGS), backdrop.sourcesFor(null).map { it.scope })
        }
    }

    @Test
    fun aScreenOutsideTheNavHostIsStillSampled() {
        setScreens(listOf(null))
        compose.runOnIdle {
            assertEquals(1, backdrop.sourcesFor(null).size)
            assertEquals(emptyList<TranslucentSource>(), backdrop.sourcesFor(LANGUAGE))
        }
    }

    @Test
    fun aDestinationThatLeavesTheCompositionLeavesTheBackdrop() {
        val destinations = listOf(SETTINGS, LANGUAGE)
        var shown by mutableStateOf(true)
        compose.setContent {
            CompositionLocalProvider(
                LocalSaltboardLook provides SaltboardLook.TranslucentBars,
                LocalTranslucentBackdrop provides backdrop,
            ) {
                Box(Modifier.size(100.dp)) {
                    destinations.forEach { destination ->
                        if (shown || destination == LANGUAGE) {
                            CompositionLocalProvider(LocalTranslucentScope provides destination) {
                                SaltboardScreenContent(PaddingValues(0.dp)) {
                                    Box(Modifier.size(10.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
        compose.runOnIdle { assertEquals(2, backdrop.sources.size) }
        shown = false
        compose.runOnIdle {
            assertEquals(listOf(LANGUAGE), backdrop.sources.map { it.scope })
            assertEquals(emptyList<TranslucentSource>(), backdrop.sourcesFor(SETTINGS))
        }
    }

    private companion object {
        const val SETTINGS = "entry-settings"
        const val LANGUAGE = "entry-language"
    }
}
