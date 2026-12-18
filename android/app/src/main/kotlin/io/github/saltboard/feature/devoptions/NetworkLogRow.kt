// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.devoptions

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextDirection
import io.github.saltboard.R
import io.github.saltboard.core.time.AppClock
import io.github.saltboard.core.ui.Bidi
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalAppClock
import io.github.saltboard.core.ui.is24HourClock
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.data.devlog.NetworkLogEntry
import io.github.saltboard.data.devlog.NetworkLogEntry.Kind
import io.github.saltboard.data.devlog.NetworkLogEntry.Outcome
import java.time.Instant

/** The icon and the word of an [Outcome]: the status never relies on its colour alone. */
internal val Outcome.icon: ImageVector
    get() = when (this) {
        Outcome.Success -> Icons.Filled.CheckCircle
        Outcome.Warning -> Icons.Filled.Warning
        Outcome.Error -> Icons.Filled.Error
        Outcome.Cache -> Icons.Filled.Storage
    }

@get:StringRes
internal val Outcome.label: Int
    get() = when (this) {
        Outcome.Success -> R.string.dev_log_status_success
        Outcome.Warning -> R.string.dev_log_status_warning
        Outcome.Error -> R.string.dev_log_status_error
        Outcome.Cache -> R.string.dev_log_status_cache
    }

/** The status colour of an [Outcome]: the trend colours, checked for contrast (design.md 2.1). */
@Composable
internal fun Outcome.color(): Color = when (this) {
    Outcome.Success -> SaltboardTheme.colors.trendGood
    Outcome.Warning -> SaltboardTheme.colors.trendWarn
    Outcome.Error -> SaltboardTheme.colors.trendBad
    Outcome.Cache -> SaltboardTheme.colors.trendNeutral
}

/** What a cache decision or a failed load says, in the user's language. */
@StringRes
internal fun Kind.description(): Int? = when (this) {
    Kind.Request -> null
    Kind.CacheFresh -> R.string.dev_log_cache_fresh
    Kind.CacheShared -> R.string.dev_log_cache_shared
    Kind.CacheStale -> R.string.dev_log_cache_stale
    Kind.LoadFailed -> R.string.dev_log_load_failed
}

/**
 * Paths, keys and bodies are technical left-to-right text, also in Arabic, in a monospaced face
 * so ids and dates line up.
 */
@Composable
internal fun technicalStyle(base: TextStyle = MaterialTheme.typography.bodyMedium): TextStyle =
    base.copy(fontFamily = FontFamily.Monospace, textDirection = TextDirection.Ltr)

/**
 * The status line of [entry], each part a bidi isolate: `Warning · 404 · 312 ms · 14:02`, or the
 * network error's type for a request without an answer.
 */
@Composable
internal fun statusLine(entry: NetworkLogEntry, clock: AppClock = LocalAppClock.current): String {
    val parts = buildList {
        add(stringResource(entry.outcome.label))
        if (entry.kind == Kind.Request) {
            // The HTTP status is a code, not a number: always the digits Garmin sent.
            add(entry.status?.toString() ?: stringResource(R.string.dev_log_no_answer))
            if (entry.status == null) entry.detail?.let { add(it) }
        } else {
            entry.detail?.let { add(it) }
        }
        val ms = stringResource(R.string.unit_ms)
        entry.durationMillis?.let { add("${Format.integer(it)} $ms") }
        val time = Instant.ofEpochMilli(entry.atMillis).atZone(clock.zone).toLocalTime()
        add(Format.timeOfDay(time, is24HourClock()))
    }
    return parts.joinToString(" · ") { Bidi.isolate(it) }
}

/** The headline of [entry]: `GET /path` for a request, what happened for the other kinds. */
@Composable
internal fun headline(entry: NetworkLogEntry): String = entry.kind.description()
    ?.let { stringResource(it) }
    ?: "${entry.method.orEmpty()} ${entry.target}"

/**
 * One row of the network log, item [index] of [count]: the status icon in its colour, the
 * request (or what happened) and the status line, read by TalkBack as one statement; tapping it
 * opens the entry in full.
 */
@Composable
internal fun NetworkLogRow(entry: NetworkLogEntry, index: Int, count: Int, onOpen: () -> Unit) {
    SegmentedListItem(
        onClick = onOpen,
        shapes = ListItemDefaults.segmentedShapes(index, count),
        modifier = Modifier.semantics(mergeDescendants = true) {},
        leadingContent = {
            Icon(entry.outcome.icon, contentDescription = null, tint = entry.outcome.color())
        },
        supportingContent = { RowSupportingText(entry) },
    ) {
        val isRequest = entry.kind == Kind.Request
        Text(
            headline(entry),
            style = if (isRequest) technicalStyle() else MaterialTheme.typography.bodyLarge,
            maxLines = 3,
        )
    }
}

/** The supporting lines of a row: the cache key of a non-request entry, then the status line. */
@Composable
private fun RowSupportingText(entry: NetworkLogEntry) {
    Column {
        if (entry.kind != Kind.Request) {
            Text(entry.target, style = technicalStyle(MaterialTheme.typography.bodySmall))
        }
        Text(statusLine(entry))
    }
}
