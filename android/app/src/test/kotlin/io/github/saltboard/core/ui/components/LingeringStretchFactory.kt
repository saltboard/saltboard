// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.OverscrollFactory
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import kotlin.math.abs

/**
 * An [OverscrollFactory] for tests whose effects stand in for a phone's stretch at the end of a
 * horizontal scrollable that does not settle (#147): once a user drag pulls past the end, the
 * effect reports [OverscrollEffect.isInProgress] for good, as a stretch whose release animation
 * never finishes would. Robolectric cannot show the real one: its `EdgeEffect` does not stretch
 * and nothing is drawn, so the platform effect never leaves its rest state there.
 *
 * Everything else goes to the platform's effects from [platform].
 */
class LingeringStretchFactory(private val platform: OverscrollFactory) : OverscrollFactory {
    private val effects = mutableListOf<LingeringStretch>()

    /** True once a user drag pulled any effect of this factory past a horizontal end. */
    val stretched: Boolean get() = effects.any { it.stretched }

    override fun createOverscrollEffect(): OverscrollEffect =
        LingeringStretch(platform.createOverscrollEffect()).also { effects += it }

    override fun equals(other: Any?): Boolean = other === this

    override fun hashCode(): Int = System.identityHashCode(this)
}

/** One effect of [LingeringStretchFactory]. */
private class LingeringStretch(private val platform: OverscrollEffect) :
    OverscrollEffect by platform {
    var stretched = false
        private set

    override val isInProgress: Boolean get() = stretched || platform.isInProgress

    override fun applyToScroll(
        delta: Offset,
        source: NestedScrollSource,
        performScroll: (Offset) -> Offset,
    ): Offset = platform.applyToScroll(delta, source) { available ->
        val consumed = performScroll(available)
        if (source == NestedScrollSource.UserInput && abs(available.x - consumed.x) > PULL_PX) {
            stretched = true
        }
        consumed
    }

    private companion object {
        /** Unconsumed drag (px) below this is float rounding, as for the platform effect. */
        const val PULL_PX = 0.5f
    }
}
