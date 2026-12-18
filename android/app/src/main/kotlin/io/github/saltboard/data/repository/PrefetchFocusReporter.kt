// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/**
 * One screen's link to prefetch, used by composition in its ViewModel: only a visible screen
 * reports a focus (a load that ends after the user left must not take the focus of the screen now
 * shown, nor prefetch from the background), and leaving clears only the focus this screen
 * reported last. Without a [sink] (tests) nothing is reported.
 */
class PrefetchFocusReporter(private val sink: PrefetchFocusSink?) {
    /** Whether the screen is visible; true from the start (a new screen is shown). */
    var visible: Boolean = true
        private set

    /** The focus this screen reported last; null before the first and after leaving. */
    private var lastFocus: PrefetchFocus? = null

    /** Items prefetch has finished; none without a sink. */
    val completed: Flow<PrefetchItem> get() = sink?.completed ?: emptyFlow()

    /** Gives prefetch the focus on [focus], only while the screen is visible. */
    fun report(focus: PrefetchFocus) {
        if (!visible) return
        lastFocus = focus
        sink?.focus(focus)
    }

    /** The screen is visible again; the ViewModel reports its focus once its page is loaded. */
    fun onVisible() {
        visible = true
    }

    /** The screen or the app went away: its own focus is cleared, another screen's is kept. */
    fun onHidden() {
        visible = false
        lastFocus?.let { sink?.clearFocus(it) }
        lastFocus = null
    }

    /** The visible screen moves to another page: nothing is prefetched around the one it left. */
    fun pause() {
        if (visible) sink?.pause()
    }
}
