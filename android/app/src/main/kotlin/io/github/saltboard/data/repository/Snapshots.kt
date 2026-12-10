// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.BodyBatteryDay
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.DailySummary
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.HeartRateDay
import io.github.saltboard.data.model.HrvDay
import io.github.saltboard.data.model.HrvSummary
import io.github.saltboard.data.model.MaxMetDay
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.data.network.GarminException
import java.time.LocalDate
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

/** Data for the Today screen (one calendar day). */
data class DaySnapshot(
    val date: LocalDate,
    val summary: Part<DailySummary?>,
    val sleep: Part<DailySleep?>,
    val hrv: Part<HrvDay?>,
    val heartRate: Part<HeartRateDay?>,
    val bodyBattery: Part<BodyBatteryDay?>,
    val activities: Part<List<ActivityListItem>>,
    val weighIns: Part<List<WeightEntry>>,
) {
    private val parts get() = listOf(
        summary,
        sleep,
        hrv,
        heartRate,
        bodyBattery,
        activities,
        weighIns,
    )

    /** Errors of the parts that failed (show one snackbar, keep the rest on screen). */
    val errors: List<GarminException> get() = parts.mapNotNull { it.errorOrNull }

    /** First error that requires logging in again, if any. */
    val loginError: GarminException? get() = errors.firstOrNull { it.requiresLogin }
}

/** Data for the Week and Month screens. Lists are sorted oldest first (activities newest first). */
data class PeriodSnapshot(
    val range: DateRange,
    val days: Part<List<DailySummaryV2>>,
    val sleep: Part<List<DailySleep>>,
    val hrv: Part<List<HrvSummary>>,
    val activities: Part<List<ActivityListItem>>,
    val maxMetrics: Part<List<MaxMetDay>>,
    val weighIns: Part<List<WeightEntry>>,
    /** The latest weigh-in before [range] (Garmin's `previousDateWeight`); null = none. */
    val weighInBefore: WeightEntry? = null,
) {
    private val parts get() = listOf(days, sleep, hrv, activities, maxMetrics, weighIns)
    val errors: List<GarminException> get() = parts.mapNotNull { it.errorOrNull }
    val loginError: GarminException? get() = errors.firstOrNull { it.requiresLogin }
}
