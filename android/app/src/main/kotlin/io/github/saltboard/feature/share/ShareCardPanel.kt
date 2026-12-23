// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.saltboard.R
import io.github.saltboard.core.ui.DateSkeleton
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.activityTypeLabel
import io.github.saltboard.core.ui.art.MetricGlyph
import io.github.saltboard.core.ui.theme.SaltboardTheme

/** Height of a line of Roboto, in em: what the layout of the card is measured with. */
private const val LINE_EM = 1.172f

/**
 * The style of a text on the card. Every line is as tall as in Latin letters: the image has a fixed
 * size, and the taller fonts of Arabic would push the attribution out of it.
 */
internal fun cardText(
    fontSize: TextUnit,
    color: Color,
    fontWeight: FontWeight? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    fontFeatureSettings: String? = null,
) = TextStyle(
    fontSize = fontSize,
    color = color,
    fontWeight = fontWeight,
    letterSpacing = letterSpacing,
    fontFeatureSettings = fontFeatureSettings,
    lineHeight = LINE_EM.em,
    lineHeightStyle = LineHeightStyle(
        alignment = LineHeightStyle.Alignment.Center,
        trim = LineHeightStyle.Trim.None,
    ),
)

/** The sizes (px) of the text panel: the post, the story, and the story with room to spare. */
internal enum class SharePanelSize(val heroPx: Int, val gapPx: Int, val verticalPaddingPx: Int) {
    Compact(120, 18, 40),
    Regular(140, 22, 40),
    Large(180, 30, 54),
}

/**
 * Frosted text panel: overline, hero metric, three secondary metrics, then the parts of joined
 * sessions or the optional sweat line of a single activity.
 */
@Composable
internal fun TextPanel(
    model: ShareCardModel,
    size: SharePanelSize,
    onSwapMetric: ((Int) -> Unit)?,
) {
    val p = model.palette
    val c = model.content
    Column(
        Modifier
            .fillMaxWidth()
            .clip(SaltboardTheme.corners.shape(54.dp))
            .background(p.panel)
            .padding(horizontal = 54.dp, vertical = size.verticalPaddingPx.dp),
        verticalArrangement = Arrangement.spacedBy(size.gapPx.dp),
    ) {
        Overline(model)
        c.hero?.let { hero ->
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    hero.number,
                    style = cardText(
                        fontSize = size.heroPx.sp,
                        fontWeight = FontWeight.Bold,
                        color = p.ink,
                        fontFeatureSettings = "tnum",
                    ),
                    modifier = Modifier.alignByBaseline(),
                    maxLines = 1,
                )
                Text(
                    " " + metricUnit(hero),
                    style = cardText(fontSize = 48.sp, color = p.ink),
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
                            style = cardText(fontSize = 28.sp, color = p.inkSecondary),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            metric.number,
                            style = cardText(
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
                                style = cardText(fontSize = 26.sp, color = p.inkSecondary),
                                modifier = Modifier.alignByBaseline(),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
        if (c.parts.isNotEmpty()) PartsStrip(model, large = size == SharePanelSize.Large)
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
                    style = cardText(fontSize = 30.sp, color = p.inkSecondary),
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * "RUNNING · SUN 22 NOV" (+ " · DUBAI" with "Show place name"); never the start time. Joined
 * sessions have the longer "WAKESURF, 2 PARTS", so their date stands at the end of the line, where
 * a long sport cannot push it out.
 */
@Composable
private fun Overline(model: ShareCardModel) {
    val c = model.content
    val date = c.date?.let { Format.date(it, DateSkeleton.WEEKDAY_DAY_MONTH) }
    val title = shareTitle(c, model.showName)
    val place = c.place?.takeIf { model.showPlace }
    if (c.parts.isEmpty()) {
        OverlineText(listOfNotNull(title, date, place), model)
        return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        OverlineText(listOfNotNull(title, place), model, Modifier.weight(1f), maxLines = 2)
        OverlineText(listOfNotNull(date), model)
    }
}

/** [texts] in spaced capitals, on one line unless [maxLines] allows more. */
@Composable
private fun OverlineText(
    texts: List<String>,
    model: ShareCardModel,
    modifier: Modifier = Modifier,
    maxLines: Int = 1,
) {
    Text(
        texts.joinToString(" · ").uppercase(Format.locale()),
        style = cardText(
            fontSize = 30.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 4.sp,
            color = model.palette.ink,
        ),
        modifier = modifier,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

/**
 * What the image is called, on it and in the text sent with it: the sport, or the activity's name
 * when [showName] is on and there is one, and the number of joined sessions: "Wakesurf, 2 parts".
 */
@Composable
internal fun shareTitle(content: ShareContent, showName: Boolean): String {
    val title = content.name?.takeIf { showName } ?: activityTypeLabel(content.typeKey)
    val parts = content.parts.size
    if (parts == 0) return title
    return pluralStringResource(R.plurals.share_title_parts, parts, title, Format.integer(parts))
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
        ShareMetricKind.Pace500 -> R.string.act_stat_avg_split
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
internal fun AttributionPill(model: ShareCardModel) {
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
            style = cardText(fontSize = 28.sp, fontWeight = FontWeight.Medium, color = p.ink),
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
                style = cardText(fontSize = 36.sp, fontWeight = FontWeight.Bold, color = p.ink),
            )
            Text(source, style = cardText(fontSize = 26.sp, color = p.inkSecondary))
        }
        Spacer(Modifier.width(0.dp))
    }
}
