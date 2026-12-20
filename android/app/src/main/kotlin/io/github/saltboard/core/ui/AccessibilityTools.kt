// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import android.accessibilityservice.AccessibilityServiceInfo
import android.view.accessibility.AccessibilityManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState

/**
 * Whether a tool that operates the UI for the user is on: TalkBack (touch exploration) or any
 * enabled accessibility service that declares itself an accessibility tool
 * ([AccessibilityServiceInfo.isAccessibilityTool]: Switch Access, Voice Access, Select to Speak).
 * Such users reach controls by scanning, by name or by focus rather than by sight and touch, so a
 * control that hides until a gesture (the minimised tab bar) stays shown for them (#246). Services
 * that only use the accessibility API for other purposes (password managers, automation apps) do
 * not declare the flag and do not count. Only the yes/no answer is kept; the list of services
 * never leaves this function.
 */
internal fun accessibilityToolEnabled(manager: AccessibilityManager?): Boolean {
    if (manager == null || !manager.isEnabled) return false
    if (manager.isTouchExplorationEnabled) return true
    return manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        .orEmpty()
        .any { it.isAccessibilityTool }
}

/**
 * [accessibilityToolEnabled] from the live system state: updated when TalkBack or accessibility
 * as a whole turns on or off, and re-read on every resume (services are switched on in Settings,
 * outside the app).
 */
@Composable
fun rememberAccessibilityToolEnabled(): Boolean {
    val context = LocalContext.current
    val manager = remember(context) { context.getSystemService(AccessibilityManager::class.java) }
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    var changes by remember(manager) { mutableIntStateOf(0) }
    DisposableEffect(manager) {
        val touch = AccessibilityManager.TouchExplorationStateChangeListener { changes++ }
        val state = AccessibilityManager.AccessibilityStateChangeListener { changes++ }
        manager?.addTouchExplorationStateChangeListener(touch)
        manager?.addAccessibilityStateChangeListener(state)
        onDispose {
            manager?.removeTouchExplorationStateChangeListener(touch)
            manager?.removeAccessibilityStateChangeListener(state)
        }
    }
    return remember(manager, lifecycleState, changes) { accessibilityToolEnabled(manager) }
}
