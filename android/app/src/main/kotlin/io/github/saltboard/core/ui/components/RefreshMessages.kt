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
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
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
 * Each failure is said once ([OncePerFailure]). What no snackbar shows, TalkBack still hears when it
 * happens: a failure behind a hint card, the connection lost and the connection back.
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
    OncePerFailure(error) {
        val inLine = error is GarminException.Network && offline
        if (message == null || inLine) return@OncePerFailure
        if (explained) {
            view.announcePolitely(message)
            return@OncePerFailure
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
 * Runs [say] once for each [error], the one place that decides whether a failure was reported: not
 * again after a rotation, on returning to the screen, or when the connection goes or comes back.
 * Every failure is an exception of its own, so the next one is reported even when it reads the same.
 *
 * What was said is kept where the screen's ViewModel keeps the failure itself, so both live equally
 * long.
 */
@Composable
internal fun OncePerFailure(error: GarminException?, say: suspend () -> Unit) {
    val reported = viewModel { ReportedFailure() }
    LaunchedEffect(error) {
        if (error == null || error === reported.last) return@LaunchedEffect
        reported.last = error
        say()
    }
}

/** The failure a screen has reported [last]. */
private class ReportedFailure : ViewModel() {
    var last: GarminException? = null
}

/**
 * Makes TalkBack say [text] once, after what it is reading. Uses the deprecated
 * `announceForAccessibility`: there is no replacement for a one-off announcement that belongs to no
 * node on screen.
 */
@Suppress("DEPRECATION")
fun View.announcePolitely(text: String) = announceForAccessibility(text)
