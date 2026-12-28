// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import androidx.compose.ui.geometry.Offset

/**
 * The rings of a generated sport scene layer in viewport units. Its path is `Mx,y`, then for each ring
 * `l` with the steps from point to point, and `m` with the step to the next ring
 * (design/sport-art/out.py `shape`).
 */
internal fun ArtLayer.rings(): List<List<Offset>> {
    var at = point(d.substring(1, d.indexOf('l')))
    return d.substring(d.indexOf('l')).split('m').mapIndexed { i, ring ->
        val (move, steps) = ring.split('l')
        if (i > 0) at += point(move)
        listOf(at) + steps.split(' ').map { step ->
            at += point(step)
            at
        }
    }
}

private fun point(pair: String): Offset {
    val (x, y) = pair.split(',')
    return Offset(x.toFloat(), y.toFloat())
}
