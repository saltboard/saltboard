// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import io.github.saltboard.core.ui.motion.rememberAnimatorDurationScale
import kotlin.math.roundToInt

/**
 * Numbers that count up from 0 to their value (docs/ux-empty-states.md section 3: when a refresh
 * replaces Today's hint card with data, the number of steps counts up as its bar fills). The pure
 * parts are here for the unit tests (CountUpTest); [rememberCountUp] runs them with the M3E motion
 * scheme and snaps when the system's "Remove animations" is on.
 */
object CountUp {
    /**
     * The number shown at [fraction] (0..1, clamped) of the count from 0 to [target]: rounded to
     * the nearest whole number and never past the target, so the last frame shows the real value.
     */
    fun valueAt(target: Int, fraction: Float): Int {
        val f = fraction.coerceIn(0f, 1f)
        val value = (target * f).roundToInt()
        return if (target >= 0) value.coerceAtMost(target) else value.coerceAtLeast(target)
    }

    /**
     * True when the screen moves from a hint card ([previousHint] set) to data ([currentHint]
     * null): the moment the numbers count up. Any other change (a hint appearing after a failed
     * refresh, one hint replacing another, data refreshed) snaps.
     */
    fun replacesHint(previousHint: Any?, currentHint: Any?): Boolean =
        previousHint != null && currentHint == null
}

/**
 * [target] counting up from 0 with the motion scheme's slow effects spec (no overshoot: a number
 * never shows more than its value) when [play] turns true; otherwise, and with "Remove
 * animations" on, [target] at once. Later changes of [target] snap. Null (unknown, "—") stays
 * null.
 */
@Composable
fun rememberCountUp(target: Int?, play: Boolean): Int? {
    val reduceMotion = rememberAnimatorDurationScale() == 0f
    val animate = play && !reduceMotion
    // Keyed on [play]: the first frame after the hint leaves already shows 0, never the full value.
    val progress = remember(play) { Animatable(if (animate) 0f else 1f) }
    val spec = MaterialTheme.motionScheme.slowEffectsSpec<Float>()
    LaunchedEffect(progress) {
        if (animate) progress.animateTo(1f, spec) else progress.snapTo(1f)
    }
    return target?.let { CountUp.valueAt(it, progress.value) }
}
