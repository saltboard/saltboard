// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.devlog

import android.content.ClipData
import android.content.ClipboardManager
import io.github.saltboard.core.clipboard.SensitiveClipboard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The copied network log (#224): marked sensitive, and cleared again only while the clipboard
 * still holds that very copy, recognised by its label and the hash of its text; anything else
 * on the clipboard stays.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31], application = android.app.Application::class)
class AndroidLogClipboardTest {
    private val context = RuntimeEnvironment.getApplication()
    private val manager = context.getSystemService(ClipboardManager::class.java)
    private val clipboard = AndroidLogClipboard(context)

    private fun clipText(): String? =
        manager.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()

    @Test
    fun theCopyIsMarkedSensitive() {
        clipboard.copy("GET /x -> 200")
        val clip = manager.primaryClip!!
        assertEquals("GET /x -> 200", clip.getItemAt(0).text.toString())
        assertEquals(AndroidLogClipboard.LABEL, clip.description.label.toString())
        assertTrue(clip.description.extras.getBoolean(SensitiveClipboard.EXTRA_IS_SENSITIVE))
    }

    @Test
    fun ourOwnCopyIsCleared() {
        clipboard.copy("GET /x -> 200")
        clipboard.clearOwnCopy()
        assertFalse(manager.hasPrimaryClip() && clipText() != null)
    }

    @Test
    fun anythingElseOnTheClipboardStays() {
        clipboard.copy("GET /x -> 200")
        // The user copied something else since.
        manager.setPrimaryClip(ClipData.newPlainText("note", "GET /x -> 200"))
        clipboard.clearOwnCopy()
        assertEquals("GET /x -> 200", clipText())

        // Same label, other text (edited, or another device's copy).
        manager.setPrimaryClip(ClipData.newPlainText(AndroidLogClipboard.LABEL, "other"))
        clipboard.clearOwnCopy()
        assertEquals("other", clipText())
    }

    @Test
    fun nothingCopiedMeansNothingCleared() {
        manager.setPrimaryClip(ClipData.newPlainText(AndroidLogClipboard.LABEL, "x"))
        AndroidLogClipboard(context).clearOwnCopy()
        assertEquals("x", clipText())
    }
}
