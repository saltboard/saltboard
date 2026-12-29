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
import kotlinx.coroutines.flow.updateAndGet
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
    /** Where its message shows, once it does ([AppReset.mayShow]). */
    val place: ResetMessagePlace? = null,
)

/** The screens that say how a reset ended. */
enum class ResetMessagePlace { Today, Settings }

/**
 * "Reset to defaults" and "Clear saved data" (docs/product.md §3 Settings), both for a person who
 * stays signed in. The two lists, made in `AppContainer`, decide what goes; the key, the token and
 * the joined sessions are not in them and cannot be reached from here.
 *
 * The lists run inside [SessionFence.clear], so no answer that was asked for before brings the old
 * data back. A step that fails does not keep the others from running, and every step can be
 * repeated: after a failure or the end of the process the person starts the reset again.
 *
 * @param scope the app's: a reset outlives the screen and the activity it was started from.
 * @param savedData the steps of "Clear saved data".
 * @param toDefaults the steps of "Reset to defaults" in their order: first what loads or records
 *   something is turned off, then the data goes, then the settings.
 * @param unfenced what both clear after that, outside the fence: slow steps for what no fenced
 *   write brings back (the map tiles), which would hold up every new answer meanwhile.
 * @param resetLanguage the last step, as it creates the activity again; returns
 *   [ResetOutcome.leavingLanguage].
 */
class AppReset(
    private val scope: CoroutineScope,
    private val fence: SessionFence,
    private val savedData: List<LocalDataWiper>,
    private val toDefaults: List<LocalDataWiper> = emptyList(),
    private val unfenced: List<LocalDataWiper> = emptyList(),
    private val resetLanguage: () -> String? = { null },
) {
    private val running = AtomicBoolean(false)
    private val started = AtomicInteger(0)

    private val _outcome = MutableStateFlow<ResetOutcome?>(null)

    /** The last reset until its message was shown ([messageShown]); null otherwise. */
    val outcome: StateFlow<ResetOutcome?> = _outcome.asStateFlow()

    /** Clears what Garmin can send again; true when nothing of it is left. */
    suspend fun clearSavedData(): Boolean = withContext(NonCancellable) {
        clear(savedData)
    }

    /** Starts the reset and returns at once; [outcome] says how it ended. One runs at a time. */
    fun resetToDefaults() {
        if (!running.compareAndSet(false, true)) return
        val number = started.incrementAndGet()
        _outcome.value = null
        scope.launch {
            try {
                var leaving: String? = null
                val cleared = clear(toDefaults)
                val spoken = runAll(listOf(LocalDataWiper { leaving = resetLanguage() }))
                _outcome.value = ResetOutcome(cleared && spoken, leaving, number = number)
            } finally {
                running.set(false)
            }
        }
    }

    /**
     * True for the one [place] that shows the message about [shown]: the first that asks, again
     * after a rotation. While the person goes from Settings to Today, both are on screen.
     */
    fun mayShow(shown: ResetOutcome, place: ResetMessagePlace): Boolean {
        val now = _outcome.updateAndGet {
            if (it?.number == shown.number && it.place == null) it.copy(place = place) else it
        }
        return now?.number == shown.number && now.place == place
    }

    /** The navigation has done its part of the [outcome]. */
    fun applied() = _outcome.update { it?.copy(applied = true) }

    /**
     * The person has seen the message about [shown]. A later reset may have ended meanwhile; its
     * [outcome] stays.
     */
    fun messageShown(shown: ResetOutcome) =
        _outcome.update { it?.takeUnless { now -> now.number == shown.number } }

    /** Runs [steps] behind the fence, then what stays outside it; true when none failed. */
    private suspend fun clear(steps: List<LocalDataWiper>): Boolean {
        val fenced = fence.clear { runAll(steps) }
        return runAll(unfenced) && fenced
    }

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
