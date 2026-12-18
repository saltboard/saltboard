// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.clipboard

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.PersistableBundle

/**
 * The one way the app touches the clipboard for sensitive text: the key the user pastes on Login
 * and the network log the user copies (#224). It reads the clip only when asked, marks what it
 * copies as sensitive, and clears the clip only when it is the app's own sensitive text.
 */
class SensitiveClipboard(context: Context) {
    private val appContext = context.applicationContext
    private val manager: ClipboardManager?
        get() = appContext.getSystemService(ClipboardManager::class.java)

    /** Plain text on the clipboard, trimmed; null when there is none. */
    fun readText(): String? {
        val clip = manager?.primaryClip ?: return null
        if (clip.itemCount == 0) return null
        return clip.getItemAt(0).coerceToText(appContext)?.toString()?.trim()?.takeIf {
            it.isNotEmpty()
        }
    }

    /**
     * Puts [text] on the clipboard under [label], marked as sensitive, so Android 13 and later show
     * no preview of it in the copy confirmation.
     */
    fun copy(label: String, text: String) {
        val clip = ClipData.newPlainText(label, text)
        clip.description.extras = PersistableBundle().apply { putBoolean(EXTRA_IS_SENSITIVE, true) }
        manager?.setPrimaryClip(clip)
    }

    /**
     * Clears the clipboard when [holds] says the current clip's text is ours; true when it did.
     * With a [label], a clip under another label is left alone without reading its text, so
     * Android shows no "pasted from your clipboard" notice for someone else's clip.
     */
    fun clearIf(label: String? = null, holds: (text: CharSequence?) -> Boolean): Boolean {
        val manager = manager ?: return false
        if (!manager.hasPrimaryClip()) return false
        if (label != null &&
            manager.primaryClipDescription?.label?.toString() != label
        ) {
            return false
        }
        val clip = manager.primaryClip ?: return false
        val text = if (clip.itemCount > 0) clip.getItemAt(0).coerceToText(appContext) else null
        if (!holds(text)) return false
        manager.clearPrimaryClip()
        return true
    }

    companion object {
        /**
         * `ClipDescription.EXTRA_IS_SENSITIVE` (API 33), written out so it also marks the clip on
         * older versions, as the platform documentation suggests; they ignore it.
         */
        const val EXTRA_IS_SENSITIVE = "android.content.extra.IS_SENSITIVE"
    }
}
