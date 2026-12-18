// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.fit

import io.github.saltboard.data.model.FitFileResult

/**
 * Size limits for an activity's original FIT file, so a huge or malformed answer (for example a
 * ZIP bomb) cannot fill the phone's storage or exhaust memory (#8). Anything over a limit is
 * treated as a file the app cannot read ([FitFileResult.Unreadable]).
 *
 * Why 32 MiB: a FIT file recorded every second grows by roughly 50 to 100 bytes a second (one
 * `record` message with time, position, altitude, heart rate, speed, cadence and power, plus HRV,
 * lap and event messages), so 24 hours is about 4 to 9 MB and the longest single recordings
 * (multi-day ultras, about 100 hours) stay under about 30 MB. Watches that record smart or for
 * days in expedition mode write far less. 32 MiB keeps room above that, and the whole file is
 * still small enough to hold in memory while it is parsed.
 */
object FitLimits {
    /** The largest `.fit` content read: a bare FIT download or the decompressed zip entry. */
    const val MAX_FIT_BYTES: Long = 32L * 1024 * 1024

    /**
     * The largest download kept: [MAX_FIT_BYTES] plus 1 MiB for the zip's own headers, as a zip
     * whose entry is stored without compression is slightly larger than its content.
     */
    const val MAX_DOWNLOAD_BYTES: Long = MAX_FIT_BYTES + 1024 * 1024

    /**
     * The most zip entries looked at. Garmin serves one `.fit` entry; a few more leave room for
     * extra files without letting an archive of thousands of entries keep the app busy.
     */
    const val MAX_ZIP_ENTRIES: Int = 16
}
