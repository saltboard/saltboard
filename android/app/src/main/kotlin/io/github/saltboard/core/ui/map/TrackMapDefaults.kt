// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.map

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** OpenFreeMap vector styles: free, no API key (design.md 6). */
object MapStyles {
    const val LIGHT = "https://tiles.openfreemap.org/styles/liberty"
    const val DARK = "https://tiles.openfreemap.org/styles/dark"
}

/** Camera padding of design.md 6: 48 dp sides and top (add the status bar on top), 56 dp bottom. */
object TrackMapDefaults {
    fun cameraPadding(extraTop: Dp = 0.dp): PaddingValues =
        PaddingValues(start = 48.dp, top = 48.dp + extraTop, end = 48.dp, bottom = 56.dp)

    const val MAX_ZOOM = 17.0
}

/** Opacity of the whole track under a selected lap: muted to 55% (docs/ux-activity-extras.md 2.3). */
internal const val LAP_CONTEXT_OPACITY = 0.55f
