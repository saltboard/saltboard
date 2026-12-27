// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.metric.BodyBatteryLevel
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.time.localTime
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalAppClock
import io.github.saltboard.core.ui.bodyBatteryTime
import io.github.saltboard.core.ui.formatValue
import io.github.saltboard.core.ui.spokenBodyBatteryRange
import io.github.saltboard.core.ui.spokenParts
import io.github.saltboard.core.ui.titleRes
import java.time.LocalDate

/** The Body Battery of [date], the running day, as Today shows it ([DayCardLoader.batteryNow]). */
data class BatteryNow(
    val date: LocalDate,
    val level: BodyBatteryLevel,
    val high: Int?,
    val low: Int?,
)

/**
 * What the Body Battery hero says about one day (docs/ux-metric-detail.md "Body Battery").
 *
 * @property value the large number: the present level while the day runs ([isRunning]), the highest
 *   one of a day that is over. Null when it is not known.
 * @property atHours when the present level was measured, in local hours since midnight; null when
 *   that is not known.
 */
internal data class BatteryHero(
    val value: Int?,
    val atHours: Double?,
    val high: Int?,
    val low: Int?,
    val isRunning: Boolean,
) {
    /** The highest and the lowest value stand under a value, never alone. */
    val hasRange: Boolean get() = value != null && high != null && low != null
}

/**
 * The hero of the shown day. A tap on "55 now" must open 55, so a running day has the level of the
 * cached summary Today reads; without one, that of the history, which has no time.
 */
internal fun MetricDetailUiState.batteryHero(): BatteryHero {
    val high = history.primary[date]?.toInt()
    val low = history.secondary[date]?.toInt()
    if (!isToday) return BatteryHero(high, atHours = null, high, low, isRunning = false)
    val now = batteryNow?.takeIf { it.date == date }
        ?: return BatteryHero(history.latest[date]?.toInt(), null, high, low, isRunning = true)
    return BatteryHero(
        value = now.level.level,
        atHours = now.level.atHours,
        high = now.high ?: high,
        low = now.low ?: low,
        isRunning = true,
    )
}

/**
 * How the value of [hero] stands to the usual. Only a day that is over is compared: the usual is a
 * mean of daily highs, and says nothing about the level of a moment.
 */
internal fun MetricDetailUiState.batteryUsual(hero: BatteryHero): Usual? =
    hero.value?.takeUnless { hero.isRunning }?.let { usual(it.toDouble()) }

/** The large number of the day and, under it, the day's highest and lowest value. */
@Composable
internal fun BodyBatteryHero(state: MetricDetailUiState) {
    val hero = state.batteryHero()
    val value = hero.value?.toDouble()
    val gap = state.heroGap(value)?.let { heroGapText(it) }
    val time = if (value != null && hero.isRunning) {
        bodyBatteryTime(hero.atHours, isToday = true, LocalAppClock.current.localTime())
    } else {
        null
    }
    val usual = state.batteryUsual(hero)?.let { usualLine(DetailMetric.BodyBattery, it) }
    val number = value?.let { formatValue(DetailMetric.BodyBattery, it) }
    val spoken = spokenParts(
        stringResource(DetailMetric.BodyBattery.titleRes()),
        number ?: gap ?: stringResource(R.string.metric_loading_value),
        time,
        if (hero.hasRange) spokenBodyBatteryRange(hero.high, hero.low) else null,
        usual?.spoken,
    )
    DetailHero(spoken) {
        HeroValue(number, time)
        if (hero.hasRange) {
            HeroNote(
                stringResource(
                    R.string.today_bb_high_low,
                    Format.integer(hero.high),
                    Format.integer(hero.low),
                ),
            )
        }
        when {
            gap != null -> HeroNote(gap)
            usual != null -> HeroUsual(usual)
        }
    }
}
