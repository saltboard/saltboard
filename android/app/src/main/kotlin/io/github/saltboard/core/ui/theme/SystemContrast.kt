// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.theme

import android.app.UiModeManager
import android.content.Context
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/** The system's contrast from which cards, quiet text and grid lines get stronger: "Medium". */
internal const val MEDIUM_CONTRAST = 0.5f

/**
 * Whether the person asks the system for more contrast: Android's "High contrast text" is on, or its
 * contrast (Android 14 and later) is at least [MEDIUM_CONTRAST]. Follows both while the app is open;
 * neither needs a permission.
 */
@Composable
internal fun rememberMoreContrast(): Boolean {
    val contrast =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            rememberSystemContrast()
        } else {
            0f
        }
    return rememberHighContrastText() || contrast >= MEDIUM_CONTRAST
}

/** Android's "High contrast text" accessibility setting, followed while it changes. */
@Composable
internal fun rememberHighContrastText(): Boolean {
    val context = LocalContext.current
    var on by remember(context) { mutableStateOf(context.accessibilityFlag(HIGH_CONTRAST_TEXT)) }
    DisposableEffect(context) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                on = context.accessibilityFlag(HIGH_CONTRAST_TEXT)
            }
        }
        // Both tables that accessibilityFlag reads.
        listOf(
            Settings.Secure.getUriFor(HIGH_CONTRAST_TEXT),
            Settings.System.getUriFor(HIGH_CONTRAST_TEXT),
        ).forEach { context.contentResolver.registerContentObserver(it, false, observer) }
        onDispose { context.contentResolver.unregisterContentObserver(observer) }
    }
    return on
}

/** The system's contrast, -1 to 1 with 0 as the standard, followed while it changes. */
@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
@Composable
private fun rememberSystemContrast(): Float {
    val context = LocalContext.current
    // Null in the previews of Android Studio.
    val manager = remember(context) { context.getSystemService(UiModeManager::class.java) }
    var contrast by remember(manager) { mutableFloatStateOf(manager?.contrast ?: 0f) }
    DisposableEffect(manager) {
        val listener = UiModeManager.ContrastChangeListener { contrast = it }
        manager?.addContrastChangeListener(context.mainExecutor, listener)
        onDispose { manager?.removeContrastChangeListener(listener) }
    }
    return contrast
}

/** Whether the accessibility setting [key] is on, in either table a phone's maker keeps it in. */
internal fun Context.accessibilityFlag(key: String): Boolean =
    runCatching { Settings.Secure.getInt(contentResolver, key, 0) == 1 }.getOrDefault(false) ||
        runCatching { Settings.System.getInt(contentResolver, key, 0) == 1 }.getOrDefault(false)

/** AOSP "High contrast text" (Settings.Secure, hidden constant name). */
private const val HIGH_CONTRAST_TEXT = "high_text_contrast_enabled"
