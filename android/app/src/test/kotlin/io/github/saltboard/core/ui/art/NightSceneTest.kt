// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Test

/** The night of every sport in every setting (docs/ux-art.md 7.7), as it is under the moon. */
class NightSceneTest {
    private class Case(val motif: SportMotif, val setting: SceneSetting) {
        val all = sportArtScene(motif, setting)
        val night = all.under(SceneLight.Moon)
        val outdoor = all.parts.any { it.kind == ScenePartKind.Sun }

        fun layers(kind: ScenePartKind) =
            night.parts.filter { it.kind == kind }.flatMap { it.layers }.map(night.layers::get)

        override fun toString() = "$motif $setting"
    }

    private val cases = SportMotif.entries.flatMap { motif ->
        sceneSettings(motif).map { Case(motif, it) }
    }

    private fun check(rule: (Case) -> String?) {
        val failures = cases.mapNotNull { case -> rule(case)?.let { "$case: $it" } }
        assertTrue(failures.take(20).joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun theSunShinesByDayAndTheMoonAtNight() = check { case ->
        fun kinds(light: SceneLight) = case.all.under(light).parts.map { it.kind }.toSet()
        val day = kinds(SceneLight.LowSun) + kinds(SceneLight.HighSun)
        val night = kinds(SceneLight.Moon)
        when {
            ScenePartKind.Sun in night || ScenePartKind.HighSun in night -> "a sun at night"
            ScenePartKind.Moon in day || ScenePartKind.Lamp in day -> "the night by day"
            case.outdoor != (ScenePartKind.Moon in night) -> "outdoor ${case.outdoor}, $night"
            else -> null
        }
    }

    @Test
    fun theMoonStandsWhereTheSunLightsTheSceneAndLiesOnTheWaterUnderIt() = check { case ->
        if (!case.outdoor) return@check null
        val sun = case.all.parts.single { it.kind == ScenePartKind.Sun }.box
        val moon = case.night.parts.single { it.kind == ScenePartKind.Moon }
        val glade = moon.layers.drop(MOON_LAYERS).map { case.night.layers[it].bounds() }
        when {
            abs(sun.centerX - moon.box.centerX) > 0.2f -> "the light comes from two sides"

            moon.box.bottom >= HORIZON - 20f -> "the moon is as low as a sun"

            glade.any { abs(it.centerX - moon.box.centerX) > 2f || it.top < HORIZON } ->
                "the reflection is not under the moon: $glade"

            else -> null
        }
    }

    @Test
    fun theStarsAreInTheSkyBehindEverythingElse() = check { case ->
        if (!case.outdoor) return@check null
        val stars = case.night.layers.drop(1).take(STAR_LAYERS)
        val points = stars.flatMap { it.rings().flatten() }
        when {
            stars.any { it.light != null || it.day != null } -> "stars by day"

            stars.any { layer -> layer.rings().size < 20 } -> "no field of stars"

            points.any { it.y > HORIZON - 6f } -> "a star at the horizon"

            // The top row of the scene is stretched behind the text.
            points.any { it.y in -0.5f..1f } -> "a star in the top row"

            else -> null
        }
    }

    /** An image leaves out a lamp that has no room, and then nothing may shine where it was. */
    @Test
    fun theLightOfAHallOrAPitchGoesWithItsLamp() = check { case ->
        if (case.outdoor && case.motif !in FLOODLIT) return@check null
        val layers = case.night.layers
        fun shines(i: Int) = layers[i].paint(SceneLight.Moon) is ArtPaint.Radial
        val lamps = case.night.parts.filter { part ->
            part.kind !in OTHER_LIGHTS && part.layers.any(::shines)
        }
        val alone = layers.indices.filter(::shines) - case.night.parts.flatMap { it.layers }.toSet()
        when {
            // The squash court is lit from above its ceiling.
            lamps.isEmpty() -> "no lamp".takeIf { case.motif != SportMotif.Squash }

            alone.isNotEmpty() -> "${alone.size} lights without a lamp"

            lamps.any { it.layers.all(::shines) } -> "a light alone in its part"

            else -> null
        }
    }

    internal companion object {
        /** The sports outdoors that have floodlights. */
        val FLOODLIT = setOf(
            SportMotif.Football,
            SportMotif.Basketball,
            SportMotif.Tennis,
            SportMotif.Padel,
            SportMotif.Pickleball,
            SportMotif.Track,
        )

        const val HORIZON = 124f

        /** The parts that shine without a post. */
        val OTHER_LIGHTS = setOf(ScenePartKind.Moon, ScenePartKind.Headlamp)

        /** The light in the air, the disc and its lit part; the reflection comes after them. */
        const val MOON_LAYERS = 3
        const val STAR_LAYERS = 2
    }
}
