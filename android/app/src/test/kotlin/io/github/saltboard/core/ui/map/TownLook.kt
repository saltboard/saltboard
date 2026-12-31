// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.map

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import kotlin.math.pow

/**
 * The width (dp) of a line at some zooms; between them it grows as in a map style, by powers of
 * [base].
 */
internal class ZoomWidth(private val base: Double, private vararg val stops: Pair<Double, Double>) {
    fun at(zoom: Double): Float {
        val next = stops.indexOfFirst { zoom <= it.first }
        val width = when (next) {
            0 -> stops.first().second

            -1 -> stops.last().second

            else -> {
                val (from, thin) = stops[next - 1]
                val (to, thick) = stops[next]
                val share = (base.pow(zoom - from) - 1) / (base.pow(to - from) - 1)
                thin + (thick - thin) * share
            }
        }
        return width.toFloat()
    }
}

/**
 * One step of drawing the town, named after the style's own layer; [of] are layers or classes of
 * the plan.
 */
internal sealed interface TownLayer

/** Areas in [color]; [edge] is a line of one pixel around them. */
internal class AreaLayer(val of: String, val color: Color, val edge: Color? = null) : TownLayer

/** The outlines of areas as a line. */
internal class OutlineLayer(
    val of: String,
    val color: Color,
    val width: Float,
    val dashes: Pair<Float, Float>,
) : TownLayer

/**
 * Roads or paths as a line [width] wide, from the zoom [from] on. [dashes] are dash and gap in
 * widths of the line. With [bridges] only what crosses water.
 */
internal class LineLayer(
    val of: List<String>,
    val color: Color,
    val width: ZoomWidth,
    val cap: StrokeCap = StrokeCap.Butt,
    val dashes: Pair<Float, Float>? = null,
    val from: Double = 0.0,
    val bridges: Boolean = false,
) : TownLayer

/**
 * The buildings from the zoom [from] on, with an edge of one pixel that is all there one zoom
 * later.
 */
internal class BuildingLayer(
    val color: Color,
    val edge: Color,
    val from: Double,
    val edgeAlphaAtFirst: Float = 1f,
) : TownLayer

/**
 * How [TownMap] looks: the [land] and the [layers] over it, in drawing order. Colours, opacities,
 * widths, line ends, zooms and the order are those of OpenFreeMap's styles `liberty` ([Light]) and
 * `dark` ([Dark]), which the app's map uses (NOTICE names their designs). It differs from them in
 * this:
 *
 * - no names, symbols and arrows; every line join is round;
 * - what the styles do only under zoom 13 is left out;
 * - light buildings stay flat from zoom 14 on, where the style draws them in 3D;
 * - no fill patterns: dark woods have the pattern's opacity in the plain colour, the light square
 *   for walkers is white;
 * - light piers have the colour of the land; the style has no layer of their own for them;
 * - the dark footbridge is a pier, as the style's path has the colour of the water.
 */
