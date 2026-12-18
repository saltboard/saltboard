// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.testing

import android.content.Intent
import android.graphics.Bitmap
import io.github.saltboard.data.repository.ShareExporter
import kotlinx.coroutines.CompletableDeferred

/**
 * [ShareExporter] in memory: records the file names of [saves] and [shares], waits for [gate]
 * when one is set (an export in flight), then throws [failure] or answers [saved] / [sheet].
 */
class FakeShareExporter : ShareExporter {
    var saved = true
    var failure: Exception? = null
    var gate: CompletableDeferred<Unit>? = null
    val sheet = Intent()
    val saves = mutableListOf<String>()
    val shares = mutableListOf<String>()

    override suspend fun saveToPictures(bitmap: Bitmap, name: String): Boolean {
        saves += name
        gate?.await()
        failure?.let { throw it }
        return saved
    }

    override suspend fun share(
        bitmap: Bitmap,
        name: String,
        summary: String,
        title: String,
    ): Intent {
        shares += name
        gate?.await()
        failure?.let { throw it }
        return sheet
    }
}
