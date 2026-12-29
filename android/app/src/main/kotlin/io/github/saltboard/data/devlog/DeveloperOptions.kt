// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.devlog

import io.github.saltboard.data.auth.LocalDataWiper
import io.github.saltboard.data.prefs.AppPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * The hidden developer options (#224, docs/developer-options.md): tapping the version in
 * Settings 7 times turns them on, a switch turns them off. While they are on, [log] keeps the
 * Garmin requests at [NetworkLogLevel.Basic], or [NetworkLogLevel.Extended] after the user turns
 * on "Extended logs".
 *
 * Whether they are on is a stored setting (no personal data); the extended level is not stored:
 * every process starts at the basic level, so health values are logged only after the user asks
 * for them in this process. Sign-out ([wipe]) empties the log and goes back to the basic level.
 */
class DeveloperOptions(
    private val preferences: AppPreferences,
    /** The network log the options control. */
    val log: NetworkLog,
    private val scope: CoroutineScope,
    /** Where "Copy" puts the log; its copy is cleared whenever the log is emptied for privacy. */
    private val clipboard: LogClipboard,
) : LocalDataWiper {
    /** True while the developer options are on. */
    val enabled: StateFlow<Boolean> =
        preferences.developerOptions.stateIn(scope, SharingStarted.Eagerly, false)

    /** True while the log keeps extended entries. */
    val extended: StateFlow<Boolean> = log.level
        .map { it == NetworkLogLevel.Extended }
        .stateIn(scope, SharingStarted.Eagerly, false)

    /**
     * Follows the stored choice for the rest of the process: the log runs from the app's start
     * when the options are on. Called once, from `SaltboardApplication`.
     */
    fun start(): Job = scope.launch {
        preferences.developerOptions.collect { on -> log.setLevel(levelFor(on)) }
    }

    private fun levelFor(on: Boolean): NetworkLogLevel = when {
        !on -> NetworkLogLevel.Off
        log.level.value == NetworkLogLevel.Off -> NetworkLogLevel.Basic
        else -> log.level.value
    }

    /**
     * Turns the developer options on (basic level) or off (the log stops and is emptied). The log
     * follows at once, before anything suspends, and the choice is stored in [scope], so a caller
     * that is cancelled right away (Developer options closes as it turns them off) still ends the
     * log and stores the choice.
     */
    suspend fun setEnabled(on: Boolean) {
        log.setLevel(levelFor(on))
        if (!on) clipboard.clearOwnCopy()
        scope.launch { preferences.setDeveloperOptions(on) }.join()
    }

    /**
     * "Reset to defaults": [setEnabled] off that returns when the choice is stored, or throws when
     * it cannot be.
     */
    suspend fun reset() {
        log.setLevel(NetworkLogLevel.Off)
        clipboard.clearOwnCopy()
        preferences.setDeveloperOptions(false)
    }

    /**
     * Switches between the extended and the basic level while the options are on; leaving the
     * extended level empties the log ([NetworkLog.setLevel]).
     */
    fun setExtended(on: Boolean) {
        val level = log.level.value
        if (level == NetworkLogLevel.Off) return
        log.setLevel(if (on) NetworkLogLevel.Extended else NetworkLogLevel.Basic)
        // A copied extended log holds health data: it goes with the entries.
        if (!on && level == NetworkLogLevel.Extended) clipboard.clearOwnCopy()
    }

    /** Copies [entries] (masked, [NetworkLog.copyText]) to the clipboard. */
    fun copy(entries: List<NetworkLogEntry>) = clipboard.copy(log.copyText(entries))

    /**
     * Sign-out: empties the log, goes back to the basic level and clears the clipboard if it still
     * holds a copied log.
     */
    override suspend fun wipe() {
        if (log.level.value == NetworkLogLevel.Extended) log.setLevel(NetworkLogLevel.Basic)
        log.clear()
        clipboard.clearOwnCopy()
    }
}
