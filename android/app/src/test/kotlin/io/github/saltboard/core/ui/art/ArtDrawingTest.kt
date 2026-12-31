// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.LinearGradient
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The drawing code of the surf art on a recording canvas: what each glyph accent and the surf
 * wave draw (calls, not pixels; the Android graphics classes are stubs in JVM tests).
 */
class ArtDrawingTest {
    /** Draws [block] on a canvas that only records the names of the calls it gets. */
    private fun record(width: Float, height: Float, block: DrawScope.() -> Unit): List<String> {
        val calls = mutableListOf<String>()
        val canvas = Proxy.newProxyInstance(
            Canvas::class.java.classLoader,
            arrayOf(Canvas::class.java),
        ) { proxy, method, args ->
            when (method.name) {
                "hashCode" -> System.identityHashCode(proxy)

                "equals" -> proxy === args?.firstOrNull()

                "toString" -> "RecordingCanvas"

                else -> {
                    // Methods taking inline classes (Offset) have mangled names:
                    // drawCircle-9KIMszo.
                    calls += method.name.substringBefore('-')
                    null
                }
            }
        } as Canvas
        CanvasDrawScope().draw(Density(2f), LayoutDirection.Ltr, canvas, Size(width, height), block)
        return calls
    }

    private val blue = Color(0xFF0077B6)
    private val foam = Color(0xFFFFFFFF)

    @Test
    fun eachGlyphAccentDrawsItsBand() {
        val none = record(48f, 48f) { drawGlyphAccent(GlyphAccent.None, blue, foam) }
        assertTrue(none.none { it.startsWith("draw") })

        val water = record(48f, 48f) { drawGlyphAccent(GlyphAccent.Water, blue, foam) }
        assertEquals(listOf("drawPath", "drawPath"), water.filter { it.startsWith("draw") })

        val lane = record(48f, 48f) { drawGlyphAccent(GlyphAccent.Lane, blue, foam) }
        assertEquals("drawRect", lane.first { it.startsWith("draw") })
        assertTrue(lane.count { it == "drawCircle" } > 3)

        val hills = record(48f, 48f) { drawGlyphAccent(GlyphAccent.Hills, blue, foam) }
        assertEquals(listOf("drawPath", "drawPath"), hills.filter { it.startsWith("draw") })

        val road = record(48f, 48f) { drawGlyphAccent(GlyphAccent.Road, blue, foam) }
        assertEquals("drawRect", road.first { it.startsWith("draw") })
        assertTrue(road.count { it == "drawLine" } >= 5)
    }

    @Test
    fun surfWaveDrawsTheWaveThenTheTiltedBoard() {
        val bar = record(400f, 24f) {
            drawSurfWave(SurfWaveStyle.Bar, 0.7f, 0.4f, 1f, blue, foam)
        }
        // Track, the ridden part of the wave, then the board inside a transform.
        assertEquals(3, bar.count { it == "drawPath" })
        assertTrue("translate" in bar)
        assertTrue("rotate" in bar)

        val compact = record(96f, 96f) {
            drawSurfWave(SurfWaveStyle.Compact, 0f, 0.5f, 0.5f, blue, foam)
        }
        assertEquals(2, compact.count { it == "drawPath" })
    }

    @Test
    fun scenePaintsBecomeBrushes() {
        assertEquals(SolidColor(Color(0xFF112233)), ArtPaint.Solid(0xFF112233).brush())
        val gradient = ArtPaint.Linear(
            x0 = 0f,
            y0 = 0f,
            x1 = 0f,
            y1 = 100f,
            stops = listOf(0f to 0xFF000000, 1f to 0xFFFFFFFF),
        ).brush()
        assertTrue(gradient is LinearGradient)
        val glow = listOf(0f to 0xFFFFFFFF, 1f to 0x00FFFFFFL)
        assertTrue(ArtPaint.Radial(5f, 6f, 20f, 4f, 30f, glow).brush() is ShaderBrush)
    }

    @Test
    fun everySceneHasPaintableLayers() {
        for (motif in SportMotif.entries) {
            for (setting in sceneSettings(motif)) {
                val scene = sportArtScene(motif, setting)
                assertTrue(scene.layers.isNotEmpty())
                scene.layers.forEach {
                    val brushes = SceneLight.entries.mapNotNull(it::paint).map(ArtPaint::brush)
                    assertTrue("$motif $setting", brushes.isNotEmpty())
                }
            }
        }
    }
}
