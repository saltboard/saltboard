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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.saltboard.R
import io.github.saltboard.core.ui.DateSkeleton
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.art.MetricGlyph
import io.github.saltboard.core.ui.theme.SaltboardTheme

/** Frosted text panel: overline, hero metric, three secondary metrics and the optional sweat line. */
@Composable
internal fun TextPanel(model: ShareCardModel, story: Boolean, onSwapMetric: ((Int) -> Unit)?) {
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
