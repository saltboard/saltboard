// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import android.accessibilityservice.AccessibilityServiceInfo
import android.os.Build
import android.view.accessibility.AccessibilityManager
import androidx.annotation.RequiresApi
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
 * as a whole turns on or off, from API 33 also when any service is switched on or off (such as
 * Switch Access by its shortcut while another service is already on), and re-read on every resume,
 * which below API 33 is when a service switched on in Settings, outside the app, is seen.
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
        val unwatchServices: () -> Unit =
            if (manager != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                manager.watchServices { changes++ }
            } else {
                {}
            }
        onDispose {
            manager?.removeTouchExplorationStateChangeListener(touch)
            manager?.removeAccessibilityStateChangeListener(state)
            unwatchServices()
        }
    }
    return remember(manager, lifecycleState, changes) { accessibilityToolEnabled(manager) }
}

/** Calls [onChange] when any accessibility service is switched on or off; returns the undo. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun AccessibilityManager.watchServices(onChange: () -> Unit): () -> Unit {
    val listener = AccessibilityManager.AccessibilityServicesStateChangeListener { onChange() }
    addAccessibilityServicesStateChangeListener(listener)
    return { removeAccessibilityServicesStateChangeListener(listener) }
}
