// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.data.model.ColorStyle
import kotlin.math.pow
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The topic colours (android/docs/design.md §2.1), Calm and Vivid, light and dark: every pair that
 * is drawn on each other keeps its WCAG contrast, and what a colour-blind person cannot tell apart
 * by colour is known and differs in the badge's shape.
 */
class TopicColorsTest {
    /** "Calm light" and so on. */
    private val standard: Map<String, LookColors> = ColorStyle.entries.flatMap { style ->
        listOf("light" to false, "dark" to true).map { (theme, dark) ->
            "$style $theme" to LookColors.of(style, dark)
        }
    }.toMap()

    /** The same with the system's high contrast settings. */
    private val strong = standard.entries.associate { (name, look) ->
        "$name, more contrast" to look.withMoreContrast()
    }

    private val looks = standard + strong

    private val sets = looks.mapValues { it.value.topics }

    private fun ofStyle(style: ColorStyle) = looks.filterKeys { it.startsWith("$style ") }.values

    @Test
    fun textReachesItsContrastOnEveryCard() = sets.forEach { (name, colors) ->
        val tones = Topic.entries.associate { it.name to colors.of(it).block } +
            ("neutral" to colors.neutral) + ("inner" to colors.inner) +
            ("hero" to colors.hero) +
            ("fitness hero" to colors.fitnessHero)
        tones.forEach { (tone, card) ->
            assertContrast(7.0, card.content, card.container, "$name $tone content")
            assertContrast(4.5, card.secondaryContent, card.container, "$name $tone secondary")
        }
    }

    @Test
    fun graphicsReachThreeToOne() = sets.forEach { (name, colors) ->
        Topic.entries.forEach { topic ->
            val tokens = colors.of(topic)
            listOf(tokens.block, colors.neutral).forEach { card ->
                assertContrast(3.0, tokens.accent, card.container, "$name $topic accent")
                assertContrast(3.0, tokens.series, card.container, "$name $topic series")
            }
            assertContrast(4.5, tokens.onAccent, tokens.accent, "$name $topic glyph")
        }
    }

    /** A row of the activity list: its texts, its badge and the glyph in the badge's middle. */
    @Test
    fun everySportReadsOnItsOwnRow() = sets.forEach { (name, colors) ->
        ActivityGroup.entries.forEach { sport ->
            val row = colors.of(sport)
            assertContrast(7.0, row.content, row.container, "$name $sport content")
            assertContrast(4.5, row.secondaryContent, row.container, "$name $sport secondary")
            val badge = looks.getValue(name).extended.forActivity(sport)
            assertContrast(3.0, badge, row.container, "$name $sport badge")
        }
    }

    /** The numbers of an activity's own screen, and its badge, which takes the text colour. */
    @Test
    fun everySportReadsOnItsStrongCard() = sets.forEach { (name, colors) ->
        ActivityGroup.entries.forEach { sport ->
            val hero = colors.heroOf(sport)
            assertContrast(7.0, hero.content, hero.container, "$name $sport hero content")
            assertContrast(4.5, hero.secondaryContent, hero.container, "$name $sport hero quiet")
        }
        val containers = ActivityGroup.entries.map { colors.heroOf(it).container }
        assertEquals(containers.size, containers.toSet().size)
    }

    /** The badge of a strong card takes its text colour. */
    @Test
    fun theBadgeOfTheStrongCardsReadsOnThem() = sets.forEach { (name, colors) ->
        listOf(colors.hero, colors.fitnessHero).forEach { hero ->
            assertContrast(4.5, hero.container, hero.content, "$name glyph")
        }
    }

    /** The steps bar of Today: its filled part on the card and beside the empty part. */
    @Test
    fun theStepsBarReadsOnTheStrongCard() = sets.forEach { (name, colors) ->
        val filled = colors.data.heroDay
        assertContrast(3.0, filled, colors.hero.container, "$name filled part on the card")
        assertContrast(3.0, filled, colors.heroTrack, "$name filled part on the empty one")
    }

    /**
     * Calm has less colour to lead the eye, so its large numbers and buttons have more contrast.
     */
    @Test
    fun theNumbersAndButtonsOfCalmHaveMoreContrast() = ofStyle(ColorStyle.Calm).forEach { look ->
        val heroes = ActivityGroup.entries.map { look.topics.heroOf(it) } +
            look.topics.hero + look.topics.fitnessHero
        heroes.forEach { assertContrast(8.0, it.content, it.container, "number on $it") }
        assertContrast(7.0, look.scheme.onPrimary, look.scheme.primary, "onPrimary")
    }

