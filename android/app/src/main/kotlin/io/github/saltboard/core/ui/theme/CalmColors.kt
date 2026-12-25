// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.ui.components.SaltboardShape
import io.github.saltboard.data.model.ColorStyle

/*
 * The colours of [ColorStyle.Calm] (android/docs/design.md §2.1), all in this file. In the light
 * theme the large areas have less saturation than in [ColorStyle.Vivid]; in the dark theme the
 * strong cards are deep surfaces with light text, because brightness counts there more than
 * saturation. The lightness steps between the badges keep every two topics and every two sports
 * apart for a colour-blind person, too. TopicColorsTest holds the limits.
 */

private val CalmLightSportTones: Map<ActivityGroup, CardTone> = mapOf(
    ActivityGroup.Run to CardTone(Color(0xFFF4E4CA), Color(0xFF402800), Color(0xFF6A4F20)),
    ActivityGroup.Bike to CardTone(Color(0xFFDAE8FA), Color(0xFF002848), Color(0xFF2A5070)),
    ActivityGroup.Swim to CardTone(Color(0xFFD1ECF5), Color(0xFF00303F), Color(0xFF22566A)),
    ActivityGroup.WaterSports to CardTone(Color(0xFFCBEFE6), Color(0xFF00302A), Color(0xFF215A50)),
    ActivityGroup.Walk to CardTone(Color(0xFFE7E2FA), Color(0xFF241A50), Color(0xFF4B4378)),
    ActivityGroup.StrengthCardio to
        CardTone(Color(0xFFF7DFE9), Color(0xFF451030), Color(0xFF70395A)),
    ActivityGroup.Other to CardTone(Color(0xFFE2E7E5), Color(0xFF1D2725), Color(0xFF47524F)),
)

private val CalmLightSportHeroes: Map<ActivityGroup, CardTone> = mapOf(
    ActivityGroup.Run to CardTone(Color(0xFFF4CA9E), Color(0xFF402800), Color(0xFF5C3B0C)),
    ActivityGroup.Bike to CardTone(Color(0xFFB6D6F9), Color(0xFF002848), Color(0xFF16406A)),
    ActivityGroup.Swim to CardTone(Color(0xFFA8DCEF), Color(0xFF00303F), Color(0xFF0E4658)),
    ActivityGroup.WaterSports to CardTone(Color(0xFF9DE3D1), Color(0xFF00302A), Color(0xFF0C483E)),
    ActivityGroup.Walk to CardTone(Color(0xFFD4CBF9), Color(0xFF241A50), Color(0xFF413772)),
    ActivityGroup.StrengthCardio to
        CardTone(Color(0xFFF6C1D9), Color(0xFF451030), Color(0xFF672C50)),
    ActivityGroup.Other to CardTone(Color(0xFFC9D6D2), Color(0xFF1D2725), Color(0xFF3B4643)),
)

private val CalmLightNeutral = CardTone(Color(0xFFFCFCFB), Color(0xFF182028), Color(0xFF485058))

private val CalmLightTopicColors = SaltboardTopicColors(
    neutral = CalmLightNeutral,
    inner = CalmLightNeutral.copy(container = Color(0xFFEDF0F2)),
    hero = CardTone(Color(0xFFF9D395), Color(0xFF402800), Color(0xFF5D3F0B)),
    fitnessHero = CardTone(Color(0xFFBFE3B3), Color(0xFF082808), Color(0xFF1F451B)),
    data = DataTones(
        sleepDeep = Color(0xFF221B68),
        sleepLight = Color(0xFF7967CA),
        sleepRem = Color(0xFF4B3CA2),
        sleepAwake = Color(0xFFA05D24),
        stressRest = Color(0xFF638EBC),
        caloriesResting = Color(0xFFAD8250),
        heroBar = Color(0xFF95521F),
        onHeroBar = Color(0xFFFFFFFF),
        heroDay = Color(0xFF402800),
        onHeroDay = Color(0xFFF9D395),
        heroTrackStrength = 0.24f,
    ),
    topics = mapOf(
        Topic.Activity to lightTopic(
            CardTone(Color(0xFFF3DEB8), Color(0xFF402800), Color(0xFF6A4F20)),
            accent = Color(0xFF9D5E2B),
            SaltboardShape.Sunny,
        ),
        Topic.Sleep to lightTopic(
            CardTone(Color(0xFFDED6F4), Color(0xFF201850), Color(0xFF484076)),
            accent = Color(0xFF6D60BE),
            SaltboardShape.Circle,
        ),
        Topic.Heart to lightTopic(
            CalmLightNeutral,
            accent = Color(0xFF9A2D26),
            SaltboardShape.Cookie4,
        ),
        Topic.Energy to lightTopic(
            CardTone(Color(0xFFCAE2F5), Color(0xFF002848), Color(0xFF2A5070)),
            accent = Color(0xFF16549E),
            SaltboardShape.Pill,
        ),
        Topic.Fitness to lightTopic(
            CardTone(Color(0xFFD4EACB), Color(0xFF103010), Color(0xFF385A35)),
            accent = Color(0xFF205620),
            SaltboardShape.Arch,
        ),
        Topic.Body to lightTopic(
            CardTone(Color(0xFFE6DFD1), Color(0xFF302820), Color(0xFF585047)),
            accent = Color(0xFF73604D),
            SaltboardShape.Square,
        ),
        Topic.Water to lightTopic(
            CardTone(Color(0xFFC2EAE0), Color(0xFF003030), Color(0xFF235A57)),
            accent = Color(0xFF2B736C),
            SaltboardShape.Cookie9,
        ),
    ),
    sports = CalmLightSportTones,
    sportHeroes = CalmLightSportHeroes,
)

