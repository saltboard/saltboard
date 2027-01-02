// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.map

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** OpenFreeMap vector styles: free, no API key (design.md 6). */
object MapStyles {
    const val LIGHT = "https://tiles.openfreemap.org/styles/liberty"
    const val DARK = "https://tiles.openfreemap.org/styles/dark"

    /** The colour of the land in the light or [dark] style, for a map that is still to come. */
    fun land(dark: Boolean): Color = if (dark) Color(0xFF0C0C0C) else Color(0xFFF8F4F0)
}

/**
 * Camera padding of design.md 6: 48 dp sides and top (add the status bar on top), 56 dp bottom. The
 * bottom grows with the credit where that needs more ([CreditedMap]).
 */
object TrackMapDefaults {
    fun cameraPadding(extraTop: Dp = 0.dp): PaddingValues =
        PaddingValues(start = 48.dp, top = 48.dp + extraTop, end = 48.dp, bottom = 56.dp)

    const val MAX_ZOOM = 17.0
}

/**
 * The casing under every line of the track: white on the light basemap, near black on the [dark]
 * one, so the line keeps its contrast over roads and water of its own colour.
 */
internal fun trackCasing(dark: Boolean): Color = if (dark) Color(0xFF0F1514) else Color.White

/**
 * Widths (dp) of the track's line and casing: plain or a selected lap ([LINE], [CASING]), and
 * dimmed as context under a lap or between wakesurf runs ([CONTEXT_LINE], [CONTEXT_CASING],
 * docs/ux-activity-extras.md 2.3 and 7).
 * The context is dimmed by its width and its muted `outline` colour, never by opacity: a
 * translucent line falls below 3:1 against the basemaps (WCAG 1.4.11, `LapContextContrastTest`).
 */
internal object TrackWidths {
    const val LINE = 5f
    const val CASING = 7f
    const val CONTEXT_LINE = 3f
    const val CONTEXT_CASING = 5f
}