    @Test
    fun dataTonesReachThreeToOneOnTheirCard() = sets.forEach { (name, colors) ->
        val night = colors.of(Topic.Sleep).block.container
        colors.data.run { listOf(sleepDeep, sleepLight, sleepRem, sleepAwake) }
            .forEach { assertContrast(3.0, it, night, "$name stage $it") }
        colors.data.run { listOf(stressRest, caloriesResting, intensityModerate) }
            .forEach { assertContrast(3.0, it, colors.neutral.container, "$name share $it") }
    }

    /** The two parts of a bar: without the gap of a wide one they still are two. */
    @Test
    fun thePartsOfABarAreToldApart() = sets.forEach { (name, colors) ->
        val active = colors.of(Topic.Activity).accent
        assertContrast(1.45, active, colors.data.caloriesResting, "$name calories")
        val vigorous = colors.of(Topic.Fitness).accent
        assertContrast(1.9, vigorous, colors.data.intensityModerate, "$name intensity")
    }

    /** The bars, rings and filled days of the steps of Trends, and the numbers in them. */
    @Test
    fun theDaysOfTheStrongCardReadOnIt() = sets.forEach { (name, colors) ->
        val hero = colors.hero.container
        assertContrast(3.0, colors.data.heroBar, hero, "$name bar")
        assertContrast(4.5, colors.data.onHeroBar, colors.data.heroBar, "$name value in a bar")
        assertContrast(3.0, colors.data.heroDay, hero, "$name day at the goal")
        assertContrast(4.5, colors.data.onHeroDay, colors.data.heroDay, "$name number in it")
    }

    /** The dashed goal of each day in a week: on the card and where it crosses a day's bar. */
    @Test
    fun theGoalsOfTheDaysReadOnTheStrongCard() = sets.forEach { (name, colors) ->
        assertContrast(3.0, colors.hero.content, colors.hero.container, "$name goal on the card")
        assertContrast(3.0, colors.data.onHeroBar, colors.data.heroBar, "$name goal on a bar")
    }

    /** The estimates of VO2max: hundreds of dots are drawn at 80 % of their colour. */
    @Test
    fun theDotsOfTheFitnessCardAreQuietAndStillRead() = sets.forEach { (name, colors) ->
        val card = colors.fitnessHero
        val dots = card.quietMark.copy(alpha = 0.8f).compositeOver(card.container)
        assertContrast(3.0, dots, card.container, "$name dots")
        val line = contrastRatio(card.content.toArgb(), card.container.toArgb())
        val dot = contrastRatio(dots.toArgb(), card.container.toArgb())
        assertTrue("$name: the line stands out from them", line > 1.3 * dot)
    }

    /** The values over the curve of Body Battery can stand on its fill. */
    @Test
    fun textReadsOnTheFillOfTheCurve() = sets.forEach { (name, colors) ->
        val energy = colors.of(Topic.Energy)
        val fill = lerp(energy.block.container, energy.accent, 0.36f)
        assertContrast(4.5, energy.block.content, fill, "$name value on the curve")
    }

    /** Every card of the app is the neutral one, so its other colours are drawn on it too. */
    @Test
    fun theAppsOtherColoursReadOnTheNeutralCard() {
        looks.values.forEach { (topics, extended, scheme) ->
            val card = topics.neutral.container
            listOf(
                scheme.onSurface,
                scheme.onSurfaceVariant,
                scheme.primary,
                extended.trendGood,
                extended.trendNeutral,
                extended.trendWarn,
                extended.trendBad,
            ).forEach { assertContrast(4.5, it, card, "text $it") }
            val series = extended.run {
                listOf(seriesSteps, seriesBattery)
            }
            val activities = ActivityGroup.entries.map { extended.forActivity(it) }
            (series + activities).forEach { assertContrast(3.0, it, card, "graphic $it") }
        }
    }

