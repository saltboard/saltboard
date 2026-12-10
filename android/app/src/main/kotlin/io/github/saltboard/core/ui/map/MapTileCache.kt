// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.map

import android.content.Context
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.maplibre.android.MapLibre
import org.maplibre.android.offline.OfflineManager

/** Longest wait for MapLibre to clear its cache on sign-out; sign-out goes on either way. */
private const val CLEAR_TIMEOUT_MS = 5_000L

/**
 * Deletes MapLibre's ambient tile cache: the cached tiles around past activities would
 * otherwise show where the user trained after sign-out. Runs on the main thread (OfflineManager is UI-thread only),
 * waits at most [CLEAR_TIMEOUT_MS] and never throws.
 */
suspend fun clearMapTileCache(context: Context) {
    val appContext = context.applicationContext
    withContext(Dispatchers.Main) {
        withTimeoutOrNull(CLEAR_TIMEOUT_MS) {
            suspendCancellableCoroutine { cont ->
                val done = { if (cont.isActive) cont.resume(Unit) }
                try {
                    MapLibre.getInstance(appContext)
                    OfflineManager.getInstance(appContext).clearAmbientCache(
                        object : OfflineManager.FileSourceCallback {
                            override fun onSuccess() = done()

                            override fun onError(message: String) = done()
                        },
                    )
                } catch (e: Exception) {
                    done()
                }
            }
        }
    }
}
