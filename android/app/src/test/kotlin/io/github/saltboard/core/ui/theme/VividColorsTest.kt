// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.data.model.ColorStyle
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Every value of [ColorStyle.Vivid]: who chose it keeps these colours whatever happens to
 * [ColorStyle.Calm]. A change here is a decision about Vivid, never a side effect.
 */
class VividColorsTest {
    @Test
    fun lightVividIsPinned() = assertEquals(
        """
            neutral FFFFFF 182028 485058
            inner EEF1F4 182028 485058
            hero FFC048 402800 5D3F0B
            fitnessHero 88D878 082808 1F451B
            Activity FFD890 402800 6A4F20 A85800
            Sleep D8D0FF 201850 484076 6048C0
            Heart FFFFFF 182028 485058 C03028
            Energy C0E0FF 002848 2A5070 0060C0
            Fitness C8F0B8 103010 385A35 287028
            Body E8E0D0 302820 585047 786048
            Water A0F0E0 003030 235A57 007870
            row Run FFE9C6 402800 6A4F20
            row Bike D5E7FF 002848 2A5070
            row Swim CAEEFA 00303F 22566A
            row WaterSports C2F3E7 00302A 215A50
            row Walk E6DFFF 241A50 4B4378
            row StrengthCardio FFDFED 451030 70395A
            row Other E4E9E7 1D2725 47524F
            hero Run FFBC70 402800 5C3B0C
            hero Bike 94C8FF 002848 16406A
            hero Swim 7DD6F4 00303F 0E4658
            hero WaterSports 5CDCC0 00302A 0C483E
            hero Walk C6B6FF 241A50 413772
            hero StrengthCardio FFACD4 451030 672C50
            hero Other BECBC7 1D2725 3B4643
            data 2C1C88 7A62D8 4C34B0 A85800 5C94D0 C08747 5EA050 A05000 FFFFFF
            heroDay 402800 FFC048 0.24
            trend 1A6B3C 5A6461 8A5000 B3261E
            series 00806E 1F6FD1
            badges B35900 0061A4 00739A 007A5E 6750A4 A03B7A 5A6461
            longest C98000
            primary 006B5F FFFFFF 74F8E5 00201C 53DBC9 006B5F
            secondary 4A635F FFFFFF CCE8E2 05201C
            tertiary 456179 FFFFFF CCE5FF 001E31
            error BA1A1A FFFFFF FFDAD6 410002
            page F7FAF9 F7FAF9 F7FAF9 D7DBDA
            on page 171D1C 171D1C 3F4947
            containers FFFFFF F1F4F3 EBF0EF E5EAE9 E0E3E2 DAE5E1
            lines 6F7977 BEC9C5
            inverse 2B3231 ECF2F0
        """.trimIndent(),
        described(dark = false),
    )

    @Test
    fun darkVividIsPinned() = assertEquals(
        """
            neutral 1A2630 E8F0F0 B8C4C8
            inner 263541 E8F0F0 B8C4C8
            hero F0A838 301C00 4D3108
            fitnessHero 7CCB6C 062006 1B3E16
            Activity 503000 FFE0B0 D8B989 FFB040
            Sleep 302860 E0D8FF B9B1DC B0A0FF
            Heart 1A2630 E8F0F0 B8C4C8 FF9080
            Energy 003060 D0E8FF A2C0DC 70B0FF
            Fitness 184018 D0F8C8 A8D0A1 80D870
            Body 403830 F0E8D8 C9C1B3 D8B898
            Water 004040 B8F8F0 90D0C9 40D8C8
            row Run 4A2F0A FFE0B0 D8B989
            row Bike 0A3158 D0E8FF A2C0DC
            row Swim 073B4F C6ECFC 98C4D6
            row WaterSports 044438 B8F8E4 90CDBB
            row Walk 352C5E E6DEFF BDB4DE
            row StrengthCardio 4F2441 FFDDEF DDB1CB
            row Other 2C3836 E2EAE7 B4C0BC
            hero Run F2A650 301C00 4C300A
            hero Bike 82BAF6 001E38 0E3456
            hero Swim 68C6E8 002430 0A3A4A
            hero WaterSports 4CCBB0 002620 093E35
            hero Walk B6A4F6 1A113F 352B62
            hero StrengthCardio F09AC6 360A25 562242
            hero Other ADBBB7 141C1A 303A37
            data CFC6FF 8878D8 A898F8 FFB040 5E8CC4 987239 478C40 7A3E00 FFFFFF
            heroDay 301C00 F0A838 0.24
            trend 7DDB9B BEC9C5 FFB870 FFB4AB
            series 2DE0C4 7AA7FF
            badges FFB067 9ECAFF 7FD0F5 5FE0B4 CFBCFF FFAEDA BEC9C5
            longest D08A00
            primary 53DBC9 003731 00574D 74F8E5 006B5F 53DBC9
            secondary B1CCC6 1C3531 334B47 CCE8E2
            tertiary ADCAE6 153349 2D4961 CCE5FF
            error FFB4AB 690005 93000A FFDAD6
            page 0E1413 0E1413 353F3E 0E1413
            on page DEE4E2 DEE4E2 BEC9C5
            containers 090E0E 1A2322 212B2A 2B3534 353F3E 3F4947
            lines 899390 3F4947
            inverse DEE4E2 2B3231
        """.trimIndent(),
        described(dark = true),
    )

