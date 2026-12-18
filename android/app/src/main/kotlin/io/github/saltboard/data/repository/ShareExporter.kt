// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import android.content.Intent
import android.graphics.Bitmap

/**
 * Hands a rendered share image over (docs/ux-activity-extras.md 3.4): a copy in Pictures, or a
 * file for the Android share sheet. Nothing is uploaded. The app's implementation is
 * `data.share.AndroidShareExporter`; tests pass a fake.
 */
interface ShareExporter {
    /** Saves [bitmap] as [name] in Pictures/Saltboard; false when it could not be saved. */
    suspend fun saveToPictures(bitmap: Bitmap, name: String): Boolean

    /**
     * Writes [bitmap] as the share file [name] and returns the share sheet for it, titled [title],
     * with the text [summary] that apps may use as alt text. Throws when the file cannot be
     * written.
     */
    suspend fun share(bitmap: Bitmap, name: String, summary: String, title: String): Intent
}