    /**
     * The quiet surfaces (unselected buttons, chips, the tab bar, skeletons) show on the page in
     * every look, the selected tab on its bar, and what is drawn on them keeps its contrast.
     */
    @Test
    fun theQuietSurfacesStandOutFromThePage() = looks.forEach { (name, look) ->
        look.scheme.run {
            val steps = mapOf(
                surfaceContainerLow to 1.05,
                surfaceContainer to 1.09,
                surfaceContainerHigh to 1.15,
                surfaceContainerHighest to 1.23,
                surfaceVariant to 1.22,
                secondaryContainer to 1.23,
            )
            steps.forEach { (container, step) ->
                assertContrast(step, container, surface, "$name step to the page")
                assertContrast(7.0, onSurface, container, "$name text")
                assertContrast(4.5, onSurfaceVariant, container, "$name quieter text")
            }
            // The transits of a route on the stand-in of a map, and the edge of a switch.
            listOf(surfaceContainer, surfaceContainerHigh, surfaceContainerHighest)
                .forEach { assertContrast(3.0, outline, it, "$name outline") }
            assertContrast(1.6, outlineVariant, surface, "$name quiet line")
            assertContrast(1.12, secondaryContainer, surfaceContainer, "$name selected tab")
            assertContrast(4.5, onSecondaryContainer, secondaryContainer, "$name selected text")
            assertContrast(4.5, primary, surfaceContainerHigh, "$name text button")
        }
    }

    /** High contrast: every card has an edge that shows on the page, and one ink for its text. */
    @Test
    fun moreContrastGivesEveryCardAnEdgeAndOneInk() = strong.forEach { (name, look) ->
        assertEquals(name, SaltboardLines.Strong, look.lines)
        look.scheme.run {
            assertContrast(3.0, outline, surface, "$name edge on the page")
            assertEquals(name, onSurface, onSurfaceVariant)
        }
        cards(look).forEach { (card, tone) ->
            assertEquals("$name $card", tone.content, tone.secondaryContent)
        }
    }

    /** The grid lines of a chart on the neutral card and on one of any tone. */
    @Test
    fun moreContrastBringsGridLinesToThreeToOne() = strong.forEach { (name, look) ->
        fun grid(line: Color, strength: Float, card: Color) =
            line.copy(alpha = strength).compositeOver(card)
        val neutral = look.topics.neutral.container
        val onNeutral = grid(look.scheme.outlineVariant, look.lines.grid, neutral)
        assertContrast(3.0, onNeutral, neutral, "$name grid on the neutral card")
        cards(look).forEach { (card, tone) ->
            val line = grid(tone.content, look.lines.gridOnTone, tone.container)
            assertContrast(3.0, line, tone.container, "$name grid on $card")
        }
    }

    /** Wallpaper colours have the same edges and lines, from the wallpaper's own outline. */
    @Test
    fun moreContrastWorksWithEveryWallpaper() = strong.forEach { (name, look) ->
        WALLPAPER_HUES.forEach { hue ->
            val scheme = look.ofWallpaper(wallpaperScheme(hue, dark = " dark" in name))
            val card = look.topics.neutral.container
            assertContrast(3.0, scheme.outline, scheme.surface, "$name $hue edge")
            assertContrast(3.0, scheme.outlineVariant, card, "$name $hue grid")
            assertContrast(7.0, scheme.onSurfaceVariant, card, "$name $hue quiet text")
        }
    }

    /** Only the quieter text and the lines change: no card, badge, bar or button. */
    @Test
    fun moreContrastKeepsEveryOtherColour() = standard.forEach { (name, look) ->
        assertEquals(name, SaltboardLines.Quiet, look.lines)
        val more = look.withMoreContrast()
        assertEquals(name, look.extended, more.extended)
        assertEquals(name, look.topics.data, more.topics.data)
        assertEquals(
            name,
            cards(look).mapValues { it.value.container to it.value.content },
            cards(more).mapValues { it.value.container to it.value.content },
        )
        Topic.entries.forEach {
            assertEquals("$name $it", look.topics.of(it).accent, more.topics.of(it).accent)
        }
        val scheme = more.scheme.copy(
            onSurfaceVariant = look.scheme.onSurfaceVariant,
            outlineVariant = look.scheme.outlineVariant,
        )
        assertEquals(name, look.scheme.toString(), scheme.toString())
    }

    /** Every card of [look] by its name. */
    private fun cards(look: LookColors): Map<String, CardTone> = look.topics.run {
        Topic.entries.associate { it.name to of(it).block } +
            ActivityGroup.entries.associate { "row $it" to of(it) } +
            ActivityGroup.entries.associate { "hero $it" to heroOf(it) } +
            mapOf(
                "neutral" to neutral,
                "inner" to inner,
                "hero" to hero,
                "fitness hero" to fitnessHero,
            )
    }

    @Test
    fun heartCardsAreNeverRed() = sets.values.forEach {
        assertEquals(it.neutral, it.of(Topic.Heart).block)
    }

