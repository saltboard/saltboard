// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import io.github.saltboard.core.ui.theme.contrastRatio
import io.github.saltboard.core.ui.theme.relativeLuminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The generated colours of the beach: each scene is complete and readable in light and dark. */
class StepsBeachColoursTest {
    private val themes = StepsBeachScenes.flatMap { (scene, art) ->
        listOf("$scene light" to art.light, "$scene dark" to art.dark)
    }

    private fun ArtPaint?.colours(): List<Int> = when (this) {
        is ArtPaint.Solid -> listOf(argb.toInt())
        is ArtPaint.Linear -> stops.map { it.second.toInt() }
        is ArtPaint.Outlined, is ArtPaint.Radial, null -> error("$this is no colour of the beach")
    }

    @Test
    fun everySceneHasAColourForEveryShape() {
        assertEquals(BeachScene.entries, StepsBeachScenes.keys.toList())
        themes.forEach { (name, paints) ->
            assertEquals(name, StepsBeachShapes.sea.size, paints.sea.size)
            assertEquals(name, StepsBeachShapes.ground.size, paints.ground.size)
            assertEquals(name, StepsBeachShapes.standing.size, paints.standing.size)
        }
    }

    @Test
    fun theFootprintsStandOutFromTheSand() {
        themes.forEach { (name, paints) ->
            val print = paints.footprint.colours().single()
            paints.ground[SAND].colours().forEach { sand ->
                val ratio = contrastRatio(print, sand)
                assertTrue("$name: $ratio", ratio >= FOOTPRINT_CONTRAST)
            }
        }
    }

    /** A shadow is darker than the sand, but far from the colour of a footprint. */
    @Test
    fun theShadowIsSofterThanTheFootprints() {
        StepsBeachScenes.forEach { (scene, art) ->
            listOf(
                art.shadow.light to art.light,
                art.shadow.dark to art.dark,
            ).forEach { (paint, on) ->
                val shadow = paint.colours().single()
                val print = on.footprint.colours().single()
                on.ground[SAND].colours().forEach { sand ->
                    assertTrue("$scene", relativeLuminance(shadow) < relativeLuminance(sand))
                    val ratio = contrastRatio(shadow, sand)
                    assertTrue("$scene: $ratio", ratio < contrastRatio(print, sand) * 2 / 3)
                }
            }
        }
    }

    /** Against the middle of the sky, where the leaves are; their hue sets them apart as well. */
    @Test
    fun theLeavesStandOutFromTheSky() {
        themes.forEach { (name, paints) ->
            val sky = paints.sky.colours()[1]
            paints.standing.subList(FIRST_LEAF, FIRST_LEAF + LEAVES).forEach { leaf ->
                val ratio = contrastRatio(leaf.colours().single(), sky)
                assertTrue("$name: $ratio", ratio >= LEAF_CONTRAST)
            }
        }
    }

    @Test
    fun theDarkThemeHasLessLightInEveryScene() {
        StepsBeachScenes.forEach { (scene, art) ->
            fun light(paint: ArtPaint) = paint.colours().map { relativeLuminance(it) }
            val pairs = listOf(art.light.sky to art.dark.sky) + art.light.sea.zip(art.dark.sea) +
                (art.light.ground[SAND] to art.dark.ground[SAND])
            pairs.forEach { (light, dark) ->
                assertTrue("$scene", light(light).zip(light(dark)).all { (l, d) -> d < l })
            }
            val brightest = light(art.dark.sky).max()
            assertTrue("$scene does not glare: $brightest", brightest < DARK_SKY_LIGHT)
        }
    }

    private companion object {
        /** In [BeachShapes.ground], after the foam and the wet sand. */
        const val SAND = 2

        /** In [BeachShapes.standing], after the trunk. */
        const val FIRST_LEAF = 1
        const val LEAVES = 7

        const val FOOTPRINT_CONTRAST = 3.0
        const val LEAF_CONTRAST = 1.3
        const val DARK_SKY_LIGHT = 0.45
    }
}