private val CalmLightExtendedColors = SaltboardLightExtendedColors.copy(
    seriesSteps = Color(0xFF297E6E),
    seriesIntensity = Color(0xFFA16827),
    seriesBattery = Color(0xFF3271C3),
    activityRun = Color(0xFFA7602C),
    activityBike = Color(0xFF02406E),
    activitySwim = Color(0xFF357999),
    activityWater = Color(0xFF17654F),
    activityWalk = Color(0xFF604F91),
    activityStrength = Color(0xFF8C3D6D),
    activityOther = Color(0xFF6C7472),
    longest = Color(0xFFC97C0A),
)

private val CalmDarkSportTones: Map<ActivityGroup, CardTone> = mapOf(
    ActivityGroup.Run to CardTone(Color(0xFF44311B), Color(0xFFFFE0B0), Color(0xFFD8B989)),
    ActivityGroup.Bike to CardTone(Color(0xFF19324C), Color(0xFFD0E8FF), Color(0xFFA2C0DC)),
    ActivityGroup.Swim to CardTone(Color(0xFF1C3A48), Color(0xFFC6ECFC), Color(0xFF98C4D6)),
    ActivityGroup.WaterSports to CardTone(Color(0xFF1E4138), Color(0xFFB8F8E4), Color(0xFF90CDBB)),
    ActivityGroup.Walk to CardTone(Color(0xFF353052), Color(0xFFE6DEFF), Color(0xFFBDB4DE)),
    ActivityGroup.StrengthCardio to
        CardTone(Color(0xFF482A3E), Color(0xFFFFDDEF), Color(0xFFDDB1CB)),
    ActivityGroup.Other to CardTone(Color(0xFF2F3736), Color(0xFFE2EAE7), Color(0xFFB4C0BC)),
)

private val CalmDarkSportHeroes: Map<ActivityGroup, CardTone> = mapOf(
    ActivityGroup.Run to CardTone(Color(0xFF673722), Color(0xFFFBE8DD), Color(0xFFDDBFAE)),
    ActivityGroup.Bike to CardTone(Color(0xFF22466B), Color(0xFFDDEDFF), Color(0xFFB5CAE1)),
    ActivityGroup.Swim to CardTone(Color(0xFF1B4C5D), Color(0xFFDAF2FB), Color(0xFFACCEDB)),
    ActivityGroup.WaterSports to CardTone(Color(0xFF0B4F42), Color(0xFFDCF5ED), Color(0xFFADD0C6)),
    ActivityGroup.Walk to CardTone(Color(0xFF463B70), Color(0xFFEBE8FF), Color(0xFFC8C3E0)),
    ActivityGroup.StrengthCardio to
        CardTone(Color(0xFF60354B), Color(0xFFFCE6F0), Color(0xFFDCBDCC)),
    ActivityGroup.Other to CardTone(Color(0xFF3A4745), Color(0xFFE8EFEC), Color(0xFFB8C4C0)),
)

private val CalmDarkNeutral = CardTone(Color(0xFF1A2630), Color(0xFFE8F0F0), Color(0xFFB8C4C8))

