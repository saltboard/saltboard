// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.translucent

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import io.github.saltboard.core.ui.theme.rememberAccessibilityFlag
import io.github.saltboard.core.ui.theme.rememberHighContrastText

/**
 * Translucent rendering from the live system state ([translucentQuality]). It listens to every
 * signal while composed, and only then: the quick settings switch Battery Saver without pausing the
 * app, so the lifecycle says nothing about it.
 */
@Composable
fun rememberTranslucentQuality(): TranslucentQuality = translucentQuality(
    powerSave = rememberPowerSaveMode(),
    reduceTransparency = rememberAccessibilityFlag(REDUCE_TRANSPARENCY_KEY),
    highContrastText = rememberHighContrastText(),
)

/** Whether Battery Saver is on, followed while it changes. */
@Composable
private fun rememberPowerSaveMode(): Boolean {
    val context = LocalContext.current
    val power = remember(context) { context.getSystemService(PowerManager::class.java) }
    var on by remember(power) { mutableStateOf(power?.isPowerSaveMode == true) }
    DisposableEffect(context, power) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                on = power?.isPowerSaveMode == true
            }
        }
        // Only the system can send this broadcast, so the receiver needs no export flag.
        context.registerReceiver(
            receiver,
            IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
        )
        // Catches a change between the first read and the registration.
        on = power?.isPowerSaveMode == true
        onDispose { context.unregisterReceiver(receiver) }
    }
    return on
}

/** Samsung One UI "Reduce transparency and blur"; absent (0) elsewhere. */
private const val REDUCE_TRANSPARENCY_KEY = "accessibility_reduce_transparency"
