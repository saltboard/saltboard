// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.theme

import androidx.compose.ui.graphics.Color
import io.github.saltboard.core.metric.ActivityGroup

/*
 * The colour of each sport's rows on the activity list (android/docs/design.md §2.1): a pale tone
 * of the sport's own colour (SaltboardColors.forActivity), which fills the badge on it. Paler than
 * the topics' blocks, as a list can hold one sport from top to bottom. These are the values of
 * ColorStyle.Vivid; those of ColorStyle.Calm are in CalmColors.kt.
 */

internal val LightSportTones: Map<ActivityGroup, CardTone> = mapOf(
    ActivityGroup.Run to CardTone(Color(0xFFFFE9C6), Color(0xFF402800), Color(0xFF6A4F20)),
    ActivityGroup.Bike to CardTone(Color(0xFFD5E7FF), Color(0xFF002848), Color(0xFF2A5070)),
    ActivityGroup.Swim to CardTone(Color(0xFFCAEEFA), Color(0xFF00303F), Color(0xFF22566A)),
    ActivityGroup.WaterSports to
        CardTone(Color(0xFFC2F3E7), Color(0xFF00302A), Color(0xFF215A50)),
    ActivityGroup.Walk to CardTone(Color(0xFFE6DFFF), Color(0xFF241A50), Color(0xFF4B4378)),
    ActivityGroup.StrengthCardio to
        CardTone(Color(0xFFFFDFED), Color(0xFF451030), Color(0xFF70395A)),
    ActivityGroup.Other to CardTone(Color(0xFFE4E9E7), Color(0xFF1D2725), Color(0xFF47524F)),
)

internal val DarkSportTones: Map<ActivityGroup, CardTone> = mapOf(
    ActivityGroup.Run to CardTone(Color(0xFF4A2F0A), Color(0xFFFFE0B0), Color(0xFFD8B989)),
    ActivityGroup.Bike to CardTone(Color(0xFF0A3158), Color(0xFFD0E8FF), Color(0xFFA2C0DC)),
    ActivityGroup.Swim to CardTone(Color(0xFF073B4F), Color(0xFFC6ECFC), Color(0xFF98C4D6)),
    ActivityGroup.WaterSports to
        CardTone(Color(0xFF044438), Color(0xFFB8F8E4), Color(0xFF90CDBB)),
    ActivityGroup.Walk to CardTone(Color(0xFF352C5E), Color(0xFFE6DEFF), Color(0xFFBDB4DE)),
    ActivityGroup.StrengthCardio to
        CardTone(Color(0xFF4F2441), Color(0xFFFFDDEF), Color(0xFFDDB1CB)),
    ActivityGroup.Other to CardTone(Color(0xFF2C3836), Color(0xFFE2EAE7), Color(0xFFB4C0BC)),
)

/*
 * The strong card of an activity's own screen (android/docs/design.md §2.1): the sport's hue at the
 * strength of the hero of Today, one per screen. Its badge takes the text colour.
 */

internal val LightSportHeroes: Map<ActivityGroup, CardTone> = mapOf(
    ActivityGroup.Run to CardTone(Color(0xFFFFBC70), Color(0xFF402800), Color(0xFF5C3B0C)),
    ActivityGroup.Bike to CardTone(Color(0xFF94C8FF), Color(0xFF002848), Color(0xFF16406A)),
    ActivityGroup.Swim to CardTone(Color(0xFF7DD6F4), Color(0xFF00303F), Color(0xFF0E4658)),
    ActivityGroup.WaterSports to CardTone(Color(0xFF5CDCC0), Color(0xFF00302A), Color(0xFF0C483E)),
    ActivityGroup.Walk to CardTone(Color(0xFFC6B6FF), Color(0xFF241A50), Color(0xFF413772)),
    ActivityGroup.StrengthCardio to
        CardTone(Color(0xFFFFACD4), Color(0xFF451030), Color(0xFF672C50)),
    ActivityGroup.Other to CardTone(Color(0xFFBECBC7), Color(0xFF1D2725), Color(0xFF3B4643)),
)

internal val DarkSportHeroes: Map<ActivityGroup, CardTone> = mapOf(
    ActivityGroup.Run to CardTone(Color(0xFFF2A650), Color(0xFF301C00), Color(0xFF4C300A)),
    ActivityGroup.Bike to CardTone(Color(0xFF82BAF6), Color(0xFF001E38), Color(0xFF0E3456)),
    ActivityGroup.Swim to CardTone(Color(0xFF68C6E8), Color(0xFF002430), Color(0xFF0A3A4A)),
    ActivityGroup.WaterSports to CardTone(Color(0xFF4CCBB0), Color(0xFF002620), Color(0xFF093E35)),
    ActivityGroup.Walk to CardTone(Color(0xFFB6A4F6), Color(0xFF1A113F), Color(0xFF352B62)),
    ActivityGroup.StrengthCardio to
        CardTone(Color(0xFFF09AC6), Color(0xFF360A25), Color(0xFF562242)),
    ActivityGroup.Other to CardTone(Color(0xFFADBBB7), Color(0xFF141C1A), Color(0xFF303A37)),
)
