// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.devlog

import android.content.Context
import io.github.saltboard.core.clipboard.SensitiveClipboard
import java.security.MessageDigest

/** Where "Copy" puts the network log, and the clearing of that copy (#224). */
interface LogClipboard {
    /** Puts the (masked) log [text] on the clipboard, marked as sensitive. */
    fun copy(text: String)

    /**
     * Clears the clipboard if it still holds a log text copied here; anything else on the
     * clipboard is left alone.
     */
    fun clearOwnCopy()
}

/**
 * [LogClipboard] on [SensitiveClipboard]. It recognises its own clip by the label [LABEL] and the
 * SHA-256 of the text, and keeps only those hashes (the last [MAX_COPIES]), never the text, for
 * the process.
 */
class AndroidLogClipboard(context: Context) : LogClipboard {
    private val clipboard = SensitiveClipboard(context)
    private val copied = ArrayDeque<String>()

    override fun copy(text: String) {
        synchronized(copied) {
            copied.addLast(sha256(text))
            while (copied.size > MAX_COPIES) copied.removeFirst()
        }
        clipboard.copy(LABEL, text)
    }

    override fun clearOwnCopy() {
        val hashes = synchronized(copied) { copied.toSet() }
        if (hashes.isEmpty()) return
        clipboard.clearIf(LABEL) { text -> text != null && sha256(text.toString()) in hashes }
    }

    companion object {
        /** The clip's label: fixed, so the clip is recognised in any app language. */
        const val LABEL = "Saltboard network log"

        /** Copies remembered; an older one is no longer cleared. */
        const val MAX_COPIES = 20

        /** The SHA-256 of [text] (UTF-8), in hex. */
        fun sha256(text: String): String = MessageDigest.getInstance("SHA-256")
            .digest(text.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }
}
