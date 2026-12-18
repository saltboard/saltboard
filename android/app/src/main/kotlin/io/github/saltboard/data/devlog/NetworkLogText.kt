// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.devlog

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * The plain text of network log entries for "Copy": one technical line per entry (ISO time with
 * the offset, what happened, status, duration, level), then the body of an extended entry,
 * indented. Like logcat lines it is not translated: it is pasted into bug reports, which are
 * written in English. The entries are already masked; [NetworkLog.copyText] masks the result once
 * more.
 */
object NetworkLogText {
    private val TIME: DateTimeFormatter = DateTimeFormatter.ISO_OFFSET_DATE_TIME

    /** [entries] in the order given, separated by blank lines, times in [zone]. */
    fun format(entries: List<NetworkLogEntry>, zone: ZoneId): String =
        entries.joinToString("\n\n") { format(it, zone) }

    /** One entry: its line and, for an extended request, its body. */
    fun format(entry: NetworkLogEntry, zone: ZoneId): String = buildString {
        append(Instant.ofEpochMilli(entry.atMillis).atZone(zone).format(TIME))
        append(' ').append(headline(entry))
        append(" [").append(entry.level.name.lowercase()).append(']')
        when (val body = entry.body) {
            NetworkLogEntry.Body.None -> Unit

            NetworkLogEntry.Body.Hidden -> append("\n  body: hidden (token exchange)")

            is NetworkLogEntry.Body.Binary ->
                append("\n  body: not text, ${body.bytes ?: "?"} bytes, not kept")

            is NetworkLogEntry.Body.Text -> {
                append(if (body.truncated) "\n  body (truncated):" else "\n  body:")
                if (body.value.isEmpty()) append(" empty")
                body.value.lines().forEach { append("\n  ").append(it) }
            }
        }
    }

    /**
     * What happened, without the time: `GET /path -> 404 (312 ms)`, `GET /path -> network error
     * (UnknownHostException)`, `cache fresh: sleep/{date}`, `load failed: sleep/{date} (Http 500)`.
     */
    fun headline(entry: NetworkLogEntry): String = when (entry.kind) {
        NetworkLogEntry.Kind.Request -> buildString {
            append(entry.method.orEmpty()).append(' ').append(entry.target).append(" -> ")
            append(entry.status?.toString() ?: "network error")
            if (entry.status == null && entry.detail != null) append(" (${entry.detail})")
            entry.durationMillis?.let { append(" ($it ms)") }
        }

        NetworkLogEntry.Kind.CacheFresh -> "cache fresh: ${entry.target}"

        NetworkLogEntry.Kind.CacheShared -> "cache shared: ${entry.target}"

        NetworkLogEntry.Kind.CacheStale ->
            "cache stale: ${entry.target}" +
                (entry.detail?.let { " ($it)" } ?: "")

        NetworkLogEntry.Kind.LoadFailed ->
            "load failed: ${entry.target}" +
                (entry.detail?.let { " ($it)" } ?: "")
    }
}
