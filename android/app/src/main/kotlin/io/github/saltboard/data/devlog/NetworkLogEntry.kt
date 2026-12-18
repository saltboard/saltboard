// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.devlog

/**
 * How much the network log of the developer options keeps (#224). [Off] keeps nothing;
 * [Basic] keeps redacted request lines, cache decisions and failed loads, without headers,
 * bodies or health values; [Extended] also keeps the full path with its query and the response
 * body, with the key and the token masked ([LogMasking]).
 */
enum class NetworkLogLevel { Off, Basic, Extended }

/**
 * One line of the network log. Every text in it is already masked ([LogMasking]) when it is
 * added to [NetworkLog]; at [NetworkLogLevel.Basic] [target] is a redacted template
 * (`/hrv-service/hrv/{date}`) and [body] is [Body.None].
 *
 * @property id unique within the process, increasing; the log screen opens an entry by it.
 * @property atMillis when the entry was recorded (epoch millis, from the app's clock).
 * @property level the level it was recorded at.
 * @property method the HTTP method of a [Kind.Request]; null for the other kinds.
 * @property target the request path (with the query at the extended level) or the cache key.
 * @property status the HTTP status of a [Kind.Request]; null for a network error and the other
 *   kinds.
 * @property durationMillis how long a [Kind.Request] took; null for the other kinds.
 * @property detail the error type of a network error or a failed load (never its message, which
 *   can quote a URL or a body).
 */
data class NetworkLogEntry(
    val id: Long = 0,
    val atMillis: Long = 0,
    val level: NetworkLogLevel,
    val kind: Kind,
    val method: String? = null,
    val target: String,
    val status: Int? = null,
    val durationMillis: Long? = null,
    val detail: String? = null,
    val body: Body = Body.None,
) {
    /** What the entry records. */
    enum class Kind {
        /** One HTTP request to Garmin and its answer (or its network error). */
        Request,

        /** A fresh cached answer was used: no request. */
        CacheFresh,

        /** A request for the same data had just finished, so its answer was reused. */
        CacheShared,

        /** Garmin could not be reached (offline, rate limited): the stale cached answer is used. */
        CacheStale,

        /** A load failed and no cached answer could stand in: the card shows its failure. */
        LoadFailed,
    }

    /** The response body of an extended entry. */
    sealed interface Body {
        /** No body kept: a basic entry, or not a request. */
        data object None : Body

        /** The body as text, cut to [NetworkLog.MAX_BODY_CHARS] when [truncated]. */
        data class Text(val value: String, val truncated: Boolean) : Body

        /** Never kept: the token exchange, whose answer is the token itself. */
        data object Hidden : Body

        /** Not text (a FIT file): only its size in bytes, when known. */
        data class Binary(val bytes: Long?) : Body
    }

    /** How the row shows the entry: always as an icon and a text, never by colour alone. */
    val outcome: Outcome
        get() = when (kind) {
            Kind.Request -> when (status) {
                null -> Outcome.Error
                in HTTP_OK -> Outcome.Success
                in HTTP_SERVER_ERROR -> Outcome.Error
                else -> Outcome.Warning
            }

            Kind.CacheFresh, Kind.CacheShared, Kind.CacheStale -> Outcome.Cache

            Kind.LoadFailed -> Outcome.Error
        }

    /** The status group of an entry. */
    enum class Outcome {
        /** 2xx. */
        Success,

        /** 3xx and 4xx (404, 429): Garmin answered, but not with data. */
        Warning,

        /** 5xx, a network error or a failed load. */
        Error,

        /** A cache decision; no request. */
        Cache,
    }

    private companion object {
        val HTTP_OK = 200..299
        val HTTP_SERVER_ERROR = 500..599
    }
}
