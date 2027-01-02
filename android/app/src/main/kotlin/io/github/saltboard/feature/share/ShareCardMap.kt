// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.saltboard.R
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.map.MapStyles
import io.github.saltboard.core.ui.map.spreadNumbers
import io.github.saltboard.core.ui.map.standInCredit
import io.github.saltboard.core.ui.theme.PartLines
import io.github.saltboard.core.ui.theme.SaltboardColors
import io.github.saltboard.core.ui.theme.SaltboardDarkExtendedColors
import io.github.saltboard.core.ui.theme.SaltboardLightExtendedColors
import io.github.saltboard.core.ui.theme.SaltboardTheme

/** Start marker green (design.md 6). */
private val START_GREEN = Color(0xFF1A6B3C)

/**
 * The map credit printed on a share image: the data and tile credits, then the ODbL reference on
 * its own line. An image cannot carry a link, so the OpenStreetMap attribution guidelines require
 * the URL openstreetmap.org/copyright to be printed (`docs/ux-activity-extras.md` §3.2).
 */
internal fun shareMapCredit(credit: String, licence: String): String = "$credit\n$licence"

/**
 * The credit of the map card: [shareMapCredit], or that of a QA render, whose map holds no map
 * data.
 */
@Composable
internal fun imageMapCredit(): String = standInCredit()?.onImage ?: shareMapCredit(
    stringResource(R.string.share_map_credit),
    stringResource(R.string.share_map_licence),
)

/** The text of [shareMapCredit]. */
internal val shareCreditStyle = TextStyle(
    fontSize = 22.sp,
    color = Color(0xFF2A3A40),
    textDirection = TextDirection.Ltr,
)

/** Space (px) between the left edge of the map card and the text of its credit. */
internal const val CREDIT_LEFT_PX = 30f

/**
 * Map card: 60 px corners, a 9 px white rim, the snapshot, the route on top and the OSM credit
 * (required). While there is no snapshot of this height, the card has the colour of the map's land
 * and the route where it will stand on the map; without map data there is no credit.
 */
@Composable
internal fun MapCard(model: ShareCardModel, modifier: Modifier) {
    val image = model.mapImage
    val bitmap = remember(image) { image?.bitmap?.asImageBitmap() }
    val corners = SaltboardTheme.corners
    val shape = corners.shape(60.dp)
    val color = activityColor(model)
    val measurer = rememberTextMeasurer()
    val credit = imageMapCredit()
    Box(modifier.clip(shape).border(9.dp, Color.White, shape)) {
        Canvas(Modifier.fillMaxSize()) {
            // The height of the card can be a frame ahead of the image.
            if (image == null || bitmap == null || image.cardHeightPx != size.height.toInt()) {
                drawRect(MapStyles.land(model.palette.darkMap))
                val route = model.tracks.routes.flatten()
                shareMapCamera(route, size.width.toInt(), size.height.toInt())?.let { camera ->
                    drawRoutes(model, color, camera, 1f, measurer)
                }
                return@Canvas
            }
            val scale = size.width / bitmap.width
            drawImage(
                bitmap,
                dstSize = IntSize(size.width.toInt(), (bitmap.height * scale).toInt()),
            )
            drawRoutes(model, color, image.camera, scale, measurer)
            val pad = 8f
            val x = CREDIT_LEFT_PX
            // Below the tracks (shareTrackHeight) or beside them (shareTrackLeft). Latin text:
            // always left to right, wrapped inside the card if it gets too long.
            val layout = measurer.measure(
                credit,
                shareCreditStyle,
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

/**
 * The route on the backdrop, no basemap: no street or coastline, so the place can't be recognised.
 */
@Composable
internal fun RouteOnly(model: ShareCardModel, modifier: Modifier) {
    val color = activityColor(model)
    val measurer = rememberTextMeasurer()
    Canvas(modifier) {
        val camera = MapCamera.fit(
            model.tracks.routes.flatten(),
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
    val routes = model.tracks.routes.map { route ->
        route.map { p -> camera.project(p).let { (x, y) -> Offset(x * scale, y * scale) } }
    }
    if (model.content.parts.isEmpty()) {
        drawRoute(routes.single(), color, model, camera, scale)
    } else {
        drawParts(routes, model.palette, measurer)
    }
}

/**
 * The tracks of joined sessions: each in its part's color and line style ([PartLines]) with its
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
        val dashes = PartLines.intervals(i, PART_LINE_PX)
        drawPath(path, palette.parts.of(i), style = roundStroke(PART_LINE_PX, dashes))
    }
    val starts = drawn.map { it.value.first() }
    spreadNumbers(starts, size.width, 2 * (NUMBER_RADIUS_PX + 4f)).forEachIndexed { n, center ->
        val index = drawn[n].index
        drawCircle(halo, NUMBER_RADIUS_PX + 4f, center)
        drawCircle(palette.parts.of(index), NUMBER_RADIUS_PX, center)
        val number = measurer.measure(Format.integer(index + 1), partNumberStyle(palette))
        val half = Offset(number.size.width / 2f, number.size.height / 2f)
        drawText(number, topLeft = center - half)
    }
}

/** Radius (px) of a part's number on the map. */
private const val NUMBER_RADIUS_PX = 22f

/** Width (px) of a part's track. */
private const val PART_LINE_PX = 10f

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
    model.tracks.runMarkers.forEach { i ->
        val p = model.content.runStarts.getOrNull(i) ?: return@forEach
        val (x, y) = camera.project(p)
        val center = Offset(x * scale, y * scale)
        drawCircle(Color.White, 22f, center)
        drawCircle(extendedColors(model).longest, 19f, center)
    }
}

private fun activityColor(model: ShareCardModel): Color =
    extendedColors(model).forActivity(ActivityGroup.fromTypeKey(model.content.typeKey))

/** The app's colors for the map of the image, which is dark in some styles. */
private fun extendedColors(model: ShareCardModel): SaltboardColors =
    if (model.palette.darkMap) SaltboardDarkExtendedColors else SaltboardLightExtendedColors
