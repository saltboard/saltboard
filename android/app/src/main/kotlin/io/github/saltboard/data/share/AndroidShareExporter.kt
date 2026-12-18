// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.share

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import io.github.saltboard.data.repository.ShareExporter
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** The app's [ShareExporter]: [ShareFiles] in [context], writing and copying files on [io]. */
class AndroidShareExporter(
    private val context: Context,
    private val io: CoroutineDispatcher,
) : ShareExporter {
    override suspend fun saveToPictures(bitmap: Bitmap, name: String): Boolean =
        withContext(io) { ShareFiles.saveToPictures(context, bitmap, name) }

    override suspend fun share(
        bitmap: Bitmap,
        name: String,
        summary: String,
        title: String,
    ): Intent {
        val file = withContext(io) { ShareFiles.writePng(context, bitmap, name) }
        return ShareFiles.chooser(context, file, summary, title)
    }
}
