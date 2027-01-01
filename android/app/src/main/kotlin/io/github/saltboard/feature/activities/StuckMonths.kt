// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activities

import androidx.compose.ui.unit.Density
import io.github.saltboard.core.ui.translucent.StuckZone
import kotlin.math.roundToInt

/** Where the header of a month stands in the list: [offset] px below its top, [size] px high. */
internal class HeaderPlace(val index: Int, val key: Any, val offset: Int, val size: Int)

/** The first item of the list in sight, scrolled out by [past] px. */
internal class ListTop(val index: Int, val past: Int)

/**
 * The headers that belong to the top bar ([StuckZone]): the month [shown] at the top of the list
 * and, as soon as it pushes that one, the [next]. Null while the first month still scrolls with the
 * list.
 */
internal data class StuckMonths(
    val zone: StuckZone,
    private val shown: Any? = null,
    private val next: Any? = null,
) {
    fun isLifted(key: Any): Boolean = key == shown || key == next

    /** How much (px) of the header is above the list, where it is not seen. */
    fun pushedOut(key: Any): Int = if (key == shown) zone.push else 0
}

/**
 * The [StuckMonths] of a list whose first item in sight is [top]; the bar also takes in what is
 * [above] the list (px). Only the first month makes the bar grow: from then on there is always one
 * at the top. While the next month pushes the last one out, the bar goes from the height of the one
 * to that of the other.
 */
internal fun stuckMonths(
    headers: List<HeaderPlace>,
    top: ListTop,
    above: Int,
    density: Density,
): StuckMonths {
    val shown = headers.lastOrNull { it.index <= top.index }
    val progress = when {
        shown == null -> 0f
        top.index == FIRST_MONTH -> StuckZone.progress(top.past, density)
        else -> 1f
    }
    if (shown == null || progress == 0f) {
        return StuckMonths(StuckZone(above + (headers.firstOrNull()?.size ?: 0)))
    }
    val next = headers.firstOrNull { it.index > top.index && it.offset < shown.size }
    // 1 when the next month only touches the shown one, 0 when it has taken its place.
    val left = if (next == null) 1f else next.offset / shown.size.toFloat()
    val height = (shown.size * left + (next?.size ?: 0) * (1f - left)).roundToInt()
    return StuckMonths(StuckZone(above + height, progress, -shown.offset), shown.key, next?.key)
}

/** The item of the first month's header: the totals of the whole list stand before it. */
private const val FIRST_MONTH = 1