private val CalmDarkTopicColors = SaltboardTopicColors(
    neutral = CalmDarkNeutral,
    inner = CalmDarkNeutral.copy(container = Color(0xFF263541)),
    hero = CardTone(Color(0xFF67390F), Color(0xFFFFEAD0), Color(0xFFE3C4A0)),
    fitnessHero = CardTone(Color(0xFF1E4B35), Color(0xFFE0F5E6), Color(0xFFB3D3BE)),
    data = DataTones(
        sleepDeep = Color(0xFFC5BFE8),
        sleepLight = Color(0xFF7F75B9),
        sleepRem = Color(0xFF9E94D8),
        sleepAwake = Color(0xFFE5AD66),
        stressRest = Color(0xFF6383AA),
        caloriesResting = Color(0xFF9C7843),
        heroBar = Color(0xFFE8AA59),
        onHeroBar = Color(0xFF301C00),
        heroDay = Color(0xFFE8AA59),
        onHeroDay = Color(0xFF301C00),
        heroTrackStrength = 0.15f,
    ),
    topics = mapOf(
        Topic.Activity to darkTopic(
            CardTone(Color(0xFF48331F), Color(0xFFFFE0B0), Color(0xFFD8B989)),
            accent = Color(0xFFE8AA59),
            SaltboardShape.Sunny,
        ),
        Topic.Sleep to darkTopic(
            CardTone(Color(0xFF302C52), Color(0xFFE0D8FF), Color(0xFFB9B1DC)),
            accent = Color(0xFF978CD5),
            SaltboardShape.Circle,
        ),
        Topic.Heart to darkTopic(
            CalmDarkNeutral,
            accent = Color(0xFFE0887B),
            SaltboardShape.Cookie4,
        ),
        Topic.Energy to darkTopic(
            CardTone(Color(0xFF17324F), Color(0xFFD0E8FF), Color(0xFFA2C0DC)),
            accent = Color(0xFF86B9F9),
            SaltboardShape.Pill,
        ),
        Topic.Fitness to darkTopic(
            CardTone(Color(0xFF253D2B), Color(0xFFD0F8C8), Color(0xFFA8D0A1)),
            accent = Color(0xFF93D887),
            SaltboardShape.Arch,
        ),
        Topic.Body to darkTopic(
            CardTone(Color(0xFF3E3833), Color(0xFFF0E8D8), Color(0xFFC9C1B3)),
            accent = Color(0xFFD0B79E),
            SaltboardShape.Square,
        ),
        Topic.Water to darkTopic(
            CardTone(Color(0xFF1B3D3D), Color(0xFFB8F8F0), Color(0xFF90D0C9)),
            accent = Color(0xFF69D3C6),
            SaltboardShape.Cookie9,
        ),
    ),
    sports = CalmDarkSportTones,
    sportHeroes = CalmDarkSportHeroes,
)

private val CalmDarkExtendedColors = SaltboardDarkExtendedColors.copy(
    seriesSteps = Color(0xFF67CFBA),
    seriesIntensity = Color(0xFFE5AF66),
    seriesBattery = Color(0xFF7F9FDE),
    activityRun = Color(0xFFE1A36B),
    activityBike = Color(0xFFBCDAFF),
    activitySwim = Color(0xFF619EBA),
    activityWater = Color(0xFF69C8A5),
    activityWalk = Color(0xFFBCAEE2),
    activityStrength = Color(0xFFF4B3D6),
    activityOther = Color(0xFF909895),
    longest = Color(0xFFDB7C00),
)

/** One page colour, a step darker than the cards. */
private val CalmLightPage = Color(0xFFF0F3F2)

/**
 * Fills the selected tab, buttons and switches, so it is no more saturated than what stands around
 * them: the hue of Vivid's, and dark enough for white to reach 7:1 on it.
 */
private val CalmLightPrimary = Color(0xFF305C55)

private val CalmLightScheme: ColorScheme = SaltboardLightColors.copy(
    primary = CalmLightPrimary,
    surfaceTint = CalmLightPrimary,
    // Reaches 3:1 on the floating tab bar, which is as much darker as the page.
    outline = Color(0xFF6C7574),
    background = CalmLightPage,
    surface = CalmLightPage,
    surfaceBright = CalmLightPage,
    // As much darker as the page, so quiet buttons, chips and the selected tab keep their step.
    secondaryContainer = Color(0xFFC5E1DB),
    surfaceVariant = Color(0xFFD3DEDA),
    outlineVariant = Color(0xFFB7C2BE),
    surfaceDim = Color(0xFFD0D4D3),
    surfaceContainerLow = Color(0xFFEAEDEC),
    surfaceContainer = Color(0xFFE4E9E8),
    surfaceContainerHigh = Color(0xFFDEE3E2),
    surfaceContainerHighest = Color(0xFFD9DCDB),
)

/** As quiet as in the light theme, and light enough to be text on every surface (4.5:1). */
private val CalmDarkPrimary = Color(0xFF8EBEB6)

private val CalmDarkScheme: ColorScheme = SaltboardDarkColors.copy(
    primary = CalmDarkPrimary,
    onPrimary = Color(0xFF00201C),
    surfaceTint = CalmDarkPrimary,
)

/**
 * The wallpaper's scheme with quiet buttons: they take its secondary pair, which is made from the
 * same wallpaper in the same tones with less saturation, so every contrast stays. The tint stands
 * for the primary colour in M3 and goes with it. The other roles are quiet already (page,
 * containers) or too small and brief to tire the eye (the action of a snackbar, a loading circle).
 */
private fun quietButtons(wallpaper: ColorScheme): ColorScheme = wallpaper.copy(
    primary = wallpaper.secondary,
    onPrimary = wallpaper.onSecondary,
    surfaceTint = wallpaper.secondary,
)

internal val CalmLight = LookColors(
    CalmLightTopicColors,
    CalmLightExtendedColors,
    CalmLightScheme,
    ofWallpaper = ::quietButtons,
)

internal val CalmDark = LookColors(
    CalmDarkTopicColors,
    CalmDarkExtendedColors,
    CalmDarkScheme,
    ofWallpaper = ::quietButtons,
)
