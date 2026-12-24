// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import android.graphics.Bitmap
import kotlinx.coroutines.flow.StateFlow

/**
 * The own Garmin profile picture ("Show my Garmin profile picture", off by default, ADR 0022). It is
 * for the app's own screens only: never for a shared image or a notification.
 */
interface ProfilePicture {
    /** A small square picture; null while there is none to show, whatever the reason. */
    val picture: StateFlow<Bitmap?>

    /** Turns the setting on or off; off deletes the picture and ends a running load. */
    suspend fun setShown(shown: Boolean)

    /** Deletes the picture ("Clear saved data"); the setting stays as it is. */
    suspend fun clear()
}
