// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.motion

import kotlin.math.tanh

/**
 * [value] with a soft limit past [target]: anything beyond the target in the [direction] of travel
 * (positive or negative; both sides when 0) becomes `target + cap * tanh(excess / cap)`. Near the
 * target it follows the spring almost 1:1, so an M3 Expressive spatial spring still bounces, but it
 * never goes more than [cap] past the target, however fast the spring arrives. A [cap] of 0 (or
 * less) stops at the target: no overshoot. Shared by the floating tab bar's selection lens
 * (`SelectionLens.shaped`) and the pager's settle (`SaltboardHorizontalPager`).
 */
fun softOvershoot(value: Float, target: Float, direction: Int, cap: Float): Float {
    val excess = value - target
    val past = when {
        direction > 0 -> excess > 0f
        direction < 0 -> excess < 0f
        else -> excess != 0f
    }
    return when {
        !past -> value
        cap <= 0f -> target
        else -> target + cap * tanh(excess / cap)
    }
}
