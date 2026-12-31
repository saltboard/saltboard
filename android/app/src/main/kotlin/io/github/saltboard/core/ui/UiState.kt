// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import androidx.annotation.StringRes
import io.github.saltboard.R
import io.github.saltboard.data.error.GarminException

/**
 * Standard screen state. [data] stays on screen while refreshing or after an error
 * (product.md: "the cache stays on screen").
 *
 * - first load:  `UiState(isLoading = true)` -> skeletons
 * - loaded:      `UiState(data = x)`
 * - refreshing:  `UiState(data = x, isRefreshing = true)` -> thin progress bar
 * - error:       `UiState(data = x or null, error = e)` -> snackbar (with data) or error view
 *   (without)
 */
data class UiState<out T>(
    val data: T? = null,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val error: GarminException? = null,
) {
    val isEmpty: Boolean get() = data == null && !isLoading && error == null
}

/** User-facing message for an error (strings.xml). */
@StringRes
fun GarminException.messageRes(): Int = when (this) {
    is GarminException.Network -> R.string.error_offline

    is GarminException.RateLimited -> R.string.error_rate_limited

    is GarminException.InvalidApiKey,
    is GarminException.Unauthorized,
    is GarminException.NoApiKey,
    -> R.string.error_key_rejected

    is GarminException.NotFound -> R.string.error_not_available

    is GarminException.Parse -> R.string.error_unexpected_response

    is GarminException.Http, is GarminException.Unexpected -> R.string.error_refresh_failed
}

/**
 * Message for a full-screen error, shown only when there is no cached data (never promises saved
 * data).
 */
@StringRes
fun GarminException.fullScreenMessageRes(): Int =
    if (this is GarminException.Network) R.string.error_offline_no_data else messageRes()
