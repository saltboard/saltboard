// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.saltboard.R
import io.github.saltboard.core.ui.DateSkeleton
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.art.MetricGlyph
import io.github.saltboard.core.ui.art.SceneSetting
import io.github.saltboard.core.ui.art.SportArtBackdrop
import io.github.saltboard.core.ui.art.SportMotif
import io.github.saltboard.core.ui.art.sportSubject
import io.github.saltboard.core.ui.theme.ActivityGroup
import io.github.saltboard.core.ui.theme.SaltboardDarkExtendedColors
import io.github.saltboard.core.ui.theme.SaltboardLightExtendedColors
import io.github.saltboard.core.ui.theme.SaltboardTheme

/*
 * The share image (docs/ux-activity-extras.md 3.2), laid out in image pixels: the content runs with a density of 1,
 * so 1 dp = 1 sp = 1 px of the 1080 px wide PNG on every phone. The same composable is the live preview (scaled
 * down by the screen) and the rendered file.
 */

/** Everything the card draws, resolved by the screen. */
class ShareCardModel(
    val content: ShareContent,
    val format: ShareFormat,
    val palette: SharePalette,
    val mapMode: ShareMapMode,
    /** The privacy-trimmed track (or the whole one when "Hide start and end" is off). */
    val route: List<LatLon>,
    /** Indexes into [ShareContent.runStarts] that may be drawn (outside the trimmed ends). */
    val runMarkers: List<Int>,
    val mapImage: ShareMapImage?,
    val showPlace: Boolean,
    val secondary: List<ShareMetric>,
    /** The sweat line ("1,085 ml sweat" with the coconut icon), shown with "Surf art" on. */
    val showSweat: Boolean,
    /** The sport scene of the backdrop ([shareScene]); null draws the generic surf backdrop. */
    val scene: SportMotif? = null,
    /** How [scene] is painted for the chosen style. */
    val sceneTint: ShareSceneTint = ShareSceneTint(dark = false, wash = null),
    /** Where [scene] is set (docs/ux-art.md §7); tropical in "Surf mode". */
    val sceneSetting: SceneSetting = SceneSetting.Tropical,
    /** "Show Saltboard": the app icon and name in the pill; the Garmin line always stays. */
    val showBrand: Boolean = true,
) {
    /**
     * This card in [format], for the preview's other page while swiping. The map image is drawn for
     * the chosen format only, so the other format shows the card without it, as it does right after
     * switching until its own image arrives.
     */
    fun inFormat(format: ShareFormat): ShareCardModel = if (format == this.format) {
        this
    } else {
        ShareCardModel(
            content = content,
            format = format,
            palette = palette,
            mapMode = mapMode,
            route = route,
            runMarkers = runMarkers,
            mapImage = null,
            showPlace = showPlace,
            secondary = secondary,
            showSweat = showSweat,
            scene = scene,
            sceneTint = sceneTint,
            sceneSetting = sceneSetting,
            showBrand = showBrand,
        )
    }
}

/** Test tags of the text panel and the attribution pill (the share-image previews measure them). */
const val SHARE_PANEL_TAG = "share-panel"
const val SHARE_PILL_TAG = "share-pill"

/** Start marker green (design.md 6) and the run-number amber of the wakesurf map. */
private val START_GREEN = Color(0xFF1A6B3C)
private val RUN_AMBER = Color(0xFFE38A00)

/** The whole image at its pixel size; [onSwapMetric] (preview only) swaps a secondary metric on tap. */
@Composable
fun ShareCard(
    model: ShareCardModel,
    modifier: Modifier = Modifier,
    onSwapMetric: ((Int) -> Unit)? = null,
) {
    CompositionLocalProvider(LocalDensity provides Density(1f, 1f)) {
        val f = model.format
        val story = f == ShareFormat.Story
        val side = if (story) 66 else 48
        // The panel's top and the pill's bottom (px, in the image), measured after layout: the
        // scene keeps its subject clear of them (shareScenePlacement).
        var cardCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
        var panelTop by remember { mutableStateOf<Float?>(null) }
        var pillBottom by remember { mutableStateOf<Float?>(null) }
        Box(
            modifier
                .size(f.widthPx.dp, f.heightPx.dp)
                // The scene is wider than the image; clip it so the preview shows exactly what
                // the exported PNG holds (no palm beside the card).
                .clipToBounds()
                .onGloballyPositioned { cardCoords = it },
        ) {
            val scene = model.scene
            if (scene != null) {
                // The activity's own scene; the map or route keeps the top (shareSceneBand), and
                // the subject group stays whole and centred in the free band.
                val mapShown = shareMapShown(
                    model.mapMode,
                    model.mapImage != null,
                    model.route.size,
                )
                val free = panelTop?.let { top ->
                    pillBottom?.let { bottom -> shareFreeBand(f, mapShown, top, bottom) }
                }
                val place = shareScenePlacement(f, mapShown, sportSubject(scene), free)
                SportArtBackdrop(
                    motif = scene,
                    dark = model.sceneTint.dark,
                    bandTop = place.top,
                    bandBottom = place.bottom,
                    modifier = Modifier.fillMaxSize(),
                    wash = model.sceneTint.wash?.let { Color(it) },
                    setting = model.sceneSetting,
                    centerX = place.centerX,
                )
            } else {
                ShareBackdrop(
                    model.palette,
                    Modifier.fillMaxSize(),
                    horizon = if (story) 0.34f else 0.42f,
                )
            }
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(
                        start = side.dp,
                        end = side.dp,
                        top = (
                            f.safeTopPx +
                                if (story) 40 else 48
                            ).dp,
                        bottom = (f.safeBottomPx + 40).dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(if (story) 30.dp else 26.dp),
            ) {
                val mapHeight = if (story) 500 else 520
                when {
                    model.mapMode == ShareMapMode.Map && model.mapImage != null -> MapCard(
                        model,
                        mapHeight,
                    )

                    model.mapMode != ShareMapMode.None && model.route.size >= 2 ->
                        RouteOnly(model, Modifier.fillMaxWidth().height(mapHeight.dp))

                    else -> Spacer(Modifier.height(if (story) 420.dp else 400.dp))
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .testTag(SHARE_PANEL_TAG)
                        .onGloballyPositioned { c ->
                            panelTop = cardCoords?.localBoundingBoxOf(c)?.top
                        },
                ) { TextPanel(model, story, onSwapMetric) }
                Box(
                    Modifier
                        .testTag(SHARE_PILL_TAG)
                        .onGloballyPositioned { c ->
                            pillBottom = cardCoords?.localBoundingBoxOf(c)?.bottom
                        },
                ) { AttributionPill(model) }
            }
        }
    }
}

