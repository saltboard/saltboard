// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.prefetch

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.PowerManager

/**
 * [PrefetchConditions] from the platform (architecture.md section 10.2, rule 7): prefetch is off
 * when offline, in Battery Saver, with Data Saver on, at 15 % battery or less while not charging,
 * or at a severe thermal status; a metered network (not temporarily unmetered) shrinks its radius.
 * Uses ACCESS_NETWORK_STATE, which the app already declares.
 */
class AndroidPrefetchConditions(context: Context) : PrefetchConditions {
    private val appContext = context.applicationContext
    private val connectivity = appContext.getSystemService(ConnectivityManager::class.java)
    private val power = appContext.getSystemService(PowerManager::class.java)
    private val battery = appContext.getSystemService(BatteryManager::class.java)

    override fun current(): PrefetchState {
        val caps = connectivity?.activeNetwork?.let { connectivity.getNetworkCapabilities(it) }
        val online = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        // A temporarily unmetered network (e.g. an unmetered 5G plan) counts as unmetered, as
        // Android advises.
        val unmetered = caps != null &&
            (
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) ||
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_TEMPORARILY_NOT_METERED)
                )
        val dataSaver =
            connectivity?.restrictBackgroundStatus ==
                ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED
        val powerSave = power?.isPowerSaveMode == true
        val hot =
            (power?.currentThermalStatus ?: PowerManager.THERMAL_STATUS_NONE) >=
                PowerManager.THERMAL_STATUS_SEVERE
        val level = battery?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: 100
        val lowBattery = level in 0..LOW_BATTERY_PERCENT && battery?.isCharging != true
        return PrefetchState(
            allowed = online && !dataSaver && !powerSave && !hot && !lowBattery,
            metered = !unmetered,
        )
    }

    private companion object {
        const val LOW_BATTERY_PERCENT = 15
    }
}
