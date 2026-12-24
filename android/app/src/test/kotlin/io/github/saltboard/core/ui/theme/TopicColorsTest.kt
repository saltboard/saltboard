// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.ui.art.contrastRatio
import kotlin.math.pow
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The topic colours (android/docs/design.md §2.1): every pair that is drawn on each other keeps
 * its WCAG contrast, and what a colour-blind person cannot tell apart by colour is known and
 * differs in the badge's shape.
 */
class TopicColorsTest {
    private val sets = mapOf(
        "light" to SaltboardLightTopicColors,
        "dark" to SaltboardDarkTopicColors,
    )

    private val badges = mapOf(
        "light" to SaltboardLightExtendedColors,
        "dark" to SaltboardDarkExtendedColors,
    )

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
            val badge = badges.getValue(name).forActivity(sport)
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

    /** The badge and the bar of a strong card take its text colour; the bar's empty part shows. */
    @Test
    fun theShapesOfTheStrongCardsReadOnThem() = sets.forEach { (name, colors) ->
        listOf(colors.hero, colors.fitnessHero).forEach { hero ->
            val track = lerp(hero.container, hero.content, 0.24f)
            assertContrast(3.0, hero.content, track, "$name filled part")
            assertContrast(4.5, hero.container, hero.content, "$name glyph")
        }
    }

    @Test
    fun dataTonesReachThreeToOneOnTheirCard() = sets.forEach { (name, colors) ->
        val night = colors.of(Topic.Sleep).block.container
        colors.data.run { listOf(sleepDeep, sleepLight, sleepRem, sleepAwake) }
            .forEach { assertContrast(3.0, it, night, "$name stage $it") }
        colors.data.run { listOf(stressRest, caloriesResting) }
            .forEach { assertContrast(3.0, it, colors.neutral.container, "$name share $it") }
    }

    /** The bars, rings and filled days of the steps of Trends, and the numbers in them. */
    @Test
    fun theDaysOfTheStrongCardReadOnIt() = sets.forEach { (name, colors) ->
        val hero = colors.hero.container
        assertContrast(3.0, colors.data.heroBar, hero, "$name bar")
        assertContrast(4.5, colors.data.onHeroBar, colors.data.heroBar, "$name value in a bar")
        assertContrast(4.5, hero, colors.hero.content, "$name number of a day at the goal")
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
        listOf(
            Triple(SaltboardLightTopicColors, SaltboardLightColors, SaltboardLightExtendedColors),
            Triple(SaltboardDarkTopicColors, SaltboardDarkColors, SaltboardDarkExtendedColors),
        ).forEach { (topics, scheme, extended) ->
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
                listOf(seriesSteps, seriesIntensity, seriesBattery)
            }
            val activities = ActivityGroup.entries.map { extended.forActivity(it) }
            (series + activities).forEach { assertContrast(3.0, it, card, "graphic $it") }
        }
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
     * The pairs that look alike to somebody. A new pair here is a reason to look at the colours
     * again; the shape and the name tell these apart.
     */
    @Test
    fun theLookAlikesAreKnown() {
        assertEquals(
            setOf(
                setOf(Topic.Activity, Topic.Fitness),
                setOf(Topic.Fitness, Topic.Water),
                setOf(Topic.Heart, Topic.Body),
                setOf(Topic.Heart, Topic.Fitness),
                setOf(Topic.Sleep, Topic.Energy),
            ),
            lookAlikes { it.accent },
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
            lookAlikes { it.block.container },
        )
    }

    /** With full colour vision every two topics differ clearly. */
    @Test
    fun noTopicsLookAlikeWithFullColourVision() = sets.values.forEach { colors ->
        pairs().forEach { (a, b) ->
            val (first, second) = colors.of(a) to colors.of(b)
            assertTrue(ColorVision.Full.distance(first.accent, second.accent) >= 20)
            val blocks = ColorVision.Full.distance(first.block.container, second.block.container)
            assertTrue("$a $b $blocks", blocks >= 10)
        }
    }

    private fun lookAlikes(color: (TopicColors) -> Color): Set<Set<Topic>> =
        sets.values.flatMap { colors ->
            pairs().filter { (a, b) ->
                ColorVision.entries.any {
                    it.distance(color(colors.of(a)), color(colors.of(b))) < LOOK_ALIKE
                }
            }
        }.mapTo(mutableSetOf()) { (a, b) -> setOf(a, b) }

    private fun pairs(): List<Pair<Topic, Topic>> = Topic.entries.flatMap { a ->
        Topic.entries.filter { it > a }.map { a to it }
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
