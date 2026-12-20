// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import android.accessibilityservice.AccessibilityServiceInfo
import android.util.ArrayMap
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

/**
 * [rememberAccessibilityToolEnabled] follows the system without a resume from API 33: an
 * accessibility tool switched on while another service is already on (Switch Access by its
 * shortcut) is seen at once, through the services listener, which is removed when the
 * composable leaves.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = android.app.Application::class)
class AccessibilityToolsLiveTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun service(tool: Boolean) = AccessibilityServiceInfo().also {
        ReflectionHelpers.setField(it, "mIsAccessibilityTool", tool)
    }

    private fun servicesListeners(manager: AccessibilityManager): ArrayMap<*, *> =
        ReflectionHelpers.getField(manager, "mServicesStateChangeListeners")

    @Test
    fun aToolSwitchedOnWhileAnotherServiceIsOnIsSeenAtOnce() {
        val manager = compose.activity.getSystemService(AccessibilityManager::class.java)
        var shown by mutableStateOf(true)
        var enabled: Boolean? = null
        compose.runOnIdle {
            shadowOf(manager).setEnabled(true)
            shadowOf(manager).setEnabledAccessibilityServiceList(listOf(service(tool = false)))
        }
        compose.setContent { if (shown) enabled = rememberAccessibilityToolEnabled() }
        compose.waitForIdle()
        assertEquals(false, enabled)
        assertEquals(1, servicesListeners(manager).size)

        // Accessibility as a whole stays on: only the services listener reports the change.
        compose.runOnIdle {
            shadowOf(manager).setEnabledAccessibilityServiceList(
                listOf(service(tool = false), service(tool = true)),
            )
        }
        compose.waitForIdle()
        assertEquals(true, enabled)

        compose.runOnIdle { shown = false }
        compose.waitForIdle()
        assertTrue(servicesListeners(manager).isEmpty())
    }
}
