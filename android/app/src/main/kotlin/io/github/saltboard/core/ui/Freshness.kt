// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.saltboard.R
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.delay

/** What the header says about the age of the data on screen (smart auto-refresh). */
sealed interface FreshnessLabel {
    data object JustNow : FreshnessLabel
    data class MinutesAgo(val minutes: Long) : FreshnessLabel
    data class HoursAgo(val hours: Long) : FreshnessLabel
    data class DaysAgo(val days: Long) : FreshnessLabel

    /** Garmin unreachable: "Offline · updated 14:05" ([sameDay] = only the time is shown). */
    data class Offline(val updatedAt: LocalDateTime, val sameDay: Boolean) : FreshnessLabel

    companion object {
        /** Null when there is nothing to say: no live data on screen ([updatedAtMillis] null). */
        fun of(
            updatedAtMillis: Long?,
            nowMillis: Long,
            offline: Boolean,
            zone: ZoneId,
        ): FreshnessLabel? {
            if (updatedAtMillis == null) return null
            if (offline) {
                val at = LocalDateTime.ofInstant(Instant.ofEpochMilli(updatedAtMillis), zone)
                val now = LocalDateTime.ofInstant(Instant.ofEpochMilli(nowMillis), zone)
                return Offline(at, sameDay = at.toLocalDate() == now.toLocalDate())
            }
            val minutes = ((nowMillis - updatedAtMillis).coerceAtLeast(0)) / 60_000
            return when {
                minutes < 1 -> JustNow
                minutes < 60 -> MinutesAgo(minutes)
                minutes < 24 * 60 -> HoursAgo(minutes / 60)
                else -> DaysAgo(minutes / (24 * 60))
            }
        }
    }
}

/** "Updated 3 min ago" / "Offline · updated 14:05" for the period top bar; ticks every 30 s. Null = nothing to show. */
@Composable
fun freshnessText(updatedAtMillis: Long?, offline: Boolean): String? {
    val clock = LocalAppClock.current
    val now by produceState(clock.nowMillis(), updatedAtMillis, offline) {
        while (true) {
            value = clock.nowMillis()
            delay(30_000)
        }
    }
    return when (
        val label = FreshnessLabel.of(
            updatedAtMillis,
            now,
            offline,
            clock.zone,
        )
    ) {
        null -> null

        FreshnessLabel.JustNow -> stringResource(R.string.freshness_just_now)

        is FreshnessLabel.MinutesAgo -> stringResource(
            R.string.freshness_minutes_ago,
            label.minutes,
        )

        is FreshnessLabel.HoursAgo -> stringResource(R.string.freshness_hours_ago, label.hours)

        is FreshnessLabel.DaysAgo -> stringResource(R.string.freshness_days_ago, label.days)

        is FreshnessLabel.Offline -> {
            val is24Hour = is24HourClock()
            val updated = if (label.sameDay) {
                Format.timeOfDay(label.updatedAt.toLocalTime(), is24Hour)
            } else {
                Format.shortDateTime(label.updatedAt, is24Hour)
            }
            stringResource(R.string.freshness_offline, updated)
        }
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
