// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.devoptions

import android.content.ClipboardManager
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.saltboard.R
import io.github.saltboard.core.ui.SecureWindowEffect
import io.github.saltboard.data.devlog.NetworkLogEntry
import io.github.saltboard.data.devlog.NetworkLogEntry.Body
import io.github.saltboard.data.devlog.NetworkLogEntry.Kind
import io.github.saltboard.data.devlog.NetworkLogLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The network log screens on Robolectric (#224): each row shows its status as a word and the code
 * (never colour alone) and is one TalkBack node with one action; Copy all and Clear are labelled
 * buttons, only shown with entries; an entry shows Garmin's answer or why there is none; the
 * window is `FLAG_SECURE` while a log screen shows, also across the hand-over between two of them;
 * the copied text is marked sensitive.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31], application = android.app.Application::class)
class NetworkLogScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun string(id: Int): String = RuntimeEnvironment.getApplication().getString(id)

    private val notFound = NetworkLogEntry(
        id = 2,
        atMillis = 0,
        level = NetworkLogLevel.Extended,
        kind = Kind.Request,
        method = "GET",
        target = "/activity-service/activity/1002/details",
        status = 404,
        durationMillis = 128,
        body = Body.Text("{\"message\":\"Synthetic\"}", truncated = false),
    )
    private val cacheHit = NetworkLogEntry(
        id = 1,
        level = NetworkLogLevel.Basic,
        kind = Kind.CacheFresh,
        target = "sleep/{date}",
    )

    private val opened = mutableListOf<Long>()
    private var copies = 0
    private var clears = 0

    private fun showLog(entries: List<NetworkLogEntry>) {
        compose.setContent {
            MaterialTheme {
                NetworkLogScreenContent(
                    entries = entries,
                    snackbar = SnackbarHostState(),
                    onBack = {},
                    onOpenEntry = { opened += it },
                    onCopyAll = { copies++ },
                    onClear = { clears++ },
                )
            }
        }
    }

    @Test
    fun eachRowSaysItsStatusInWordsAndIsOneAction() {
        showLog(listOf(notFound, cacheHit))
        val warning = string(R.string.dev_log_status_warning)
        val row = hasText(notFound.method + " " + notFound.target, substring = true) and
            hasText(warning, substring = true) and
            hasText("404", substring = true) and
            hasClickAction()
        compose.onNode(row, useUnmergedTree = false).assertExists().performClick()
        assertEquals(listOf(2L), opened)

        compose.onNode(
            hasText(string(R.string.dev_log_cache_fresh), substring = true) and
                hasText(string(R.string.dev_log_status_cache), substring = true) and
                hasText("sleep/{date}", substring = true),
        ).assertExists()
    }

    @Test
    fun copyAndClearAreLabelledButtons() {
        showLog(listOf(notFound))
        compose.onNodeWithContentDescription(string(R.string.dev_log_copy_all)).performClick()
        compose.onNodeWithContentDescription(string(R.string.dev_log_clear)).performClick()
        assertEquals(1, copies)
        assertEquals(1, clears)
    }

    @Test
    fun anEmptyLogSaysSoAndOffersNoCopyOrClear() {
        showLog(emptyList())
        compose.onNodeWithText(string(R.string.dev_log_empty)).assertExists()
        compose.onAllNodesWithContentDescription(string(R.string.dev_log_copy_all))
            .assertCountEquals(0)
        compose.onAllNodesWithContentDescription(string(R.string.dev_log_clear))
            .assertCountEquals(0)
    }

    @Test
    fun anEntryShowsTheAnswerOrWhyThereIsNone() {
        var entry by mutableStateOf(notFound)
        compose.setContent {
            MaterialTheme {
                NetworkLogEntryScreenContent(entry, SnackbarHostState(), onBack = {}, onCopy = {})
            }
        }
        compose.onNodeWithText("{\"message\":\"Synthetic\"}").assertExists()
        compose.onNode(hasContentDescription(string(R.string.dev_log_copy))).assertExists()

        entry = notFound.copy(body = Body.Hidden)
        compose.onNodeWithText(string(R.string.dev_log_body_hidden)).assertExists()
        entry = notFound.copy(level = NetworkLogLevel.Basic, body = Body.None)
        compose.onNodeWithText(string(R.string.dev_log_body_basic)).assertExists()
    }

    @Test
    @Config(qualifiers = "ar")
    fun arabicShowsTheArabicStatusAndKeepsThePath() {
        showLog(listOf(notFound))
        compose.onNode(
            hasText("تحذير", substring = true) and
                hasText(notFound.target, substring = true),
        ).assertExists()
    }

    @Test
    fun theWindowStaysSecureWhileAnyLogScreenShows() {
        var first by mutableStateOf(true)
        var second by mutableStateOf(false)
        compose.setContent {
            if (first) SecureWindowEffect()
            if (second) SecureWindowEffect()
        }
        val flags = { compose.activity.window.attributes.flags }
        assertTrue(flags() and WindowManager.LayoutParams.FLAG_SECURE != 0)
        // The entry arrives before the list leaves, as in a navigation hand-over.
        second = true
        compose.waitForIdle()
        first = false
        compose.waitForIdle()
        assertTrue(flags() and WindowManager.LayoutParams.FLAG_SECURE != 0)
        second = false
        compose.waitForIdle()
        assertEquals(0, flags() and WindowManager.LayoutParams.FLAG_SECURE)
    }

    @Test
    fun theCopiedTextIsMarkedSensitive() {
        val context = RuntimeEnvironment.getApplication()
        copyLogToClipboard(context, "Network log", "GET /x -> 200")
        val clip = context.getSystemService(ClipboardManager::class.java).primaryClip!!
        assertEquals("GET /x -> 200", clip.getItemAt(0).text.toString())
        assertTrue(clip.description.extras.getBoolean(EXTRA_IS_SENSITIVE))
    }
}
