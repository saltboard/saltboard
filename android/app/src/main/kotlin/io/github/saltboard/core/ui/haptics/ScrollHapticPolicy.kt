// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.haptics

import io.github.saltboard.core.ui.motion.PAGE_EPSILON
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * When a pager or a scrolling row plays a haptic (android/docs/design.md §8), as a pure state
 * machine:
 *
 * - one [SaltboardHaptic.PageChange] when the scroll position first reaches a page other than the
 *   last one reached (before any overshoot; the bounce back onto it is not a second change), only
 *   during a user gesture, and never within [debounceMillis] of the previous page-change feedback;
 * - nothing when a swipe snaps back to the page it started on;
 * - one [SaltboardHaptic.ScrollEdge] per user gesture when it first pulls past an end;
 * - nothing for programmatic scrolling (arrows, date picker) and accessibility scroll actions
 *   (TalkBack's scroll actions, Switch Access, Voice Access): a gesture starts only with a user
 *   drag ([onDragStart]) and ends when the scroll comes to rest on a page. A TalkBack two-finger
 *   swipe is a drag for the app and plays like a one-finger swipe;
 * - nothing for the rest of a swipe that a tap interrupts ([onProgrammaticMove]).
 *
 * Positions are in pages (`currentPage + currentPageOffsetFraction`).
 */
class ScrollHapticPolicy(private val debounceMillis: Long = DEBOUNCE_MILLIS) {
    private var userGesture = false
    private var edgePlayed = false
    private var position = Float.NaN
    private var page = 0
    private var lastPageChangeMillis: Long? = null

    /** A user drag starts (a `DragInteraction.Start` of the scrollable's interaction source). */
    fun onDragStart() {
        userGesture = true
        edgePlayed = false
    }

    /**
     * The app moves the pages itself, also while a swipe still settles: the tap behind it has had
     * its feedback, so the user's gesture ends here.
     */
    fun onProgrammaticMove() {
        userGesture = false
    }

    /**
     * The scroll position is now [position] pages, [scrolling] or not, at [nowMillis]. Returns the
     * haptic to play, if any.
     */
    fun onPosition(position: Float, scrolling: Boolean, nowMillis: Long): SaltboardHaptic? {
        val previous = this.position
        this.position = position
        if (previous.isNaN()) {
            page = position.roundToInt()
            return null
        }
        var haptic: SaltboardHaptic? = null
        val reached = reachedPage(previous, position)
        if (reached != null && reached != page) {
            page = reached
            val last = lastPageChangeMillis
            if (userGesture && (last == null || nowMillis - last >= debounceMillis)) {
                lastPageChangeMillis = nowMillis
                haptic = SaltboardHaptic.PageChange
            }
        }
        if (!scrolling && abs(position - position.roundToInt()) <= PAGE_EPSILON) {
            userGesture = false
        }
        return haptic
    }

    /** A user drag is pulling past an end (the scrollable left part of it unconsumed). */
    fun onEdgePull(): SaltboardHaptic? {
        if (!userGesture || edgePlayed) return null
        edgePlayed = true
        return SaltboardHaptic.ScrollEdge
    }

    companion object {
        /** Page-change feedback closer together than this is dropped (fast repeated swipes). */
        const val DEBOUNCE_MILLIS = 60L

        /**
         * The page closest to [to] that a move from [from] to [to] (pages) reaches or crosses, or
         * null when it reaches none.
         */
        fun reachedPage(from: Float, to: Float): Int? {
            val forward = to >= from
            val page = if (forward) floor(to + PAGE_EPSILON) else ceil(to - PAGE_EPSILON)
            val reached = if (forward) {
                page >= from - PAGE_EPSILON
            } else {
                page <= from + PAGE_EPSILON
            }
            return if (reached) page.toInt() else null
        }
    }
}
