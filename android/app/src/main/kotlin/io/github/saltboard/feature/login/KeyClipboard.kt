// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.login

import android.content.ClipboardManager
import android.content.Context

/**
 * The clipboard as far as the key is concerned. Abstracted so [LoginViewModel] can be tested
 * without Android.
 */
interface KeyClipboard {
    /** Plain text on the clipboard (the Paste button), trimmed; null when there is none. */
    fun readText(): String?

    /** Clears the clipboard if it still holds [key]; true when it did. */
    fun clearIfHolds(key: String): Boolean
}

/** True when [clipText] is the same key as [key] (both trimmed); never for empty values. */
fun clipHoldsKey(clipText: CharSequence?, key: String): Boolean {
    val clip = clipText?.toString()?.trim().orEmpty()
    return clip.isNotEmpty() && clip == key.trim()
}

/**
 * [KeyClipboard] on [ClipboardManager]. Reading the clip happens only on the Paste tap and once after a successful
 * sign-in (Android may show its "pasted from your clipboard" notice then); the key is never copied by the app.
 */
class AndroidKeyClipboard(context: Context) : KeyClipboard {
    private val appContext = context.applicationContext
    private val clipboard: ClipboardManager? get() = appContext.getSystemService(
        ClipboardManager::class.java,
    )

    override fun readText(): String? {
        val clip = clipboard?.primaryClip ?: return null
        if (clip.itemCount == 0) return null
        return clip.getItemAt(0).coerceToText(appContext)?.toString()?.trim()?.takeIf {
            it.isNotEmpty()
        }
    }

    override fun clearIfHolds(key: String): Boolean {
        val manager = clipboard ?: return false
        if (!manager.hasPrimaryClip()) return false
        val clip = manager.primaryClip ?: return false
        val text = if (clip.itemCount > 0) clip.getItemAt(0).coerceToText(appContext) else null
        if (!clipHoldsKey(text, key)) return false
        manager.clearPrimaryClip()
        return true
    }
}
