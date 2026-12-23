// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import android.view.View
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.ui.messageRes
import io.github.saltboard.data.error.GarminException

/**
 * Says why the data of a screen was not refreshed, in exactly one place
 * (docs/ux-empty-states.md section 3):
 *
 * - no connection: the attribution line ([DataSourceLine]) says "Offline" for as long as it lasts;
 * - nothing to show at all ([explained]): the screen's hint card or full-screen state;
 * - anything else (a server error, HTTP 429) while saved data stays on screen: a snackbar with
 *   Retry.
 *
 * What no snackbar shows, TalkBack still hears once when it happens: a failure behind a hint card,
 * the connection lost and the connection back.
 *
 * @param error why the last refresh failed; null when it did not.
 * @param offline Garmin cannot be reached.
 * @param explained a hint card or full-screen state on screen explains [error].
 */
@Composable
fun RefreshMessages(
    error: GarminException?,
    offline: Boolean,
    explained: Boolean,
    snackbar: SnackbarHostState,
    onRetry: () -> Unit,
) {
    val view = LocalView.current
    val retry by rememberUpdatedState(onRetry)
    val retryLabel = stringResource(R.string.action_retry)
    val message = error?.let {
        // The connection is back since: what is left to say is that the refresh failed.
        val lost = it is GarminException.Network && !offline
        stringResource(if (lost) R.string.error_refresh_failed else it.messageRes())
    }
    // Once per failure: a connection that goes or comes back later is not a new one.
    LaunchedEffect(error) {
        val inLine = error is GarminException.Network && offline
        if (message == null || inLine) return@LaunchedEffect
        if (explained) {
            view.announcePolitely(message)
            return@LaunchedEffect
        }
        val result = snackbar.showSnackbar(message, actionLabel = retryLabel)
        if (result == SnackbarResult.ActionPerformed) retry()
    }

    val connection = stringResource(
        when {
            !offline -> R.string.freshness_online
            explained -> R.string.error_offline_no_data
            else -> R.string.error_offline
        },
    )
    // A screen opened without a connection says so in its line; only a change is news.
    var saidOffline by remember { mutableStateOf(offline) }
    LaunchedEffect(offline) {
        if (offline != saidOffline) view.announcePolitely(connection)
        saidOffline = offline
    }
}

/**
 * Makes TalkBack say [text] once, after what it is reading. Uses the deprecated
 * `announceForAccessibility`: there is no replacement for a one-off announcement that belongs to no
 * node on screen.
 */
@Suppress("DEPRECATION")
fun View.announcePolitely(text: String) = announceForAccessibility(text)
