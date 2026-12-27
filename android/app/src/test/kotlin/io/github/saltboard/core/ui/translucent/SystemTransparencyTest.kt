// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.translucent

import android.app.UiModeManager
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import io.github.saltboard.core.ui.theme.MEDIUM_CONTRAST
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/**
 * [rememberTranslucentQuality] follows Battery Saver, reduced transparency and the contrast without a
 * change of the lifecycle (#418), as from the quick settings, and stops listening when it leaves the
 * composition.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class SystemTransparencyTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val resolver get() = compose.activity.contentResolver
    private val seen = mutableListOf<TranslucentQuality>()

    private fun setPowerSave(on: Boolean) {
        val power = compose.activity.getSystemService(PowerManager::class.java)
        shadowOf(power).setIsPowerSaveMode(on)
        compose.activity.sendBroadcast(Intent(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED))
        settle()
    }

    private fun setReduceTransparency(on: Boolean) {
        Settings.System.putInt(resolver, REDUCE_TRANSPARENCY, if (on) 1 else 0)
        resolver.notifyChange(Settings.System.getUriFor(REDUCE_TRANSPARENCY), null)
        settle()
    }

    private fun setContrast(contrast: Float) {
        shadowOf(compose.activity.getSystemService(UiModeManager::class.java)).setContrast(contrast)
        settle()
    }

    private fun settle() {
        ShadowLooper.idleMainLooper()
        compose.waitForIdle()
    }

    private fun show() {
        compose.setContent { seen += rememberTranslucentQuality() }
        compose.waitForIdle()
    }

    @Test
    fun batterySaverIsFollowedBothWays() {
        show()
        setPowerSave(true)
        setPowerSave(false)
        assertEquals(BLUR_OPAQUE_BLUR, seen)
    }

    @Test
    fun reducedTransparencyIsFollowedBothWays() {
        show()
        setReduceTransparency(true)
        setReduceTransparency(false)
        assertEquals(BLUR_OPAQUE_BLUR, seen)
    }

    /** Both bars are opaque from the contrast on that gives the tab bar its strong edge. */
    @Test
    fun increasedContrastIsFollowedBothWays() {
        show()
        setContrast(MEDIUM_CONTRAST)
        setContrast(0f)
        assertEquals(BLUR_OPAQUE_BLUR, seen)
    }

    @Test
    fun theListenersGoWithTheBars() {
        val before = listeners()
        var shown by mutableStateOf(true)
        compose.setContent { if (shown) rememberTranslucentQuality() }
        settle()
        assertEquals(before.map { it + 1 }, listeners())
        shown = false
        settle()
        assertEquals(before, listeners())
    }

    /** Receivers of Battery Saver, and observers of the setting in both tables. */
    private fun listeners(): List<Int> {
        val receivers = shadowOf(RuntimeEnvironment.getApplication()).registeredReceivers
            .count { it.intentFilter.hasAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED) }
        return listOf(
            receivers,
            observers(Settings.Secure.getUriFor(REDUCE_TRANSPARENCY)),
            observers(Settings.System.getUriFor(REDUCE_TRANSPARENCY)),
        )
    }

    private fun observers(uri: Uri): Int = shadowOf(resolver).getContentObservers(uri).size

    private companion object {
        const val REDUCE_TRANSPARENCY = "accessibility_reduce_transparency"
        val BLUR_OPAQUE_BLUR = listOf(
            TranslucentQuality.Blur,
            TranslucentQuality.Opaque,
            TranslucentQuality.Blur,
        )
    }
}
