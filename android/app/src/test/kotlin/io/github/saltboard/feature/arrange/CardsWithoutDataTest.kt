// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.arrange

import io.github.saltboard.data.model.BodyBatteryV2
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.HeartRateV2
import io.github.saltboard.data.model.IntensityMinutesV2
import io.github.saltboard.data.model.StressV2
import io.github.saltboard.data.model.TodayCard
import io.github.saltboard.data.model.ValueStatsV2
import org.junit.Assert.assertEquals
import org.junit.Test

/** Which cards are said to have no data, from what is on the phone. Synthetic values. */
class CardsWithoutDataTest {
    private val simple = DailySummaryV2(
        includesWellnessData = true,
        intensityMinutes = IntensityMinutesV2(moderate = 10),
        heartRate = HeartRateV2(maxValue = 140, minValue = 50, restingValue = 55),
    )
    private val full = simple.copy(
        bodyBattery = BodyBatteryV2(maxValue = 80, minValue = 20),
        stress = StressV2(avgLevel = 25),
        pulseOx = ValueStatsV2(avgValue = 96.0),
    )
    private val night = DailySleep(sleepTimeSeconds = 25_000)

    @Test
    fun aWatchThatMeasuresEverythingMissesNothing() = assertEquals(
        emptySet<TodayCard>(),
        CardsWithoutData.of(listOf(simple, full), listOf(night)),
    )

    @Test
    fun aSimpleWatchMissesWhatItNeverSent() = assertEquals(
        setOf(TodayCard.BodyBattery, TodayCard.ChangeAndStress, TodayCard.Spo2),
        CardsWithoutData.of(listOf(simple, simple), listOf(night)),
    )

    @Test
    fun stressAloneFillsItsHalfOfTheCard() = assertEquals(
        setOf(TodayCard.BodyBattery, TodayCard.Spo2),
        CardsWithoutData.of(listOf(simple.copy(stress = StressV2(avgLevel = 0))), nights = null),
    )

    @Test
    fun aWatchThatIsNotWornAtNightHasNoSleep() = assertEquals(
        setOf(TodayCard.Sleep),
        CardsWithoutData.of(listOf(full), listOf(DailySleep())),
    )

    /** Nothing on the phone, an account without a day, a watch in a drawer. */
    @Test
    fun withoutAWornDayNothingIsSaid() {
        val unworn = DailySummaryV2(includesWellnessData = false)
        listOf(null, emptyList(), listOf(unworn)).forEach {
            assertEquals("$it", emptySet<TodayCard>(), CardsWithoutData.of(it, emptyList()))
        }
    }
}