    @Test
    fun everyTopicHasItsOwnShape() = sets.values.forEach { colors ->
        val shapes = Topic.entries.map { colors.of(it).badgeShape }
        assertEquals(shapes.size, shapes.toSet().size)
    }

    /** The heart and energy badges stand side by side in the vitals row. */
    @Test
    fun theVitalsBadgesStayApartForEveryone() = sets.forEach { (name, colors) ->
        ColorVision.entries.forEach { vision ->
            val distance = vision.distance(
                colors.of(Topic.Heart).accent,
                colors.of(Topic.Energy).accent,
            )
            assertTrue("$name $vision: $distance", distance >= 50)
        }
    }

    /**
     * The pairs of Vivid that look alike to somebody. A new pair here is a reason to look at the
     * colours again; the shape and the name tell these apart.
     */
    @Test
    fun theLookAlikesOfVividAreKnown() {
        assertEquals(
            setOf(
                setOf(Topic.Activity, Topic.Fitness),
                setOf(Topic.Fitness, Topic.Water),
                setOf(Topic.Heart, Topic.Body),
                setOf(Topic.Heart, Topic.Fitness),
                setOf(Topic.Sleep, Topic.Energy),
            ),
            lookAlikes(ColorStyle.Vivid) { it.accent },
        )
        assertEquals(
            setOf(
                setOf(Topic.Activity, Topic.Fitness),
                setOf(Topic.Body, Topic.Water),
                setOf(Topic.Energy, Topic.Fitness),
                setOf(Topic.Energy, Topic.Water),
                setOf(Topic.Fitness, Topic.Water),
                setOf(Topic.Heart, Topic.Water),
                setOf(Topic.Sleep, Topic.Energy),
                setOf(Topic.Sleep, Topic.Heart),
            ),
            lookAlikes(ColorStyle.Vivid) { it.block.container },
        )
        assertEquals(
            setOf(
                setOf(ActivityGroup.Bike, ActivityGroup.Swim),
                setOf(ActivityGroup.Bike, ActivityGroup.Walk),
                setOf(ActivityGroup.Swim, ActivityGroup.WaterSports),
                setOf(ActivityGroup.Swim, ActivityGroup.Walk),
                setOf(ActivityGroup.Swim, ActivityGroup.StrengthCardio),
                setOf(ActivityGroup.WaterSports, ActivityGroup.Other),
                setOf(ActivityGroup.Walk, ActivityGroup.Other),
                setOf(ActivityGroup.StrengthCardio, ActivityGroup.Other),
            ),
            sportLookAlikes(ColorStyle.Vivid),
        )
    }

    /** In Calm no two badges look alike; the pale cards under them still do. */
    @Test
    fun noBadgesOfCalmLookAlike() {
        assertEquals(emptySet<Any>(), lookAlikes(ColorStyle.Calm) { it.accent })
        assertEquals(emptySet<Any>(), sportLookAlikes(ColorStyle.Calm))
        assertEquals(
            setOf(
                setOf(Topic.Activity, Topic.Fitness),
                setOf(Topic.Activity, Topic.Body),
                setOf(Topic.Sleep, Topic.Heart),
                setOf(Topic.Sleep, Topic.Energy),
                setOf(Topic.Sleep, Topic.Fitness),
                setOf(Topic.Sleep, Topic.Body),
                setOf(Topic.Heart, Topic.Energy),
                setOf(Topic.Heart, Topic.Fitness),
                setOf(Topic.Heart, Topic.Water),
                setOf(Topic.Energy, Topic.Fitness),
                setOf(Topic.Energy, Topic.Water),
                setOf(Topic.Fitness, Topic.Body),
                setOf(Topic.Fitness, Topic.Water),
                setOf(Topic.Body, Topic.Water),
            ),
            lookAlikes(ColorStyle.Calm) { it.block.container },
        )
    }

    /**
     * The longest run or the fastest lap among the others of its sport, on the card and on the map:
     * its amber passes for no sport's and no topic's colour, whoever looks.
     */
    @Test
    fun theLongestRunStandsOutForEveryone() = looks.forEach { (name, look) ->
        val amber = look.extended.longest
        assertContrast(3.0, amber, look.topics.neutral.container, "$name longest on the card")
        assertContrast(4.5, discInk(amber), amber, "$name number on it")
        val others = Topic.entries.associate { it.name to look.topics.of(it).accent } +
            ActivityGroup.entries.associate { it.name to look.extended.forActivity(it) }
        others.forEach { (other, color) ->
            ColorVision.entries.forEach { vision ->
                val distance = vision.distance(amber, color)
                assertTrue("$name $other $vision: $distance", distance >= LOOK_ALIKE)
            }
        }
    }

