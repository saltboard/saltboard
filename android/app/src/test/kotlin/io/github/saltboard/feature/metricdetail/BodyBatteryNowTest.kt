// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.model.DailySummary
import io.github.saltboard.data.repository.CacheOnlyRequest
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.Part
import io.github.saltboard.feature.me.AllMetricsViewModel
import io.github.saltboard.feature.me.FixedDepth
import io.github.saltboard.feature.today.TodayModelBuilder
import io.github.saltboard.feature.today.TodayParts
import io.github.saltboard.feature.today.bodyBattery
import io.github.saltboard.qa.QaClock
import io.github.saltboard.qa.QaDataSet
import io.github.saltboard.qa.QaState
import io.github.saltboard.qa.SyntheticAccount
import io.github.saltboard.qa.SyntheticGarminRepository
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Test

/**
 * "55 now" on Today opens a detail that says 55, and the list of all metrics says it too: the three
 * read one cached summary, and the detail asks Garmin for nothing more (#345).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class BodyBatteryNowTest {
    private val dispatcher = StandardTestDispatcher()
    private val account = SyntheticAccount(QaDataSet.TypicalDay, QaClock.Test)
    private val today = account.today

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    /** The synthetic account; remembers the days whose summary was asked of Garmin. */
    private class Repository(private val phone: GarminRepository) : GarminRepository by phone {
        val asked = mutableListOf<LocalDate>()

        override suspend fun dailySummary(date: LocalDate, refresh: Boolean): DailySummary? {
            if (currentCoroutineContext()[CacheOnlyRequest] == null) asked += date
            return phone.dailySummary(date, refresh)
        }
    }

    @Test
    fun todayTheListAndTheDetailNameTheSameLevel() = runTest(dispatcher) {
        val repository = Repository(SyntheticGarminRepository(account, QaState.Loaded))
        val detail = MetricDetailViewModel(
            DetailMetric.BodyBattery,
            today,
            DetailRange.D30,
            repository,
            clock = QaClock.Test,
        )
        val list = AllMetricsViewModel(repository, FixedDepth(), QaClock.Test, dispatcher)
        list.onVisible()
        advanceUntilIdle()
        val hero = detail.state.value.batteryHero()

        val shown = TodayModelBuilder.bodyBattery(
            TodayParts(
                today,
                summary = Part.Loaded(account.dailySummary(today)),
                bodyBattery = Part.Loaded(account.bodyBattery(DateRange.day(today)).single()),
            ),
            QaClock.Test.zone,
            QaClock.Test.nowMillis(),
        )
        assertEquals(shown.level, hero.value)
        assertEquals(shown.levelAt!!, hero.atHours!!, 0.0)
        assertEquals(shown.high to shown.low, hero.high to hero.low)
        val reading = list.state.value.readings.getValue(DetailMetric.BodyBattery)
        assertEquals(shown.level!!.toDouble(), reading.value, 0.0)
        assertNotEquals("the highest is another number", shown.high, shown.level)

        detail.refresh()
        detail.onVisible()
        advanceUntilIdle()
        assertEquals("no request for it", emptyList<LocalDate>(), repository.asked)

        detail.previousDay()
        advanceUntilIdle()
        val yesterday = today.minusDays(1)
        assertEquals(
            account.bodyBatteryHigh(yesterday),
            detail.state.value.batteryHero().value,
        )
    }
}