    /** One line per token: the card, its text and its quieter text, then a topic's accent. */
    private fun described(dark: Boolean): String {
        val (topics, extended, scheme) = LookColors.of(ColorStyle.Vivid, dark)
        val lines = mutableListOf(
            "neutral ${topics.neutral.hex()}",
            "inner ${topics.inner.hex()}",
            "hero ${topics.hero.hex()}",
            "fitnessHero ${topics.fitnessHero.hex()}",
        )
        Topic.entries.mapTo(lines) {
            "$it ${topics.of(it).block.hex()} ${topics.of(it).accent.hex()}"
        }
        ActivityGroup.entries.mapTo(lines) { "row $it ${topics.of(it).hex()}" }
        ActivityGroup.entries.mapTo(lines) { "hero $it ${topics.heroOf(it).hex()}" }
        topics.data.run {
            val stages = listOf(sleepDeep, sleepLight, sleepRem, sleepAwake)
            val rest = listOf(stressRest, caloriesResting, intensityModerate)
            lines += "data " + (stages + rest + heroBar + onHeroBar).hex()
            lines += "heroDay ${listOf(heroDay, onHeroDay).hex()} $heroTrackStrength"
        }
        extended.run {
            lines += "trend " + listOf(trendGood, trendNeutral, trendWarn, trendBad).hex()
            lines += "series " + listOf(seriesSteps, seriesBattery).hex()
            lines += "badges " + ActivityGroup.entries.map { forActivity(it) }.hex()
            lines += "longest ${longest.hex()}"
        }
        scheme.run {
            lines += "primary " + listOf(
                primary,
                onPrimary,
                primaryContainer,
                onPrimaryContainer,
                inversePrimary,
                surfaceTint,
            ).hex()
            lines += "secondary " +
                listOf(secondary, onSecondary, secondaryContainer, onSecondaryContainer).hex()
            lines += "tertiary " +
                listOf(tertiary, onTertiary, tertiaryContainer, onTertiaryContainer).hex()
            lines += "error " + listOf(error, onError, errorContainer, onErrorContainer).hex()
            lines += "page " + listOf(background, surface, surfaceBright, surfaceDim).hex()
            lines += "on page " + listOf(onBackground, onSurface, onSurfaceVariant).hex()
            lines += "containers " + listOf(
                surfaceContainerLowest,
                surfaceContainerLow,
                surfaceContainer,
                surfaceContainerHigh,
                surfaceContainerHighest,
                surfaceVariant,
            ).hex()
            lines += "lines " + listOf(outline, outlineVariant).hex()
            lines += "inverse " + listOf(inverseSurface, inverseOnSurface).hex()
        }
        return lines.joinToString("\n")
    }

    private fun CardTone.hex() = listOf(container, content, secondaryContent).hex()

    private fun List<Color>.hex() = joinToString(" ") { it.hex() }

    private fun Color.hex() = "%06X".format(toArgb() and 0xFFFFFF)
}
