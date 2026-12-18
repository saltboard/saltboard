// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.error

import io.github.saltboard.data.network.SafePath

/**
 * Every failure of the data layer is one of these. ViewModels map them to UI messages (see
 * core/ui/UiState.kt). Messages never contain the API key or token, and no personal value
 * either: request paths are kept only as redacted templates
 * ([SafePath.redact]: no dates, ids, key-like segments or query strings), and the message of a
 * cause (a parser can quote the response JSON) is never copied, only its type. The cause object
 * itself is kept for debugging.
 */
sealed class GarminException(message: String, cause: Throwable? = null) :
    Exception(message, cause) {
    /** No key stored: the user must log in. */
    class NoApiKey : GarminException("No Personal API key stored")

    /** The token endpoint rejected the key (401/403): expired, deleted or mistyped key. */
    class InvalidApiKey(val code: Int) : GarminException("Personal API key rejected (HTTP $code)")

    /** A data call still returned 401 after a fresh token was exchanged. */
    class Unauthorized : GarminException("Unauthorized after token refresh")

    /** HTTP 429 that persisted after the built-in retries. */
    class RateLimited(val retryAfterSeconds: Long?) :
        GarminException("Rate limited by Garmin (retry after ${retryAfterSeconds ?: "?"} s)")

    /**
     * HTTP 404: the endpoint or the item does not exist for this account. [path] is the redacted
     * template of the request name or cache key it was built from.
     */
    class NotFound(rawPath: String) : GarminException("Not found: ${SafePath.redact(rawPath)}") {
        val path: String = SafePath.redact(rawPath)
    }

    /** Any other non-success HTTP status; [path] is redacted like [NotFound.path]. */
    class Http(val code: Int, rawPath: String) :
        GarminException("HTTP $code for ${SafePath.redact(rawPath)}") {
        val path: String = SafePath.redact(rawPath)
    }

    /** No connection, DNS failure, timeout... */
    class Network(cause: Throwable) :
        GarminException("Network error: ${cause.javaClass.simpleName}", cause)

    /**
     * The body could not be decoded into the expected model. The message names only the redacted
     * [path] and the cause's type: serialization errors quote the JSON (health values), so
     * `cause.message` is left out.
     */
    class Parse(rawPath: String, cause: Throwable) :
        GarminException(
            "Unexpected response for ${SafePath.redact(rawPath)} (${cause.javaClass.simpleName})",
            cause,
        ) {
        val path: String = SafePath.redact(rawPath)
    }

    /** Anything else (Keystore, disk I/O, programming errors): never crash, show a generic message. */
    class Unexpected(cause: Throwable) :
        GarminException("Unexpected error: ${cause.javaClass.simpleName}", cause)

    /** True when the user has to log in again (key missing or rejected). */
    val requiresLogin: Boolean get() = this is NoApiKey || this is InvalidApiKey ||
        this is Unauthorized
}
