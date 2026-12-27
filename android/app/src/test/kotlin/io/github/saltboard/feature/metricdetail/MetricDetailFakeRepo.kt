// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import io.github.saltboard.core.metric.SleepCoach
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.json.GarminJson
import io.github.saltboard.data.model.BodyBatteryDay
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.DailySummary
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.FitnessAge
import io.github.saltboard.data.model.HeartRateDay
import io.github.saltboard.data.model.HrvDay
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.testing.FakeGarminRepository
import io.github.saltboard.testing.missIfCacheOnly
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.serialization.DeserializationStrategy

/**
 * Answers the Day calls with the models set here; history is empty unless told to fail
 * ([MetricDetailViewModelTest], [MetricDetailHistoryTest]).
 */
internal class MetricDetailFakeRepo(val fake: FakeGarminRepository = FakeGarminRepository()) :
    GarminRepository by fake {
    var heartRateDay: HeartRateDay? = null
    var hrvDay: HrvDay? = null
    var bodyBatteryDay: BodyBatteryDay? = null
    var summary: DailySummary? = null
    var night: DailySleep? = null
    var dayError: GarminException? = null
    var historyError: GarminException? = null

    /** The history of days that all lie before this one cannot be loaded. */
    var historyStart: LocalDate? = null
    var dayCalls = 0
    val historyCalls = mutableListOf<DateRange>()
    val fitnessAgeCalls = mutableListOf<LocalDate>()

    /** The fitness-age call with this 1-based number fails with a 429. */
    var rateLimitedCall: Int? = null

    /** Weigh-in search blocks wait for this gate (the Weight hero's backwards search). */
    var blockGate: CompletableDeferred<Unit>? = null

    override suspend fun weighInBlock(block: DateRange, refresh: Boolean): List<WeightEntry> {
        blockGate?.await()
        return fake.weighInBlock(block, refresh)
    }

    /** Day calls wait for this gate (a Day request in flight). */
    var dayGate: CompletableDeferred<Unit>? = null

    private suspend fun <T> day(value: T): T {
        missIfCacheOnly()
        dayCalls++
        dayGate?.await()
        dayError?.let { throw it }
        return value
    }

    override suspend fun heartRate(date: LocalDate, refresh: Boolean) = day(heartRateDay)

    override suspend fun hrv(date: LocalDate, refresh: Boolean) = day(hrvDay)

    override suspend fun bodyBattery(range: DateRange, refresh: Boolean) =
        day(listOfNotNull(bodyBatteryDay))

    override suspend fun dailySummary(date: LocalDate, refresh: Boolean) = day(summary)

    override suspend fun sleep(date: LocalDate, refresh: Boolean) = day(night)

    override suspend fun dailySummaries(range: DateRange, refresh: Boolean): List<DailySummaryV2> {
        missIfCacheOnly()
        historyCalls += range
        historyError?.let { throw it }
        if (historyStart?.isAfter(range.endInclusive) == true) {
            throw GarminException.Network(IOException("offline"))
        }
        return listOf(
            decode(DailySummaryV2.serializer(), """{"calendarDate":"${range.endInclusive}"}"""),
        )
    }

    override suspend fun fitnessAge(date: LocalDate, refresh: Boolean): FitnessAge? {
        missIfCacheOnly()
        fitnessAgeCalls += date
        if (fitnessAgeCalls.size == rateLimitedCall) throw GarminException.RateLimited(30)
        return FitnessAge(
            fitnessAge = 40.0 - fitnessAgeCalls.size / 10.0,
            chronologicalAge = 45,
        )
    }
}

/** What the Day card draws; null while it has no value. */
internal val MetricDetailUiState.dayChart: DayChart? get() = day?.valueOrNull?.chart
internal val MetricDetailUiState.sleepCoach: SleepCoach? get() = day?.valueOrNull?.coach

/** Epoch millis of an ISO [instant]. */
internal fun ms(instant: String): Long = Instant.parse(instant).toEpochMilli()

/** [json] decoded as Garmin's answers are. */
internal fun <T> decode(deserializer: DeserializationStrategy<T>, json: String): T =
    GarminJson.decodeFromString(deserializer, json)
