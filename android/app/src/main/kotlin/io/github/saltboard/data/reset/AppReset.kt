// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.reset

import io.github.saltboard.core.coroutines.suspendRunCatching
import io.github.saltboard.data.auth.LocalDataWiper
import io.github.saltboard.data.auth.SessionFence
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * What a finished "Reset to defaults" leaves for the screens to do. It is kept outside the
 * activity, which a change of the app language creates again.
 */
data class ResetOutcome(
    /** Every step worked; only then does the app say that it is done. */
    val complete: Boolean,
    /**
     * The shipped tag of the language that the texts on screen still have until the activity is
     * created again; null when they stay in their language.
     */
    val leavingLanguage: String? = null,
    /** The navigation has forgotten its own state, and Today is open when all is done. */
    val applied: Boolean = false,
    /** Which reset of the process it was: two that end alike are still two. */
    val number: Int = 0,
)

/**
 * "Reset to defaults" and "Clear saved data" (docs/product.md §3 Settings), both for a person who
 * stays signed in. The two lists, made in `AppContainer`, decide what goes; the key, the token and
 * the joined sessions are not in them and cannot be reached from here.
 *
 * The work runs inside [SessionFence.clear], so no answer that was asked for before brings the old
 * data back. A step that fails does not keep the others from running, and every step can be
 * repeated: after a failure or the end of the process the person starts the reset again.
 *
 * @param scope the app's: a reset outlives the screen and the activity it was started from.
 * @param savedData the steps of "Clear saved data".
 * @param toDefaults the steps of "Reset to defaults" in their order: first what loads or records
 *   something is turned off, then the data goes, then the settings.
 * @param resetLanguage the last step, as it creates the activity again; returns
 *   [ResetOutcome.leavingLanguage].
 */
class AppReset(
    private val scope: CoroutineScope,
    private val fence: SessionFence,
    private val savedData: List<LocalDataWiper>,
    private val toDefaults: List<LocalDataWiper> = emptyList(),
    private val resetLanguage: () -> String? = { null },
) {
    private val running = AtomicBoolean(false)
    private val started = AtomicInteger(0)

    private val _outcome = MutableStateFlow<ResetOutcome?>(null)

    /** The last reset until its message was shown ([messageShown]); null otherwise. */
    val outcome: StateFlow<ResetOutcome?> = _outcome.asStateFlow()

    /** Clears what Garmin can send again; true when nothing of it is left. */
    suspend fun clearSavedData(): Boolean = withContext(NonCancellable) {
        fence.clear { runAll(savedData) }
    }

    /** Starts the reset and returns at once; [outcome] says how it ended. One runs at a time. */
    fun resetToDefaults() {
        if (!running.compareAndSet(false, true)) return
        val number = started.incrementAndGet()
        _outcome.value = null
        scope.launch {
            try {
                var leaving: String? = null
                val complete = fence.clear {
                    runAll(toDefaults + LocalDataWiper { leaving = resetLanguage() })
                }
                _outcome.value = ResetOutcome(complete, leaving, number = number)
            } finally {
                running.set(false)
            }
        }
    }

    /** The navigation has done its part of the [outcome]. */
    fun applied() = _outcome.update { it?.copy(applied = true) }

    /**
     * The person has seen the message about [shown]. A later reset may have ended meanwhile; its
     * [outcome] stays.
     */
    fun messageShown(shown: ResetOutcome) =
        _outcome.update { it?.takeUnless { now -> now.number == shown.number } }

    /** Runs every one of [steps]; true when none failed. */
    private suspend fun runAll(steps: List<LocalDataWiper>): Boolean {
        var complete = true
        for (step in steps) {
            // The others still run; the caller says that something is left.
            if (suspendRunCatching { step.wipe() }.isFailure) complete = false
        }
        return complete
    }
}
