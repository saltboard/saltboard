// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.theme

import android.app.UiModeManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.data.model.ColorStyle
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/**
 * The theme follows the system's high contrast settings while the app is open (#368): "High
 * contrast text" and the contrast of Android 14, from "Medium" on. Without them it is the look it
 * was.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "w411dp-h914dp-notnight-mdpi",
)
class MoreContrastTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var scheme: ColorScheme
    private lateinit var topics: SaltboardTopicColors

    private val plain = LookColors.of(ColorStyle.Calm, dark = false)

    private fun show(dynamicColor: Boolean = false) {
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = dynamicColor) {
                val (shownScheme, shownTopics) = MaterialTheme.colorScheme to SaltboardTheme.topics
                SideEffect {
                    scheme = shownScheme
                    topics = shownTopics
                }
                SaltboardCard(Modifier.testTag(CARD)) { Box(Modifier.size(100.dp)) }
            }
        }
        compose.waitForIdle()
    }

    private fun setContrast(contrast: Float) {
        val manager = compose.activity.getSystemService(UiModeManager::class.java)
        shadowOf(manager).setContrast(contrast)
        settle()
    }

    private fun setHighContrastText(on: Boolean) {
        val resolver = compose.activity.contentResolver
        Settings.Secure.putInt(resolver, HIGH_CONTRAST_TEXT, if (on) 1 else 0)
        resolver.notifyChange(Settings.Secure.getUriFor(HIGH_CONTRAST_TEXT), null)
        settle()
    }

    private fun settle() {
        ShadowLooper.idleMainLooper()
        compose.waitForIdle()
    }

    /** The colour at the middle of the card's side. */
    private fun edge(): Color = compose.onNodeWithTag(CARD).captureToImage().toPixelMap()
        .let { it[0, it.height / 2] }

    private fun assertPlain() {
        assertEquals(plain.scheme.toString(), scheme.toString())
        assertEquals(plain.topics, topics)
        assertEquals(plain.topics.neutral.container, edge())
    }

    private fun assertStrong() {
        val strong = plain.withMoreContrast()
        assertEquals(strong.scheme.toString(), scheme.toString())
        assertEquals(strong.topics, topics)
        assertEquals(strong.scheme.outline, edge())
    }

    @Test
    fun theSystemsContrastIsFollowedFromMediumOn() {
        show()
        assertPlain()
        setContrast(MEDIUM_CONTRAST - 0.1f)
        assertPlain()
        setContrast(MEDIUM_CONTRAST)
        assertStrong()
        setContrast(1f)
        assertStrong()
        setContrast(0f)
        assertPlain()
    }

    @Test
    fun highContrastTextIsFollowed() {
        show()
        assertPlain()
        setHighContrastText(true)
        assertStrong()
        setHighContrastText(false)
        assertPlain()
    }

    /** Some makers keep the setting in the other table of the system. */
    @Test
    fun highContrastTextInTheSystemTableIsFollowed() {
        show()
        val resolver = compose.activity.contentResolver
        Settings.System.putInt(resolver, HIGH_CONTRAST_TEXT, 1)
        resolver.notifyChange(Settings.System.getUriFor(HIGH_CONTRAST_TEXT), null)
        settle()
        assertStrong()
    }

    /** Android 12 and 13 have no contrast setting, only the high contrast text. */
    @Test
    @Config(sdk = [33])
    fun olderPhonesHaveTheHighContrastText() {
        show()
        assertPlain()
        setHighContrastText(true)
        assertStrong()
    }

    @Test
    fun wallpaperColoursGetTheSameEdges() {
        show(dynamicColor = true)
        val before = scheme
        setContrast(1f)
        assertEquals(before.onSurface, scheme.onSurfaceVariant)
        assertEquals(before.outline, scheme.outlineVariant)
        assertEquals(before.primary, scheme.primary)
        assertEquals(before.outline, edge())
    }

    private companion object {
        const val CARD = "card"
        const val HIGH_CONTRAST_TEXT = "high_text_contrast_enabled"
    }
}
