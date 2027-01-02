// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.metric.DayCalories
import io.github.saltboard.core.stats.TrendMath
import io.github.saltboard.core.ui.chart.DayPoint
import io.github.saltboard.core.ui.components.CARD_LIST_GAP
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.data.model.TodayArrangement
import io.github.saltboard.data.model.TodayCard
import java.time.LocalDateTime
import java.time.LocalTime

/*
 * Cards of the Today screen (docs/ux-home.md): each lives in its own file (TodayStepsCard.kt,
 * TodayPairs.kt, TodaySleepCard.kt, …) and only renders its model; TodayDayCards.kt puts them in
 * order. This file holds the skeleton of the page and the previews.
 */

/**
 * The page while nothing of the day has arrived (docs/ux-home.md section 7): the skeleton of every
 * shown card that is always there, as [arrangement] orders them and in its size, so nothing shifts
 * when the data arrives. Until the arrangement is read (null), only the two that never move.
 */
@Composable
internal fun TodaySkeleton(
    isToday: Boolean,
    arrangement: TodayArrangement?,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(CARD_LIST_GAP)) {
        StepsSkeleton()
        ActivitySkeleton()
        arrangement?.rows.orEmpty().forEach { row -> RowSkeleton(row, isToday) }
    }
}

@Composable
private fun RowSkeleton(row: List<TodayCard>, isToday: Boolean) {
    when (row.first()) {
        TodayCard.BodyBattery, TodayCard.Intensity -> EnergyAndIntensityRow(
            BodyBatteryModel(),
            IntensityModel(null, TrendMath.WHO_WEEKLY_INTENSITY_MINUTES, isWeekly = true),
            PairDay(isToday, LocalTime.NOON),
            MissingReason.NotSynced,
            onOpen = {},
            loading = setOf(DayTile.BodyBattery, DayTile.Intensity),
            cards = row,
        )

        TodayCard.Calories -> CaloriesSkeleton()

        TodayCard.Sleep -> SleepSkeleton()

        TodayCard.Vitals -> VitalsSkeleton()

        TodayCard.HeartRate -> HeartRateSkeleton(isToday)

        TodayCard.ChangeAndStress -> ChangeAndStressSkeleton(isToday)

        // Not on every day or device.
        TodayCard.Spo2, TodayCard.NewVo2Max -> Unit
    }
}

// ---------------------------------------------------------------- previews (made-up values)

private val PreviewBodyBattery = BodyBatteryModel(
    level = 55,
    levelAt = 14.2,
    high = 80,
    highAt = 6.1,
    low = 20,
    lowAt = 11.6,
    charged = 60,
    drained = 65,
    curve = listOf(
        DayPoint(0.0, 60.0),
        DayPoint(6.1, 80.0),
        DayPoint(11.6, 20.0),
        DayPoint(14.2, 55.0),
    ),
)

private val PreviewStress = StressTile(23, StressBand.Rest, 45.0, 30.0, 15.0, 5.0)

private val PreviewNight = SleepModel(
    score = 87,
    qualifier = "GOOD",
    sleepSeconds = 24_180,
    deepSeconds = 4_380,
    lightSeconds = 13_290,
    remSeconds = 6_510,
    awakeSeconds = 1_500,
    bedtime = LocalTime.of(22, 57),
    wake = LocalTime.of(6, 4),
)

private val PreviewSession = ActivityRowModel(
    id = 1,
    name = null,
    typeKey = "wakesurfing",
    group = ActivityGroup.WaterSports,
    start = LocalDateTime.of(2026, 1, 1, 12, 41),
    durationSeconds = 3_492.0,
    distanceMeters = 13_700.0,
    averageHr = 118,
    maxSpeedMps = 6.2,
)

private val PreviewActions = ActivityActions(open = {}, share = {}, openDay = {})

@Composable
private fun PreviewDay(dark: Boolean = false) {
    SaltboardTheme(darkTheme = dark, dynamicColor = false) {
        Column(
            Modifier.background(MaterialTheme.colorScheme.surface).padding(SaltboardSpacing.gutter),
            verticalArrangement = Arrangement.spacedBy(CARD_LIST_GAP),
        ) {
            StepsCard(StepsModel(4_026, 8_000, 3_100.0), onOpen = {})
            ActivityCard(listOf(PreviewSession, PreviewSession, PreviewSession), PreviewActions)
            EnergyAndIntensityRow(
                PreviewBodyBattery,
                IntensityModel(123, TrendMath.WHO_WEEKLY_INTENSITY_MINUTES, isWeekly = true),
                PairDay(isToday = true, now = LocalTime.of(15, 42)),
                MissingReason.NotSynced,
                onOpen = {},
            )
            CaloriesCard(DayCalories(1_337, 211, 1_126), onOpen = {})
            SleepCard(PreviewNight, onOpen = {}, insight = Insight(InsightRule.R4, 3))
            ChangeAndStressRow(
                BodyBatteryStressModel(PreviewBodyBattery, PreviewStress),
                isToday = true,
                onOpen = {},
            )
            Spo2Row(Spo2Model(96, 91), onOpen = {})
        }
    }
}

@Preview(name = "Today 411 dp", widthDp = 411)
@Composable
private fun DayPreview411() = PreviewDay()

@Preview(name = "Today 411 dp dark", widthDp = 411)
@Composable
private fun DayPreview411Dark() = PreviewDay(dark = true)

@Preview(name = "Today 360 dp", widthDp = 360)
@Composable
private fun DayPreview360() = PreviewDay()

@Preview(name = "Today 360 dp, font 2.0", widthDp = 360, fontScale = 2f)
@Composable
private fun DayPreview360Font20() = PreviewDay()
