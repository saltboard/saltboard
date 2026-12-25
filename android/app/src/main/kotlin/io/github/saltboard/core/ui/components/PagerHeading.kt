// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/**
 * Where the pages of a [SaltboardPeriodPager] go after a swipe. The screen names a period only when
 * its page rests, so while a flick still moves the pages the arrows count from here ([arrow]).
 */
@Stable
class PagerHeading {
    /**
     * The page the pages settle on after the finger let go; null while they rest, a finger holds
     * them or the app moves them.
     */
    var page: Int? by mutableStateOf(null)
        private set

    /** How many swipes have come to rest. */
    internal var rests by mutableIntStateOf(0)
        private set

    /** How many arrows took over the page of a swipe: the pages turn away from it for each one. */
    internal var turns by mutableIntStateOf(0)
        private set

    /** The [turns] the pages have followed. */
    private var followed = 0

    /** Whether an arrow has taken a swipe over that the pages still follow. */
    internal val isTurning: Boolean get() = turns != followed

    /** The pages turn to the screen's page now; whether an arrow sends them away from a swipe. */
    internal fun follow(): Boolean = isTurning.also { followed = turns }

    /** Runs [settle], which brings the pages to [page] unless a finger or the app takes over. */
    internal suspend fun settling(page: Int, settle: suspend () -> Unit) {
        this.page = page
        try {
            settle()
            rests++
        } finally {
            this.page = null
        }
    }

    /** Whether ‹ has a page to go to, up to the [last] one; [resting] while no swipe is heading. */
    fun canGoBack(last: Int, resting: Boolean): Boolean = page?.let { it < last } ?: resting

    /** Whether › has a page to go to; [resting] while no swipe is heading. */
    fun canGoForward(resting: Boolean): Boolean = page?.let { it > 0 } ?: resting

    /**
     * What an arrow does: the screen first shows the page a swipe is heading for ([show]), then
     * goes one period on ([step]). A second tap before the pages turn counts from the first one.
     */
    fun arrow(show: (page: Int) -> Unit, step: () -> Unit): () -> Unit = {
        page?.let {
            page = null
            turns++
            show(it)
        }
        step()
    }
}

@Composable
fun rememberPagerHeading(): PagerHeading = remember { PagerHeading() }
