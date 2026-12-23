// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.saltboard.R
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.theme.SaltboardDarkExtendedColors
import io.github.saltboard.core.ui.theme.SaltboardLightExtendedColors
import io.github.saltboard.core.ui.theme.SaltboardTheme

/** Start marker green (design.md 6) and the run-number amber of the wakesurf map. */
private val START_GREEN = Color(0xFF1A6B3C)

private val RUN_AMBER = Color(0xFFE38A00)

/**
 * The map credit printed on a share image: the data and tile credits, then the ODbL reference on
 * its own line. An image cannot carry a link, so the OpenStreetMap attribution guidelines require
 * the URL openstreetmap.org/copyright to be printed (`docs/ux-activity-extras.md` §3.2).
 */
internal fun shareMapCredit(credit: String, licence: String): String = "$credit\n$licence"

/** Map card: 60 px corners, a 9 px white rim, the snapshot, the route on top and the OSM credit (required). */
@Composable
internal fun MapCard(model: ShareCardModel, heightPx: Int) {
    val image = model.mapImage ?: return
    val bitmap = remember(image) { image.bitmap.asImageBitmap() }
    val corners = SaltboardTheme.corners
    val shape = corners.shape(60.dp)
    val color = activityColor(model)
    val measurer = rememberTextMeasurer()
    val credit = shareMapCredit(
        stringResource(R.string.share_map_credit),
        stringResource(R.string.share_map_licence),
    )
    Box(
        Modifier
            .fillMaxWidth()
            .height(heightPx.dp)
            .clip(shape)
            .border(9.dp, Color.White, shape),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val scale = size.width / bitmap.width
            val srcHeight = (size.height / scale).toInt().coerceAtMost(bitmap.height)
            drawImage(
                bitmap,
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(bitmap.width, srcHeight),
                dstSize = IntSize(size.width.toInt(), (srcHeight * scale).toInt()),
            )
            drawRoutes(model, color, image.camera, scale, measurer)
            val pad = 8f
            val x = 30f
            // The credit is Latin text: always left to right, wrapped inside the card if it gets too long.
            val layout = measurer.measure(
                credit,
                TextStyle(
                    fontSize = 22.sp,
                    color = Color(0xFF2A3A40),
                    textDirection = TextDirection.Ltr,
                ),
                constraints = Constraints(maxWidth = (size.width - 2 * x).toInt().coerceAtLeast(0)),
            )
            val y = size.height - layout.size.height - 30f
            corners.fillRoundRect(
                this,
                Color.White.copy(alpha = 0.8f),
                topLeft = Offset(x - pad, y - pad / 2),
                size = Size(layout.size.width + 2 * pad, layout.size.height + pad),
                radius = 8f,
            )
            drawText(layout, topLeft = Offset(x, y))
        }
    }
}

/** The route on the backdrop, no basemap: no street or coastline, so the place can't be recognised. */
@Composable
internal fun RouteOnly(model: ShareCardModel, modifier: Modifier) {
    val color = activityColor(model)
    val measurer = rememberTextMeasurer()
    Canvas(modifier) {
        val camera = MapCamera.fit(
            model.routes.flatten(),
            size.width.toInt(),
            size.height.toInt(),
            padding = 0.08,
        ) ?: return@Canvas
        drawRoutes(model, color, camera, 1f, measurer)
    }
}

/**
 * The track of one activity in its sport's [color], or one track per joined session. The sessions'
 * tracks are drawn one by one, so no line crosses a break.
 */
private fun DrawScope.drawRoutes(
    model: ShareCardModel,
    color: Color,
    camera: MapCamera,
    scale: Float,
    measurer: TextMeasurer,
) {
    val routes = model.routes.map { route ->
        route.map { p -> camera.project(p).let { (x, y) -> Offset(x * scale, y * scale) } }
    }
    if (model.content.parts.isEmpty()) {
        drawRoute(routes.single(), color, model, camera, scale)
    } else {
        drawParts(routes, model.palette, measurer)
    }
}

/**
 * The tracks of joined sessions: each in its part's color and line style ([PART_DASHES]) with its
 * number where it starts. Without color the styles and numbers still tell the parts apart. The
 * numbers come last, side by side when parts start at the same spot ([spreadNumbers]).
 */
