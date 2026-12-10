// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.network

/**
 * Turns a request path or cache key into a template without personal values or secrets, for
 * debug logs and exception messages: `/hrv-service/hrv/2026-12-01` ->
 * `/hrv-service/hrv/{date}`, `activity/123/details` -> `activity/{id}/details`. The query and
 * fragment are dropped (`?…` -> `?{query}`), so is the scheme and host of a full URL; key-like
 * segments (long, with digits) become `{redacted}`.
 */
internal object SafePath {
    private val DATE = Regex("""\d{4}-\d{2}-\d{2}""")
    private val NUMBER = Regex("""-?\d+(\.\d+)?""")
    private val SECRET_LIKE = Regex("""[A-Za-z0-9_\-.%=+]{20,}""")

    /** The redacted template of [raw]: a path, a cache key (`name/2026-12-01`) or a full URL. */
    fun redact(raw: String): String {
        val afterScheme = raw.substringAfter("://", missingDelimiterValue = "")
        val withoutHost = if (afterScheme.isEmpty()) {
            raw
        } else {
            "/" + afterScheme.substringAfter('/', missingDelimiterValue = "")
        }
        val cut = withoutHost.indexOfFirst { it == '?' || it == '#' }
        val path = if (cut >= 0) withoutHost.substring(0, cut) else withoutHost
        val suffix = if (cut >= 0) "?{query}" else ""
        return path.split('/').joinToString("/") { segment ->
            when {
                segment.matches(DATE) -> "{date}"
                segment.matches(NUMBER) -> "{id}"
                segment.matches(SECRET_LIKE) && segment.any(Char::isDigit) -> "{redacted}"
                DATE.containsMatchIn(segment) -> DATE.replace(segment, "{date}")
                else -> segment
            }
        } + suffix
    }
}
