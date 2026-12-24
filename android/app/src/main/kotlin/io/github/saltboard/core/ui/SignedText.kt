// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import kotlin.math.abs

/*
 * Changes as signed numbers (docs/health.md section 6), one way for every screen.
 */

/** [magnitude] with the sign of [delta]: U+2212 minus for negative numbers, "+" for positive. */
internal fun signed(delta: Double, magnitude: String): String = when {
    delta > 0 -> "+$magnitude"
    delta < 0 -> "−$magnitude"
    else -> magnitude
}

internal fun signedInt(delta: Double, unit: String = ""): String = signed(
    delta,
    Format.integer(abs(delta)) + unit,
)

internal fun signedDecimal(delta: Double, unit: String = ""): String = signed(
    delta,
    Format.decimal(abs(delta)) + unit,
)

internal fun signedPercent(delta: Double): String = signedInt(delta, "%")

internal fun signedDuration(deltaSeconds: Double): String =
    signed(deltaSeconds, Format.duration(abs(deltaSeconds)))
