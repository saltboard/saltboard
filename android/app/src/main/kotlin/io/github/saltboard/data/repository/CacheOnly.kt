// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import io.github.saltboard.core.stats.TrendMath
import io.github.saltboard.core.time.DateRange
import java.time.LocalDate
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext

/**
 * Marks the repository calls made inside it as cache-only ([GarminRepository.cachedOnly]): each one is
 * answered from the cache, stale or not, and never goes to Garmin. A call whose key is not cached fails and
 * sets [missed], so the caller knows the result is incomplete.
 */
class CacheOnlyRequest : AbstractCoroutineContextElement(Key) {
    /** True once any call inside missed the cache. */
    @Volatile
    var missed = false
        private set

    /** Called by the network layer (or a fake) when a key is not cached. */
    fun onMiss() {
        missed = true
    }

    companion object Key : CoroutineContext.Key<CacheOnlyRequest>
}

/**
 * Runs [block] with a [CacheOnlyRequest]: its value when every call was answered from the cache, null when
 * any call missed it or [block] failed.
 */
suspend fun <T> runCacheOnly(block: suspend () -> T): T? {
    val request = CacheOnlyRequest()
    val value = try {
        withContext(request) { block() }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        return null
    }
    return if (request.missed) null else value
}

/**
 * The ranges behind [DayCalls] and [PeriodCalls] beyond the shown day or period, defined once, so
 * the screens and prefetch (`RepositoryPrefetchTarget`) ask for the same cache keys
 * (architecture.md section 10.1).
 */
object ScreenRequests {
    /** Days before the shown day in Today's context (its 28-day baselines). */
    const val DAY_CONTEXT_DAYS = 28L

    /** Today's context of [date]: the [DAY_CONTEXT_DAYS] days before it and the day itself. */
    fun dayContext(date: LocalDate): DateRange = DateRange(date.minusDays(DAY_CONTEXT_DAYS), date)

    /** Days that Me compares the last 28 days with ([comparedBefore]). */
    const val COMPARED_BEFORE_DAYS = 90

    /**
     * The days before [dayContext] of [today] that Me compares the last weeks with: 90 days or 12
     * weeks before the last 28 days or four weeks (docs/health.md section 2.4). All of them have
     * settled, so they are read once.
     */
    fun comparedBefore(today: LocalDate): DateRange =
        DateRange.lastDays(dayContext(today).start.minusDays(1), COMPARED_BEFORE_DAYS)

    /** The baseline of a week or month: the [TrendMath.BASELINE_DAYS] days before it. */
    fun periodBaseline(range: DateRange): DateRange =
        DateRange.lastDays(range.start.minusDays(1), TrendMath.BASELINE_DAYS)

    /** The day whose fitness age Trends shows: the period's last day, or [today] while it runs. */
    fun periodFitnessDate(range: DateRange, today: LocalDate): LocalDate =
        if (range.endInclusive.isAfter(today)) today else range.endInclusive
}
