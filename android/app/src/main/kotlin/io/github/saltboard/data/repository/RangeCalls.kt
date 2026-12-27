// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.model.BodyBatteryDay
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.HrvRange
import io.github.saltboard.data.model.HrvSummary
import io.github.saltboard.data.model.MaxMetDay
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.data.model.WeightRange
import io.github.saltboard.data.network.GarminApi
import java.time.LocalDate
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.builtins.ListSerializer
import okhttp3.ResponseBody
import retrofit2.Response

/**
 * One bucketed range request of [DefaultGarminRepository], which cuts the range into parts
 * ([DefaultGarminRepository.requestRanges]) and joins the answers.
 *
 * @param R one answer of Garmin.
 * @param T one row of it.
 * @property key the prefix of its cache keys (`<key>/<start>/<end>`).
 * @property body reads an answer.
 * @property rows the rows of an answer.
 * @property dateOf the day of a row (`YYYY-MM-DD`, a time after it is ignored); null when it names
 *   none.
 * @property request asks Garmin for the days from a start to an end.
 */
internal class RangeCall<R, T>(
    val key: String,
    val body: DeserializationStrategy<R>,
    val rows: (R) -> List<T>,
    val dateOf: (T) -> String?,
    val request: suspend GarminApi.(LocalDate, LocalDate) -> Response<ResponseBody>,
) {
    /**
     * Whether [row] belongs to [range]; parts are wider than the range asked for. A row without a
     * day does.
     */
    fun isIn(range: DateRange, row: T): Boolean {
        val day = dateOf(row)?.take(ISO_DAY_LENGTH) ?: return true
        return day in range.start.toString()..range.endInclusive.toString()
    }

    private companion object {
        const val ISO_DAY_LENGTH = 10
    }
}

/** The bucketed range requests, defined once: the repository asks them, [CacheCuts] prunes them. */
internal object RangeCalls {
    val summaries = RangeCall<List<DailySummaryV2>, DailySummaryV2>(
        key = "summary/range",
        body = ListSerializer(DailySummaryV2.serializer()),
        rows = { it },
        dateOf = { it.calendarDate },
        request = { start, end -> dailySummaries(start, end) },
    )

    /** Without the nights Garmin has no sleep for. */
    val sleep = RangeCall<List<DailySleep>, DailySleep>(
        key = "sleep/range",
        body = ListSerializer(DailySleep.serializer()),
        rows = { nights -> nights.filter { it.hasData } },
        dateOf = { it.calendarDate },
        request = { start, end -> sleepSummaries(start, end) },
    )
    val hrv = RangeCall<HrvRange, HrvSummary>(
        key = "hrv/range",
        body = HrvRange.serializer(),
        rows = { it.hrvSummaries.orEmpty() },
        dateOf = { it.calendarDate },
        request = { start, end -> hrvDaily(start, end) },
    )
    val bodyBattery = RangeCall<List<BodyBatteryDay>, BodyBatteryDay>(
        key = "bb/range",
        body = ListSerializer(BodyBatteryDay.serializer()),
        rows = { it },
        dateOf = { it.date },
        request = { start, end -> this.bodyBattery(start, end) },
    )
    val maxMet = RangeCall<List<MaxMetDay>, MaxMetDay>(
        key = "maxmet/range",
        body = ListSerializer(MaxMetDay.serializer()),
        rows = { it },
        dateOf = { (it.generic ?: it.cycling)?.calendarDate },
        request = { start, end -> this.maxMet(start, end) },
    )

    /** By the weigh-in's own day: `calendarDate`, else its local time ([WeightEntry.localDate]). */
    val weight = RangeCall<WeightRange, WeightEntry>(
        key = "weight/range",
        body = WeightRange.serializer(),
        rows = { it.entries() },
        dateOf = { it.localDate?.toString() },
        request = { start, end -> weightRange(start, end) },
    )

    /** Every call above: one left out here keeps its old cuts in the cache for good. */
    val all: List<RangeCall<*, *>> = listOf(summaries, sleep, hrv, bodyBattery, maxMet, weight)
}
