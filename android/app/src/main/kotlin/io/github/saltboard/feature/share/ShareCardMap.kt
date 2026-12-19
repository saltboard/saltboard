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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.res.stringResource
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
            val points = model.route.map { p ->
                image.camera.project(p).let { (x, y) -> Offset(x * scale, y * scale) }
            }
            drawRoute(points, color, model, image.camera, scale)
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
    Canvas(modifier) {
        val camera =
            MapCamera.fit(model.route, size.width.toInt(), size.height.toInt(), padding = 0.08)
                ?: return@Canvas
        val points = model.route.map { camera.project(it).let { (x, y) -> Offset(x, y) } }
        drawRoute(points, color, model, camera, 1f)
    }
}

private fun DrawScope.drawRoute(
    points: List<Offset>,
    color: Color,
    model: ShareCardModel,
    camera: MapCamera,
    scale: Float,
) {
    if (points.size < 2) return
    val path = Path().apply {
        moveTo(points.first().x, points.first().y)
        points.drop(1).forEach { lineTo(it.x, it.y) }
    }
    drawPath(
        path,
        Color.White.copy(alpha = 0.85f),
        style = Stroke(width = 20f, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    drawPath(
        path,
        color,
        style = Stroke(width = 11f, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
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
