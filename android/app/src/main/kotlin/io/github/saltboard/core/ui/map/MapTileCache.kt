// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.map

import android.content.Context
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.maplibre.android.offline.OfflineManager

/** Longest wait for MapLibre to clear its cache; whoever asked goes on either way. */
private const val CLEAR_TIMEOUT_MS = 5_000L

/**
 * Deletes MapLibre's ambient tile cache: the cached tiles around past activities would
 * otherwise show where the user trained after sign-out, "Clear saved data" or "Reset to defaults".
 * Runs on the main thread (OfflineManager is UI-thread only), waits at most [CLEAR_TIMEOUT_MS] and
 * never throws. Returns whether MapLibre says that the tiles are gone.
 */
suspend fun clearMapTileCache(context: Context): Boolean {
    val appContext = context.applicationContext
    return withContext(Dispatchers.Main) {
        withTimeoutOrNull(CLEAR_TIMEOUT_MS) {
            suspendCancellableCoroutine { cont ->
                val done = { cleared: Boolean -> if (cont.isActive) cont.resume(cleared) }
                try {
                    MapLibreSetup.ensure(appContext)
                    OfflineManager.getInstance(appContext).clearAmbientCache(
                        object : OfflineManager.FileSourceCallback {
                            override fun onSuccess() = done(true)

                            override fun onError(message: String) = done(false)
                        },
                    )
                } catch (e: Exception) {
                    done(false)
                }
            }
        } ?: false
    }
}