private fun activityColor(model: ShareCardModel): Color {
    val colors = if (model.palette.darkMap) SaltboardDarkExtendedColors else SaltboardLightExtendedColors
    return colors.forActivity(ActivityGroup.fromTypeKey(model.content.typeKey))
}

/**
 * The map credit printed on a share image: the data and tile credits, then the ODbL reference on
 * its own line. An image cannot carry a link, so the OpenStreetMap attribution guidelines require
 * the URL openstreetmap.org/copyright to be printed (`docs/ux-activity-extras.md` §3.2).
 */
internal fun shareMapCredit(credit: String, licence: String): String = "$credit\n$licence"

/** Map card: 60 px corners, a 9 px white rim, the snapshot, the route on top and the OSM credit (required). */
@Composable
private fun MapCard(model: ShareCardModel, heightPx: Int) {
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
private fun RouteOnly(model: ShareCardModel, modifier: Modifier) {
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

/** Frosted text panel: overline, hero metric, three secondary metrics and the optional sweat line. */
@Composable
private fun TextPanel(model: ShareCardModel, story: Boolean, onSwapMetric: ((Int) -> Unit)?) {
    val p = model.palette
    val c = model.content
    Column(
        Modifier
            .fillMaxWidth()
            .clip(SaltboardTheme.corners.shape(54.dp))
            .background(p.panel)
            .padding(horizontal = 54.dp, vertical = 40.dp),
        verticalArrangement = Arrangement.spacedBy(if (story) 22.dp else 18.dp),
    ) {
        Text(
            overline(model),
            style = TextStyle(
                fontSize = 30.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 4.sp,
                color = p.ink,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        c.hero?.let { hero ->
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    hero.number,
                    style = TextStyle(
                        fontSize = (if (story) 140 else 120).sp,
                        fontWeight = FontWeight.Bold,
                        color = p.ink,
                        fontFeatureSettings = "tnum",
                    ),
                    modifier = Modifier.alignByBaseline(),
                    maxLines = 1,
                )
                Text(
                    " " + metricUnit(hero),
                    style = TextStyle(fontSize = 48.sp, color = p.ink),
                    modifier = Modifier.alignByBaseline(),
                    maxLines = 1,
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            model.secondary.forEachIndexed { slot, metric ->
                Column(
                    Modifier
                        .weight(1f)
                        .then(
                            if (onSwapMetric !=
                                null
                            ) {
                                Modifier.clickable(interactionSource = null, indication = null) {
                                    onSwapMetric(slot)
                                }
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    // The metric icon (design.md 10.1) before the label, in the label's ink.
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            metric.kind.glyph.mono,
                            contentDescription = null,
                            tint = p.inkSecondary,
                            modifier = Modifier.size(32.dp),
                        )
                        Text(
                            metricLabel(metric.kind),
                            style = TextStyle(fontSize = 28.sp, color = p.inkSecondary),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            metric.number,
                            style = TextStyle(
                                fontSize = 56.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = p.ink,
                                fontFeatureSettings = "tnum",
                            ),
                            modifier = Modifier.alignByBaseline(),
                            maxLines = 1,
                        )
                        val unit = metricUnit(metric)
                        if (unit.isNotEmpty()) {
                            Text(
                                " $unit",
                                style = TextStyle(fontSize = 26.sp, color = p.inkSecondary),
                                modifier = Modifier.alignByBaseline(),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
        val sweat = c.sweatMl
        if (model.showSweat && sweat != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Icon(
                    MetricGlyph.SweatLoss.mono,
                    contentDescription = null,
                    tint = p.inkSecondary,
                    modifier = Modifier.size(40.dp),
                )
                Text(
                    stringResource(
                        R.string.share_sweat_line,
                        Format.volumeMeasure(sweat, c.units).text,
                    ),
                    style = TextStyle(fontSize = 30.sp, color = p.inkSecondary),
                    maxLines = 1,
                )
            }
        }
    }
}

/** "MORNING RUN · SUN 22 NOV" (+ " · DUBAI" with "Show place name"); never the start time. */
@Composable
private fun overline(model: ShareCardModel): String {
    val c = model.content
    val date = c.date?.let { Format.date(it, DateSkeleton.WEEKDAY_DAY_MONTH) }
    val title = c.title?.takeIf { it.isNotBlank() } ?: stringResource(R.string.activity_title)
    return listOfNotNull(title, date, c.place?.takeIf { model.showPlace })
        .joinToString(" · ")
        .uppercase(Format.locale())
}

/** The unit after a number: the symbol, or a word for counts ("waves"). */
@Composable
fun metricUnit(metric: ShareMetric): String = when (metric.kind) {
    ShareMetricKind.Waves -> pluralStringResource(
        R.plurals.share_unit_waves,
        metric.count,
        metric.count,
    )

    else -> metric.unit
}

@Composable
fun metricLabel(kind: ShareMetricKind): String = stringResource(
    when (kind) {
        ShareMetricKind.Distance -> R.string.act_stat_distance
        ShareMetricKind.Duration -> R.string.share_metric_time
        ShareMetricKind.AvgPace -> R.string.act_stat_avg_pace
        ShareMetricKind.AvgSpeed -> R.string.act_stat_avg_speed
        ShareMetricKind.AvgHr -> R.string.act_stat_avg_hr
        ShareMetricKind.MaxHr -> R.string.act_stat_max_hr
        ShareMetricKind.ElevGain -> R.string.act_stat_elevation_gain
        ShareMetricKind.Calories -> R.string.act_stat_calories
        ShareMetricKind.Pace100 -> R.string.share_metric_pace_100
        ShareMetricKind.Intervals -> R.string.act_intervals_title
        ShareMetricKind.Waves -> R.string.share_metric_waves
        ShareMetricKind.LongestWave -> R.string.share_metric_longest_wave
        ShareMetricKind.MaxSpeed -> R.string.act_stat_max_speed
        ShareMetricKind.OnTheWater -> R.string.share_metric_on_the_water
    },
)

/**
 * Frosted pill: the app icon, "Saltboard" and "Data from Garmin [model]" (attribution rule,
 * AGENTS.md). With "Show Saltboard" off only the Garmin line is left ([ShareAttribution]): it is
 * required on every shared image.
 */
@Composable
private fun AttributionPill(model: ShareCardModel) {
    val p = model.palette
    val attribution = ShareAttribution(
        showBrand = model.showBrand,
        source = ShareSource.of(model.content.notFromGarmin, model.content.deviceModel),
    )
    val source = when (val src = attribution.source) {
        ShareSource.GarminConnect -> stringResource(R.string.source_garmin_connect)
        is ShareSource.GarminDevice -> stringResource(R.string.source_garmin_device, src.model)
        ShareSource.Garmin -> stringResource(R.string.source_garmin)
    }
    if (!attribution.showBrand) {
        Text(
            source,
            style = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Medium, color = p.ink),
            modifier = Modifier
                .wrapContentWidth()
                .clip(SaltboardTheme.corners.capsule)
                .background(p.panel)
                .padding(
                    horizontal = PILL_TEXT_ONLY_HORIZONTAL_PX.dp,
                    vertical = PILL_VERTICAL_PX.dp,
                ),
        )
        return
    }
    Row(
        Modifier
            .wrapContentWidth()
            .clip(SaltboardTheme.corners.capsule)
            .background(p.panel)
            .padding(
                start = pillIconStartPadding().dp,
                end = 40.dp,
                top = PILL_VERTICAL_PX.dp,
                bottom = PILL_VERTICAL_PX.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        val iconShape = SaltboardTheme.corners.shape(PILL_ICON_CORNER_PX.dp)
        Box(Modifier.size(PILL_ICON_PX.dp).clip(iconShape)) {
            Image(
                painterResource(R.drawable.ic_launcher_background),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
            )
            // The adaptive foreground is drawn for a 108 unit canvas with a 72 unit visible part: zoom in 1.5x.
            Image(
                painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = null,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    scaleX = 1.5f
                    scaleY = 1.5f
                },
            )
        }
        Column {
            Text(
                stringResource(R.string.app_wordmark),
                style = TextStyle(fontSize = 36.sp, fontWeight = FontWeight.Bold, color = p.ink),
            )
            Text(source, style = TextStyle(fontSize = 26.sp, color = p.inkSecondary))
        }
        Spacer(Modifier.width(0.dp))
    }
}
