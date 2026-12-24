// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import io.github.saltboard.core.coroutines.suspendRunCatching
import io.github.saltboard.data.model.Outings
import io.github.saltboard.data.model.OutingsChange
import io.github.saltboard.data.model.OutingsNotice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * What the list, Today, the activity detail and the joined view do with the joined sessions, in
 * their ViewModel's [scope]: each edit leaves its [notice] for the screen that comes next.
 */
class SessionEdits(private val outings: OutingRepository, private val scope: CoroutineScope) {
    private var editing: Job? = null

    val notice: StateFlow<OutingsNotice?> get() = outings.notice

    /** The screen shows the notice, so no other one does. */
    fun noticeShown() = outings.setNotice(null)

    fun join(ids: List<Long>) = edit { it.join(ids) }

    /** Remembers not to offer to join [ids]. */
    fun keepApart(ids: List<Long>) = edit { it.keepApart(ids) }

    /** Takes the joined sessions of the activity [id] apart. */
    fun separate(id: Long) = edit { it.separate(id) }

    /** Takes [change] back and nothing else; without effect once a later edit builds on it. */
    fun undo(change: OutingsChange) = run(null) { it.undo(change) ?: it }

    private fun edit(what: (Outings) -> Outings) = run(OutingsNotice::Done, what)

    /** One edit at a time: a second quick tap is ignored. */
    private fun run(done: ((OutingsChange) -> OutingsNotice)?, what: (Outings) -> Outings) {
        if (editing?.isActive == true) return
        editing = scope.launch {
            suspendRunCatching { outings.edit(what) }.fold(
                onSuccess = { change ->
                    if (change.before != change.after) done?.let { outings.setNotice(it(change)) }
                },
                onFailure = { outings.setNotice(OutingsNotice.NotStored) },
            )
        }
    }
}
