// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import android.view.Window
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import java.util.WeakHashMap

/**
 * Sets `FLAG_SECURE` on the window while the calling screen is composed: what it shows (the key
 * on Login, the network log) never appears in screenshots, screen recordings, casting or the
 * recents thumbnail. Counted per window, so during the hand-over between two secure screens
 * (the log and one of its entries) the screen that leaves does not clear the flag of the one that
 * arrives.
 */
@Composable
fun SecureWindowEffect() {
    val window = LocalActivity.current?.window
    DisposableEffect(window) {
        window?.let(SecureWindows::acquire)
        onDispose { window?.let(SecureWindows::release) }
    }
}

/** How many composed screens ask each window to be secure; main thread only. */
internal object SecureWindows {
    private val holders = WeakHashMap<Window, Int>()

    fun acquire(window: Window) {
        val count = holders[window] ?: 0
        if (count == 0) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        holders[window] = count + 1
    }

    fun release(window: Window) {
        val count = (holders[window] ?: 0) - 1
        if (count <= 0) {
            holders.remove(window)
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            holders[window] = count
        }
    }
}
