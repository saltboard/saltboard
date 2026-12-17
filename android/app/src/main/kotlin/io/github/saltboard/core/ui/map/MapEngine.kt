// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.map

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * What draws a map: MapLibre Native on a phone, or a stand-in where MapLibre's native library
 * cannot run (the JVM renders of the QA job and Robolectric tests, Compose previews).
 *
 * The app's root provides `AppContainer.mapEngine` ([MapLibre]); the QA renders' container
 * provides [StandIn]. Every map path reads it before any MapLibre call: [TrackMap], the Share
 * map snapshot and the map tile cache wipe.
 */
enum class MapEngine {
    /** The real map: MapLibre Native with OpenFreeMap tiles. */
    MapLibre,

    /**
     * No MapLibre call and no network: [TrackMap] draws [TrackMapStandIn] in the same space, the
     * Share map card a plain surface under the route.
     */
    StandIn,
}

/**
 * The [MapEngine] of the composition. Without a provider (a test or a preview that does not draw
 * the app's root) it is [MapEngine.StandIn], so nothing outside the app ever loads MapLibre's
 * native library.
 */
val LocalMapEngine = staticCompositionLocalOf { MapEngine.StandIn }
