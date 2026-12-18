// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.devlog

import io.github.saltboard.data.error.GarminException

/**
 * The name of [this] error in the network log: its type, with the HTTP status where it has one
 * (`Http 500`, `InvalidApiKey 401`). Never its message, which can name a path.
 */
fun GarminException.logName(): String = when (this) {
    is GarminException.Http -> "Http $code"
    is GarminException.InvalidApiKey -> "InvalidApiKey $code"
    else -> javaClass.simpleName
}

/** Records that the load of [cacheKey] failed with [error] and no cached answer stood in. */
fun NetworkLog.loadFailed(cacheKey: String, error: GarminException) =
    event(NetworkLogEntry.Kind.LoadFailed, cacheKey, error.logName())
