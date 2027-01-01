// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard

import android.app.Application
import io.github.saltboard.core.ui.PlatformAppNightMode
import io.github.saltboard.core.ui.follow
import io.github.saltboard.core.ui.map.MapLibreSetup
import io.github.saltboard.data.auth.AuthState
import io.github.saltboard.data.sync.FreshDataWorker
import io.github.saltboard.di.AppContainer
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class SaltboardApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // Maps reach only OpenFreeMap, with the app's User-Agent (HttpClients.map).
        MapLibreSetup.httpClient = { container.mapHttpClient }
        // Read beside the start of the activity, whose first frame waits for it (SaltboardRoot).
        container.appScope.launch { container.look.first { it != null } }
        // The one place that passes "Theme" to the system (ADR 0025).
        container.appScope.launch {
            PlatformAppNightMode(this@SaltboardApplication).follow(container.preferences.theme)
        }
        // The developer options' network log runs from the start when they are on (#224).
        container.developerOptions.start()
        // Bounded cache: leftovers, size budgets, abandoned temp files and old share images. A few
        // seconds after launch, so it never competes with the first screen's requests.
        container.appScope.launch {
            delay(JANITOR_DELAY_MILLIS)
            container.cacheJanitor.run()
        }
        // Background refresh of today + yesterday while signed in (smart auto-refresh).
        container.appScope.launch {
            container.session.authState.collect { state ->
                // Never crash the app over background scheduling.
                val _ = runCatching {
                    when (state) {
                        AuthState.SignedIn -> FreshDataWorker.schedule(this@SaltboardApplication)
                        AuthState.SignedOut -> FreshDataWorker.cancel(this@SaltboardApplication)
                        AuthState.Unknown -> Unit
                    }
                }
            }
        }
    }

    private companion object {
        /** Wait after launch before pruning the cache (milliseconds). */
        const val JANITOR_DELAY_MILLIS = 5_000L
    }
}
