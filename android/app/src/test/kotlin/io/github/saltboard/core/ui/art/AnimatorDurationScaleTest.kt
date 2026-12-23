// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * [rememberAnimatorDurationScale] follows the system setting while it is composed (#253) and stops
 * observing it when it leaves the composition.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class AnimatorDurationScaleTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val resolver get() = compose.activity.contentResolver
    private val uri = Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE)
    private val seen = mutableListOf<Float>()

    private fun change(scale: Float) {
        Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, scale)
        resolver.notifyChange(uri, null)
        compose.waitForIdle()
    }

    @Test
    fun aChangeOfTheSettingReachesTheUiWhileItIsShown() {
        compose.setContent { seen += rememberAnimatorDurationScale() }
        compose.waitForIdle()
        change(0f)
        change(1f)
        assertEquals(listOf(1f, 0f, 1f), seen)
    }

    @Test
    fun theObserverGoesWithTheReader() {
        val before = shadowOf(resolver).getContentObservers(uri).size
        var shown by mutableStateOf(true)
        compose.setContent { if (shown) rememberAnimatorDurationScale() }
        compose.waitForIdle()
        assertEquals(before + 1, shadowOf(resolver).getContentObservers(uri).size)
        shown = false
        compose.waitForIdle()
        assertEquals(before, shadowOf(resolver).getContentObservers(uri).size)
    }
}
