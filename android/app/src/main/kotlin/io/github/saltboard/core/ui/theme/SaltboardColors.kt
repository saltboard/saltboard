// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import io.github.saltboard.core.metric.ActivityGroup

/**
 * Semantic colors that are NOT part of the Material ColorScheme (design.md 2.1):
 * trend colors, data-series colors and activity identity colors. They do not follow dynamic color.
 * Always pair them with an icon or a word, never color alone.
 *
 * Data series (`series*`): chart series always use these fixed tokens, never the dynamic
 * `secondary`/`tertiary` roles, so data never turns grey in dark mode or with a low-chroma wallpaper
 * (design.md §12). Steps is the brand teal and doubles as the chart accent
 * (today's / selected bar). Contrast and CVD checks: design.md 2.1.
 *
 * The values here are those of ColorStyle.Vivid and, in both styles, of the share image; those of
 * ColorStyle.Calm are in CalmColors.kt.
 */
@Immutable
data class SaltboardColors(
    val trendGood: Color,
    val trendNeutral: Color,
    val trendWarn: Color,
    val trendBad: Color,
    val seriesSteps: Color,
    val seriesIntensity: Color,
    val seriesBattery: Color,
    val activityRun: Color,
    val activityBike: Color,
    val activitySwim: Color,
    val activityWater: Color,
    val activityWalk: Color,
    val activityStrength: Color,
    val activityOther: Color,
    /**
     * The longest wave or run and the fastest lap: their number disc and their line on the map.
     * Amber, at least 3:1 on a card, and apart from every topic and sport for a colour-blind
     * person; the number on it takes [discInk]. The star and the word come with it.
     */
    val longest: Color,
) {
    fun forActivity(group: ActivityGroup): Color = when (group) {
        ActivityGroup.Run -> activityRun
        ActivityGroup.Bike -> activityBike
        ActivityGroup.Swim -> activitySwim
        ActivityGroup.WaterSports -> activityWater
        ActivityGroup.Walk -> activityWalk
        ActivityGroup.StrengthCardio -> activityStrength
        ActivityGroup.Other -> activityOther
    }
}

val SaltboardLightExtendedColors = SaltboardColors(
    trendGood = Color(0xFF1A6B3C),
    trendNeutral = Color(0xFF5A6461),
    trendWarn = Color(0xFF8A5000),
    trendBad = Color(0xFFB3261E),
    seriesSteps = Color(0xFF00806E),
    seriesIntensity = Color(0xFFA86400),
    seriesBattery = Color(0xFF1F6FD1),
    activityRun = Color(0xFFB35900),
    activityBike = Color(0xFF0061A4),
    activitySwim = Color(0xFF00739A),
    activityWater = Color(0xFF007A5E),
    activityWalk = Color(0xFF6750A4),
    activityStrength = Color(0xFFA03B7A),
    activityOther = Color(0xFF5A6461),
    longest = Color(0xFFC98000),
)

val SaltboardDarkExtendedColors = SaltboardColors(
    trendGood = Color(0xFF7DDB9B),
    trendNeutral = Color(0xFFBEC9C5),
    trendWarn = Color(0xFFFFB870),
    trendBad = Color(0xFFFFB4AB),
    seriesSteps = Color(0xFF2DE0C4),
    seriesIntensity = Color(0xFFFFB23E),
    seriesBattery = Color(0xFF7AA7FF),
    activityRun = Color(0xFFFFB067),
    activityBike = Color(0xFF9ECAFF),
    activitySwim = Color(0xFF7FD0F5),
    activityWater = Color(0xFF5FE0B4),
    activityWalk = Color(0xFFCFBCFF),
    activityStrength = Color(0xFFFFAEDA),
    activityOther = Color(0xFFBEC9C5),
    longest = Color(0xFFD08A00),
)

val LocalSaltboardColors = staticCompositionLocalOf { SaltboardLightExtendedColors }
