// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import android.app.UiModeManager
import android.content.Context
import io.github.saltboard.data.model.AppTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Hands the app's theme to the system (ADR 0025), which then gives every window of the app, the
 * start screen included, a light or dark configuration. All dark and light resources, colours and
 * maps follow that configuration; nothing in the app asks for the stored choice to draw.
 */
fun interface AppNightMode {
    /** Makes the app light, dark or like the phone. The system creates the activity again. */
    fun set(theme: AppTheme)
}

/** Passes the stored [theme] on, at once and after every change; runs until it is cancelled. */
suspend fun AppNightMode.follow(theme: Flow<AppTheme>) =
    theme.distinctUntilChanged().collect { set(it) }

/**
 * [AppNightMode] on the platform, the only caller of `UiModeManager.setApplicationNightMode`. The
 * system keeps the mode with the app until its data is cleared, so a cold start has the right theme
 * before the setting is read. Setting the mode it already has changes no configuration, so the
 * activity stays.
 */
class PlatformAppNightMode(context: Context) : AppNightMode {
    private val manager = context.applicationContext.getSystemService(UiModeManager::class.java)

    override fun set(theme: AppTheme) = manager.setApplicationNightMode(
        when (theme) {
            // For one app this is no mode of its own: the system clears the app's night setting.
            AppTheme.System -> UiModeManager.MODE_NIGHT_AUTO

            AppTheme.Light -> UiModeManager.MODE_NIGHT_NO

            AppTheme.Dark -> UiModeManager.MODE_NIGHT_YES
        },
    )
}