internal class TownLook(val land: Color, val layers: List<TownLayer>) {
    companion object {
        private fun opaque(rgb: Int) = Color(rgb or (0xFF shl 24))

        private fun Map<String, Int>.color(name: String) = opaque(getValue(name))

        private fun width(base: Double, vararg stops: Pair<Double, Double>) =
            ZoomWidth(base, *stops)

        private val PATHS = listOf("path", TownMap.PROMENADE)
        private val FOOTBRIDGE = listOf(TownMap.FOOTBRIDGE)
        private val MINOR = listOf("minor")
        private val SECONDARY = listOf("secondary", "tertiary")
        private val PRIMARY = listOf("primary")
        private val MOTORWAY = listOf("motorway")
        private val LINK = listOf("link")

        val Light: TownLook = with(BasemapColors.LIGHT) {
            val main = color("main road")
            val motorway = color("motorway")
            val edge = opaque(0xE9AC77)
            val parkEdge = opaque(0x5FD064).copy(alpha = 0.7f)
            val white = Color.White
            val linkEdge = width(1.2, 12.0 to 1.0, 13.0 to 3.0, 14.0 to 4.0, 20.0 to 15.0)
            val link = width(1.2, 12.5 to 0.0, 13.0 to 1.5, 14.0 to 2.5, 20.0 to 11.5)
            val secondaryEdge = width(1.2, 8.0 to 1.5, 20.0 to 17.0)
            val wideEdge = width(1.2, 5.0 to 0.4, 6.0 to 0.7, 7.0 to 1.75, 20.0 to 22.0)
            val wide = width(1.2, 5.0 to 0.0, 7.0 to 1.0, 20.0 to 18.0)
            val round = StrokeCap.Round
            TownLook(
                color("land"),
                listOf(
                    AreaLayer("park", color("park, over land"), parkEdge),
                    OutlineLayer("park", opaque(0xE4F1D7), width = 1f, dashes = 1f to 1.5f),
                    AreaLayer("wood", opaque(0xACE38C).copy(alpha = 0.7f * 0.4f)),
                    AreaLayer("grass", opaque(0xB0D59A).copy(alpha = 0.3f)),
                    AreaLayer("pitch", opaque(0xDEE3CD)),
                    AreaLayer("water", opaque(BasemapColors.LIGHT_WATER)),
                    AreaLayer("sand", opaque(0xF7EFC3)),
                    AreaLayer("pier", color("land")),
                    AreaLayer("square", white.copy(alpha = 0.8f)),
                    LineLayer(LINK, edge, linkEdge, round, from = 12.0),
                    LineLayer(
                        MINOR,
                        opaque(0xCFCDCA),
                        width(1.2, 12.0 to 0.5, 13.0 to 1.0, 14.0 to 4.0, 20.0 to 20.0),
                        round,
                        from = 12.0,
                    ),
                    LineLayer(SECONDARY, edge, secondaryEdge, round),
                    LineLayer(PRIMARY, edge, wideEdge),
                    LineLayer(MOTORWAY, edge, wideEdge, round),
                    LineLayer(
                        PATHS,
                        white,
                        width(1.2, 14.0 to 1.0, 20.0 to 10.0),
                        dashes = 1f to 0.7f,
                        from = 14.0,
                    ),
                    LineLayer(LINK, motorway, link, round, from = 12.0),
                    LineLayer(
                        MINOR,
                        color("minor road"),
                        width(1.2, 13.5 to 0.0, 14.0 to 2.5, 20.0 to 18.0),
                        round,
                    ),
                    LineLayer(
                        SECONDARY,
                        main,
                        width(1.2, 6.5 to 0.0, 8.0 to 0.5, 20.0 to 13.0),
                        round,
                    ),
                    LineLayer(PRIMARY, main, wide),
                    LineLayer(MOTORWAY, motorway, wide, round),
                    LineLayer(FOOTBRIDGE, opaque(0xCFCDC9), width(1.2, 14.0 to 1.5, 20.0 to 18.0)),
                    LineLayer(SECONDARY, edge, secondaryEdge, bridges = true),
                    LineLayer(PRIMARY, edge, wideEdge, bridges = true),
                    LineLayer(
                        FOOTBRIDGE,
                        white,
                        width(1.2, 14.0 to 0.5, 20.0 to 10.0),
                        dashes = 1f to 0.3f,
                    ),
                    LineLayer(
                        SECONDARY,
                        main,
                        width(1.2, 6.5 to 0.0, 7.0 to 0.5, 20.0 to 10.0),
                        bridges = true,
                    ),
                    LineLayer(PRIMARY, main, wide, bridges = true),
                    BuildingLayer(color("building"), opaque(0xCDCAC6), from = 13.0, 0.32f),
                ),
            )
        }

        val Dark: TownLook = with(BasemapColors.DARK) {
            val round = StrokeCap.Round
            // Half transparent there; its colour over land is in the list.
            val edge = opaque(0x3C3C3C).copy(alpha = 0.8f)
            val water = color("water")
            val main = SECONDARY + PRIMARY
            // The style draws ramps like the motorway.
            val motorway = MOTORWAY + LINK
            TownLook(
                color("land"),
                listOf(
                    AreaLayer("water", water),
                    AreaLayer("wood", color("park").copy(alpha = 0.4f)),
                    AreaLayer("park", color("park")),
                    BuildingLayer(color("building"), water, from = 12.0),
                    AreaLayer("pier", color("land")),
                    LineLayer(
                        FOOTBRIDGE,
                        color("land"),
                        width(1.2, 15.0 to 1.0, 17.0 to 4.0),
                        round,
                    ),
                    LineLayer(
                        PATHS,
                        water.copy(alpha = 0.9f),
                        width(1.2, 13.0 to 1.0, 20.0 to 10.0),
                        round,
                        dashes = 1.5f to 1.5f,
                    ),
                    LineLayer(
                        MINOR,
                        color("minor road").copy(alpha = 0.9f),
                        width(1.55, 13.0 to 1.8, 20.0 to 20.0),
                        round,
                    ),
                    LineLayer(main, edge, width(1.3, 10.0 to 3.0, 20.0 to 23.0)),
                    LineLayer(
                        main,
                        color("main road"),
                        width(1.3, 10.0 to 2.0, 20.0 to 20.0),
                        round,
                    ),
                    LineLayer(motorway, edge, width(1.4, 5.8 to 0.0, 6.0 to 3.0, 20.0 to 40.0)),
                    LineLayer(
                        motorway,
                        Color.Black,
                        width(1.4, 4.0 to 2.0, 6.0 to 1.3, 20.0 to 30.0),
                        round,
                    ),
                ),
            )
        }
    }
}
