// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.map

import android.content.Context
import java.io.IOException
import okhttp3.Call
import org.maplibre.android.MapLibre
import org.maplibre.android.module.http.HttpRequestUtil

/**
 * The one way the app starts MapLibre: every map, snapshot and cache call goes through [ensure],
 * so MapLibre never sends a request through its own default HTTP client (#7).
 */
object MapLibreSetup {
    /**
     * Gives MapLibre's HTTP client; the app sets it at start to the allowlisted map client
     * (`HttpClients.map`). Until then every map request fails, so nothing leaves the app
     * through an unchecked client.
     */
    @Volatile
    var httpClient: () -> Call.Factory = { refuseAll }

    @Volatile
    private var installed = false

    /**
     * Starts MapLibre and, the first time, routes its HTTP through [httpClient]. MapLibre's own
     * HTTP log is turned off: it writes tile URLs, which show where an activity took place, to
     * logcat. Main thread, like the MapLibre calls around it.
     */
    fun ensure(context: Context) {
        MapLibre.getInstance(context.applicationContext)
        if (installed) return
        synchronized(this) {
            if (installed) return
            // Only after MapLibre.getInstance: its HTTP classes read the MapLibre context.
            HttpRequestUtil.setLogEnabled(false)
            HttpRequestUtil.setOkHttpClient(httpClient())
            installed = true
        }
    }

    /** Fails every call before it is created; MapLibre reports it as a failed request. */
    private val refuseAll = Call.Factory {
        throw IOException("The map HTTP client is not set up")
    }
}
