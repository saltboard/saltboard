// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.saltboard.R
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.delay

/** What the attribution line says about the age of the data on screen, next to its source. */
sealed interface FreshnessLabel {
    /** Older than [OLD_DATA_MINUTES]: "as of 06:40"; the day too unless it is today ([sameDay]). */
    data class Old(val updatedAt: LocalDateTime, val sameDay: Boolean) : FreshnessLabel

    /**
     * Garmin unreachable: "Offline · saved 06:40", whatever the age. [updatedAt] is null for data
     * that no longer changes (a past day): its time would say nothing.
     */
    data class Offline(val updatedAt: LocalDateTime?, val sameDay: Boolean) : FreshnessLabel

    companion object {
        /**
         * Data up to this many minutes old counts as current and shows no age. Garmin gets a new
         * sync a few times an hour at most, so a younger age would only make people wonder.
         */
        const val OLD_DATA_MINUTES = 30L

        /** Null when there is nothing to say: current data, or data that no longer changes. */
        fun of(
            updatedAtMillis: Long?,
            nowMillis: Long,
            offline: Boolean,
            zone: ZoneId,
        ): FreshnessLabel? {
            fun at(millis: Long) = LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), zone)
            val updatedAt = updatedAtMillis?.let(::at)
            val sameDay = updatedAt?.toLocalDate() == at(nowMillis).toLocalDate()
            val old = updatedAtMillis != null &&
                nowMillis - updatedAtMillis > OLD_DATA_MINUTES * MILLIS_PER_MINUTE
            return when {
                offline -> Offline(updatedAt, sameDay)
                old && updatedAt != null -> Old(updatedAt, sameDay)
                else -> null
            }
        }

        private const val MILLIS_PER_MINUTE = 60_000L
    }
}

/** The [text] next to the source in the attribution line; [offline] adds its icon. */
data class SourceStatus(val text: String, val offline: Boolean)

/**
 * What the attribution line says about the shown data: "as of 06:40", "Offline · saved 06:40", or
 * null for nothing. The age is settled when data arrives, when a refresh ends and when the screen
 * resumes, never by the passing of time, so the line does not change while someone reads.
 *
 * @param updatedAtMillis when the live data on screen was fetched; null when it is final.
 * @param refreshing a refresh of the shown data is in flight: the age waits for its end.
 */
@Composable
fun rememberSourceStatus(
    updatedAtMillis: Long?,
    offline: Boolean,
    refreshing: Boolean,
): SourceStatus? {
    val clock = LocalAppClock.current
    var settledAt by remember { mutableLongStateOf(clock.nowMillis()) }
    LaunchedEffect(updatedAtMillis, offline, refreshing) {
        if (!refreshing) settledAt = clock.nowMillis()
    }
    LifecycleResumeEffect(clock) {
        settledAt = clock.nowMillis()
        onPauseOrDispose { }
    }
    return when (val label = FreshnessLabel.of(updatedAtMillis, settledAt, offline, clock.zone)) {
        null -> null

        is FreshnessLabel.Old -> SourceStatus(
            stringResource(R.string.freshness_as_of, momentText(label.updatedAt, label.sameDay)),
            offline = false,
        )

        is FreshnessLabel.Offline -> SourceStatus(
            label.updatedAt?.let {
                stringResource(R.string.freshness_offline, momentText(it, label.sameDay))
            } ?: stringResource(R.string.error_offline),
            offline = true,
        )
    }
}

/** `06:40`, or `Dec 21, 06:40` on another day, in the user's time format. */
@Composable
private fun momentText(moment: LocalDateTime, sameDay: Boolean): String {
    val is24Hour = is24HourClock()
    return if (sameDay) {
        Format.timeOfDay(moment.toLocalTime(), is24Hour)
    } else {
        Bidi.inSentence(Format.dayMonthTime(moment, is24Hour))
    }
}

/**
 * Smart auto-refresh trigger: calls [onRefreshIfStale] every time the screen becomes visible (app back in the
 * foreground, screen on, tab switch, back from a pushed screen) and then every [periodicMillis] while it stays
 * visible (null = only on resume). The callback decides whether anything is stale.
 */
@Composable
fun AutoRefreshEffect(periodicMillis: Long? = null, onRefreshIfStale: () -> Unit) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val callback by rememberUpdatedState(onRefreshIfStale)
    LaunchedEffect(lifecycleOwner, periodicMillis) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            callback()
            if (periodicMillis != null) {
                while (true) {
                    delay(periodicMillis)
                    callback()
                }
            }
        }
    }
}