private fun DrawScope.drawParts(
    routes: List<List<Offset>>,
    palette: SharePalette,
    measurer: TextMeasurer,
) {
    val drawn = routes.withIndex().filter { it.value.size >= 2 }
    val halo = if (palette.darkMap) Color(0xFF0E1C26) else Color.White
    drawn.forEach { (i, points) ->
        val path = polyline(points)
        drawPath(path, halo.copy(alpha = 0.85f), style = roundStroke(20f))
        val dashes = PART_DASHES[i % PART_DASHES.size]
        drawPath(path, palette.partColor(i), style = roundStroke(10f, dashes))
    }
    val starts = drawn.map { it.value.first() }
    spreadNumbers(starts, size.width).forEachIndexed { n, center ->
        val index = drawn[n].index
        drawCircle(halo, NUMBER_RADIUS_PX + 4f, center)
        drawCircle(palette.partColor(index), NUMBER_RADIUS_PX, center)
        val number = measurer.measure(Format.integer(index + 1), partNumberStyle(palette))
        val half = Offset(number.size.width / 2f, number.size.height / 2f)
        drawText(number, topLeft = center - half)
    }
}

/** Radius (px) of a part's number on the map. */
private const val NUMBER_RADIUS_PX = 22f

/** Solid, dashed, dotted, dash and dot; from the fifth part on they repeat. */
private val PART_DASHES: List<FloatArray?> = listOf(
    null,
    floatArrayOf(26f, 22f),
    floatArrayOf(1f, 20f),
    floatArrayOf(30f, 20f, 1f, 20f),
)

/**
 * The centers of the parts' numbers for tracks that begin at [starts], on a map [width] px wide: a
 * number that would cover an earlier one moves aside until it is free, to the right or, at the
 * map's edge, to the left.
 */
internal fun spreadNumbers(starts: List<Offset>, width: Float): List<Offset> {
    val step = 2 * (NUMBER_RADIUS_PX + 4f)
    val placed = mutableListOf<Offset>()
    starts.forEach { start ->
        fun free(at: Offset) = placed.none { (it - at).getDistance() < step }
        val right = generateSequence(start) { it + Offset(step / 2, 0f) }
            .takeWhile { it.x <= width - step / 2 }
        val left = generateSequence(start) { it - Offset(step / 2, 0f) }
            .takeWhile { it.x >= step / 2 }
        placed += (right + left).firstOrNull(::free) ?: start
    }
    return placed
}

private fun polyline(points: List<Offset>): Path = Path().apply {
    moveTo(points.first().x, points.first().y)
    points.drop(1).forEach { lineTo(it.x, it.y) }
}

private fun roundStroke(width: Float, dashes: FloatArray? = null) = Stroke(
    width = width,
    cap = StrokeCap.Round,
    join = StrokeJoin.Round,
    pathEffect = dashes?.let { PathEffect.dashPathEffect(it) },
)

private fun DrawScope.drawRoute(
    points: List<Offset>,
    color: Color,
    model: ShareCardModel,
    camera: MapCamera,
    scale: Float,
) {
    if (points.size < 2) return
    val path = polyline(points)
    drawPath(path, Color.White.copy(alpha = 0.85f), style = roundStroke(20f))
    drawPath(path, color, style = roundStroke(11f))
    // Finish flag (checkered disc) first, then the start dot on top for loops.
    val end = points.last()
    drawCircle(Color.White, 17f, end)
    clipPath(Path().apply { addOval(androidx.compose.ui.geometry.Rect(end, 14f)) }) {
        val cell = 7f
        for (r in -2 until 2) {
            for (c in -2 until 2) {
                drawRect(
                    if ((r + c) % 2 == 0) Color.Black else Color.White,
                    topLeft = Offset(end.x + c * cell, end.y + r * cell),
                    size = Size(cell, cell),
                )
            }
        }
    }
    drawCircle(Color.White, 16f, points.first())
    drawCircle(START_GREEN, 12f, points.first())
    // Wakesurf run numbers on amber discs.
    model.runMarkers.forEach { i ->
        val p = model.content.runStarts.getOrNull(i) ?: return@forEach
        val (x, y) = camera.project(p)
        val center = Offset(x * scale, y * scale)
        drawCircle(Color.White, 22f, center)
        drawCircle(RUN_AMBER, 19f, center)
    }
}

private fun activityColor(model: ShareCardModel): Color {
    val colors = if (model.palette.darkMap) SaltboardDarkExtendedColors else SaltboardLightExtendedColors
    return colors.forActivity(ActivityGroup.fromTypeKey(model.content.typeKey))
}
