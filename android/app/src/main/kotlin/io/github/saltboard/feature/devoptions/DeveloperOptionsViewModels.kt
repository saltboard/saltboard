// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.devoptions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.saltboard.data.devlog.DeveloperOptions
import io.github.saltboard.data.devlog.NetworkLogEntry
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the Developer options screen shows. */
data class DeveloperOptionsUiState(
    val enabled: Boolean = false,
    val extended: Boolean = false,
    /** Entries in the network log now. */
    val entryCount: Int = 0,
)

/** Developer options (#224): the on/off switch, the extended level and the way to the log. */
class DeveloperOptionsViewModel(private val options: DeveloperOptions) : ViewModel() {
    val state: StateFlow<DeveloperOptionsUiState> = combine(
        options.enabled,
        options.extended,
        options.log.entries,
    ) { enabled, extended, entries ->
        DeveloperOptionsUiState(enabled, extended, entries.size)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        DeveloperOptionsUiState(
            options.enabled.value,
            options.extended.value,
            options.log.entries.value.size,
        ),
    )

    /** Turns the developer options on or off; off stops and empties the log. */
    fun setEnabled(on: Boolean) {
        viewModelScope.launch { options.setEnabled(on) }
    }

    /** Extended logs on or off; off empties the log. */
    fun setExtended(on: Boolean) = options.setExtended(on)
}

/** The network log and one of its entries (#224): newest first, copy and clear. */
class NetworkLogViewModel(private val options: DeveloperOptions) : ViewModel() {
    /** The entries, newest first. */
    val entries: StateFlow<List<NetworkLogEntry>> = options.log.entries

    /** The entry with [id], or null when it is gone (cleared, or the process was restarted). */
    fun entry(id: Long): NetworkLogEntry? = options.log.entry(id)

    /** The masked text "Copy" puts on the clipboard for [entries]. */
    fun copyText(entries: List<NetworkLogEntry>): String = options.log.copyText(entries)

    /** Empties the log. */
    fun clear() = options.log.clear()
}
