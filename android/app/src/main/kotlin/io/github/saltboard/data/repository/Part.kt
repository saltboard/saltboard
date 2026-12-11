// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import io.github.saltboard.data.network.GarminException
import kotlinx.coroutines.CancellationException

/** Result of loading one part of a screen: the data (null = no data) or the failure. */
sealed interface Part<out T> {
    data class Loaded<T>(val value: T) : Part<T>
    data class Failed(val error: GarminException) : Part<Nothing>

    val valueOrNull: T? get() = (this as? Loaded<T>)?.value
    val errorOrNull: GarminException? get() = (this as? Failed)?.error
}

/** The loaded value transformed by [transform]; a failure stays the same failure. */
inline fun <T, R> Part<T>.map(transform: (T) -> R): Part<R> = when (this) {
    is Part.Loaded -> Part.Loaded(transform(value))
    is Part.Failed -> this
}

/** This part, or [shown] when this one failed and [shown] holds a value: a reload never blanks. */
fun <T> Part<T>.orShown(shown: Part<T>?): Part<T> =
    if (this is Part.Failed && shown is Part.Loaded) shown else this

/** Runs [block] and captures any exception as [Part.Failed] (non-Garmin ones as Unexpected). Cancellation is rethrown. */
suspend fun <T> loadPart(block: suspend () -> T): Part<T> = try {
    Part.Loaded(block())
} catch (e: CancellationException) {
    throw e
} catch (e: GarminException) {
    Part.Failed(e)
} catch (e: Exception) {
    Part.Failed(GarminException.Unexpected(e))
}
