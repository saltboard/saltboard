// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.devoptions

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.PersistableBundle

/**
 * Puts the network log [text] (already masked) on the clipboard marked as sensitive, so Android
 * 13 and later show no preview of it in the copy confirmation. The user copies on purpose: this
 * is the only way the log leaves the app.
 */
internal fun copyLogToClipboard(context: Context, label: String, text: String) {
    val clip = ClipData.newPlainText(label, text)
    clip.description.extras = PersistableBundle().apply { putBoolean(EXTRA_IS_SENSITIVE, true) }
    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(clip)
}

/**
 * `ClipDescription.EXTRA_IS_SENSITIVE` (API 33), written out so it also marks the clip on older
 * versions, as the platform documentation suggests; they ignore it.
 */
internal const val EXTRA_IS_SENSITIVE = "android.content.extra.IS_SENSITIVE"
