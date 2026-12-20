// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import android.accessibilityservice.AccessibilityServiceInfo
import android.view.accessibility.AccessibilityManager
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

/**
 * Which accessibility services keep the floating tab bar expanded (#246): TalkBack (touch
 * exploration) and any service that declares itself an accessibility tool, such as Switch Access
 * or Voice Access; not a service that uses the accessibility API for something else, and not
 * when accessibility is off.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31], application = android.app.Application::class)
class AccessibilityToolsTest {
    private val manager: AccessibilityManager = RuntimeEnvironment.getApplication()
        .getSystemService(AccessibilityManager::class.java)

    private fun service(tool: Boolean) = AccessibilityServiceInfo().also {
        ReflectionHelpers.setField(it, "mIsAccessibilityTool", tool)
    }

    @Test
    fun nothingOnKeepsNothingExpanded() {
        assertFalse(accessibilityToolEnabled(manager))
        assertFalse(accessibilityToolEnabled(null))
    }

    @Test
    fun talkBackCounts() {
        shadowOf(manager).setEnabled(true)
        shadowOf(manager).setTouchExplorationEnabled(true)
        assertTrue(accessibilityToolEnabled(manager))
    }

    @Test
    fun switchAccessAndVoiceAccessCount() {
        shadowOf(manager).setEnabled(true)
        shadowOf(manager).setEnabledAccessibilityServiceList(listOf(service(tool = true)))
        assertTrue(service(tool = true).isAccessibilityTool)
        assertTrue(accessibilityToolEnabled(manager))
    }

    @Test
    fun aServiceThatIsNoAccessibilityToolDoesNotCount() {
        shadowOf(manager).setEnabled(true)
        shadowOf(manager).setEnabledAccessibilityServiceList(listOf(service(tool = false)))
        assertFalse(accessibilityToolEnabled(manager))
    }

    @Test
    fun nothingCountsWhileAccessibilityIsOff() {
        shadowOf(manager).setEnabled(false)
        shadowOf(manager).setEnabledAccessibilityServiceList(listOf(service(tool = true)))
        assertFalse(accessibilityToolEnabled(manager))
    }
}
