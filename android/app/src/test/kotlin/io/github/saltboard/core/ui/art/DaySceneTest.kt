// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Test

/** The day of every sport in every setting (docs/ux-art.md 7.7), as it is under the high sun. */
class DaySceneTest {
    private class Case(val motif: SportMotif, val setting: SceneSetting) {
        val all = sportArtScene(motif, setting)
        val day = all.under(SceneLight.HighSun)
        val outdoor = all.parts.any { it.kind == ScenePartKind.HighSun }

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
    fun theHighSunShinesByDayOnly() = check { case ->
        fun kinds(light: SceneLight) = case.all.under(light).parts.map { it.kind }.toSet()
        val day = kinds(SceneLight.HighSun)
        val others = kinds(SceneLight.LowSun) + kinds(SceneLight.Moon)
        when {
            ScenePartKind.Sun in day || ScenePartKind.Moon in day -> "another light by day: $day"
            ScenePartKind.HighSun in others || ScenePartKind.Cloud in others -> "the day at night"
            case.outdoor != (ScenePartKind.Sun in others) -> "outdoor ${case.outdoor}, $others"
            else -> null
        }
    }

    @Test
    fun theHighSunStandsOverTheLowOneAndLiesOnTheWaterUnderIt() = check { case ->
        if (!case.outdoor) return@check null
        val low = case.all.parts.single { it.kind == ScenePartKind.Sun }.box
        val sun = case.day.parts.single { it.kind == ScenePartKind.HighSun }
        val glint = sun.layers.drop(SUN_LAYERS).map { case.day.layers[it].bounds() }
        when {
            abs(low.centerX - sun.box.centerX) > 0.2f -> "the light comes from two sides"

            sun.box.bottom >= HORIZON - 20f -> "the sun is low"

            glint.any { abs(it.centerX - sun.box.centerX) > 1f || it.top < HORIZON } ->
                "the reflection is not under the sun: $glint"

            else -> null
        }
    }

    @Test
    fun theSkyIsBlueWithAFewClouds() = check { case ->
        if (!case.outdoor) return@check null
        val sky = case.day.layers.first().day as? ArtPaint.Linear ?: return@check "no sky"
        val top = sky.stops.first().second
        val (red, _, blue) = listOf(16, 8, 0).map { (top shr it and 0xFF).toInt() }
        val clouds = case.day.parts.filter { it.kind == ScenePartKind.Cloud }
        when {
            blue - red < 100 -> "the sky begins with %08X".format(top)
            clouds.size !in 3..6 -> "${clouds.size} clouds"
            clouds.any { it.box.bottom > HORIZON - 20f } -> "a cloud at the horizon"
            else -> null
        }
    }

    private companion object {
        const val HORIZON = 124f

        /** The light in the air and the disc; the reflection comes after them. */
        const val SUN_LAYERS = 2
    }
}
