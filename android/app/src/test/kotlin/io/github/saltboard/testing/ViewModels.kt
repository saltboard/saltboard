// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.testing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job

/**
 * Ends the ViewModel's work before the test resets `Dispatchers.Main`: a coroutine still waiting
 * for real I/O (DataStore) would otherwise resume on the reset Main dispatcher after the test and
 * fail the next one.
 */
suspend fun ViewModel.finish() {
    viewModelScope.coroutineContext.job.cancelAndJoin()
}
