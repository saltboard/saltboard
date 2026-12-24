// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import io.github.saltboard.data.error.GarminException

/**
 * One card of a screen: loading, hidden (no data), failed (show inline retry) or shown
 * (android/docs/architecture.md section 3 "Per-card loading").
 */
sealed interface Section<out T> {
    /** A part the card reads has not arrived yet: the card's own skeleton in its place. */
    data object Loading : Section<Nothing>

    data object Hidden : Section<Nothing>
    data class Failed(val error: GarminException) : Section<Nothing>
    data class Shown<T>(val value: T) : Section<T>

    val valueOrNull: T? get() = (this as? Shown<T>)?.value
}