    /** With full colour vision every two topics differ clearly. */
    @Test
    fun noTopicsLookAlikeWithFullColourVision() = sets.values.forEach { colors ->
        pairs(Topic.entries).forEach { (a, b) ->
            val (first, second) = colors.of(a) to colors.of(b)
            assertTrue(ColorVision.Full.distance(first.accent, second.accent) >= 20)
            val blocks = ColorVision.Full.distance(first.block.container, second.block.container)
            assertTrue("$a $b $blocks", blocks >= 10)
        }
    }

    private fun lookAlikes(style: ColorStyle, color: (TopicColors) -> Color): Set<Set<Topic>> =
        ofStyle(style).flatMapTo(mutableSetOf()) { look ->
            alike(Topic.entries) { color(look.topics.of(it)) }
        }

    private fun sportLookAlikes(style: ColorStyle): Set<Set<ActivityGroup>> =
        ofStyle(style).flatMapTo(mutableSetOf()) { look ->
            alike(ActivityGroup.entries) { look.extended.forActivity(it) }
        }

    /** The pairs of [all] whose colours somebody can take for the same. */
    private fun <T : Comparable<T>> alike(all: List<T>, color: (T) -> Color): List<Set<T>> =
        pairs(all).filter { (a, b) ->
            ColorVision.entries.any { it.distance(color(a), color(b)) < LOOK_ALIKE }
        }.map { (a, b) -> setOf(a, b) }

    private fun <T : Comparable<T>> pairs(all: List<T>): List<Pair<T, T>> = all.flatMap { a ->
        all.filter { it > a }.map { a to it }
    }

    private fun assertContrast(min: Double, over: Color, under: Color, what: String) {
        val ratio = contrastRatio(over.toArgb(), under.toArgb())
        assertTrue("$what is %.2f:1".format(ratio), ratio >= min)
    }

    /**
     * Colour vision as a matrix on linear sRGB: full, and Machado, Oliveira and Fernandes 2009 at
     * full severity.
     */
    private enum class ColorVision(private val matrix: List<List<Double>>?) {
        Full(null),
        Protan(
            listOf(
                listOf(0.152286, 1.052583, -0.204868),
                listOf(0.114503, 0.786281, 0.099216),
                listOf(-0.003882, -0.048116, 1.051998),
            ),
        ),
        Deutan(
            listOf(
                listOf(0.367322, 0.860646, -0.227968),
                listOf(0.280085, 0.672501, 0.047413),
                listOf(-0.011820, 0.042940, 0.968881),
            ),
        ),
        Tritan(
            listOf(
                listOf(1.255528, -0.076749, -0.178779),
                listOf(-0.078411, 0.930809, 0.147602),
                listOf(0.004733, 0.691367, 0.303900),
            ),
        ),
        ;

        /** CIELAB distance (ΔE 1976) between the two colours as this eye sees them. */
        fun distance(a: Color, b: Color): Double =
            sqrt(lab(a).zip(lab(b)) { x, y -> (x - y).pow(2) }.sum())

        private fun lab(color: Color): List<Double> {
            val linear = color.convert(ColorSpaces.LinearSrgb)
                .let { listOf(it.red.toDouble(), it.green.toDouble(), it.blue.toDouble()) }
            val seen = matrix?.map { row -> row.dot(linear).coerceIn(0.0, 1.0) } ?: linear
            val (x, y, z) = TO_XYZ.zip(WHITE) { row, white -> curve(row.dot(seen) / white) }
            return listOf(116 * y - 16, 500 * (x - y), 200 * (y - z))
        }

        private fun List<Double>.dot(other: List<Double>) = zip(other) { a, b -> a * b }.sum()

        private fun curve(t: Double): Double =
            if (t > 216.0 / 24389) t.pow(1.0 / 3) else (24389.0 / 27 * t + 16) / 116
    }

    private companion object {
        /** Closer than this (ΔE 1976), two colours can pass for the same at a glance. */
        const val LOOK_ALIKE = 10.0

        /** Linear sRGB to CIE XYZ, D65, and the white point. */
        val TO_XYZ = listOf(
            listOf(0.4124, 0.3576, 0.1805),
            listOf(0.2126, 0.7152, 0.0722),
            listOf(0.0193, 0.1192, 0.9505),
        )
        val WHITE = listOf(0.95047, 1.0, 1.08883)
    }
}
