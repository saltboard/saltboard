// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.ui.CompactLayout
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.art.CardDecoration
import io.github.saltboard.core.ui.art.LocalSurfArt
import io.github.saltboard.core.ui.art.MetricGlyph
import io.github.saltboard.core.ui.art.cardDecoration
import io.github.saltboard.core.ui.chart.SaltboardStackSegment
import io.github.saltboard.core.ui.chart.SaltboardStackedBar
import io.github.saltboard.core.ui.components.AutoSizeNumber
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.components.SaltboardHintCard
import io.github.saltboard.core.ui.components.SaltboardOpenGarminConnectButton
import io.github.saltboard.core.ui.components.TrendChevron
import io.github.saltboard.core.ui.components.durationText
import io.github.saltboard.core.ui.components.viewTrendClickable
import io.github.saltboard.core.ui.currentFontScale
import io.github.saltboard.core.ui.is24HourClock
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.metricNumber
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.core.ui.windowWidthDp
import kotlin.math.roundToInt

/**
 * Sleep card (docs/ux-home.md section 5.3): bed–wake times in the header, the duration with Garmin's sleep-need
 * line, the score on the right, the stage bar (totals, not chronology) with a 4-column legend and, on today's
 * evening, Garmin's sleep need for tonight. Taps open the Sleep detail. With Illustrations on, the
 * tonal night sky sits behind it ([sleepDecoration]); it is decorative, so TalkBack reads only
 * the card's content.
 */
@Composable
internal fun SleepCard(
    sleep: SleepModel,
    showTonight: Boolean = false,
    onOpen: (DetailMetric) -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val qualifier = sleepQualifier(sleep.qualifier)
    // Stage tones start from the fixed series teal, so they never go grey with a low-chroma wallpaper.
    val base = SaltboardTheme.colors.seriesSteps
    val stages = listOf(
        Triple(stringResource(R.string.today_sleep_stage_deep), sleep.deepSeconds, base),
        Triple(
            stringResource(R.string.today_sleep_stage_light),
            sleep.lightSeconds,
            lerp(base, colors.surface, 0.6f),
        ),
        Triple(
            stringResource(R.string.today_sleep_stage_rem),
            sleep.remSeconds,
            lerp(base, colors.surface, 0.35f),
        ),
        Triple(
            stringResource(R.string.today_sleep_stage_awake),
            sleep.awakeSeconds,
            SaltboardTheme.colors.seriesBattery,
        ),
    ).filter { it.second > 0 }
    val need = sleep.needMinutes
    val needLine = when {
        need == null -> null

        sleep.needMet == true -> stringResource(R.string.today_sleep_need_met, minutesText(need))

        else -> stringResource(
            R.string.today_sleep_need_short,
            minutesText(need),
            minutesText(sleep.needShortMinutes ?: 0),
        )
    }
    val is24Hour = is24HourClock()
    val tonight = sleep.tonightNeedMinutes?.takeIf { showTonight }?.let { need ->
        val bed = sleep.tonightBedtime
        if (bed == null) {
            stringResource(R.string.today_sleep_tonight, minutesText(need))
        } else {
            stringResource(
                R.string.today_sleep_tonight_bedtime,
                minutesText(need),
                Format.timeWindow(bed.start, bed.end, is24Hour),
            )
        }
    }
    val bedWake = if (sleep.bedtime != null && sleep.wake != null) {
        stringResource(
            R.string.today_sleep_bed_wake,
            Format.timeOfDay(sleep.bedtime, is24Hour),
            Format.timeOfDay(sleep.wake, is24Hour),
        )
    } else {
        null
    }
    val description = listOfNotNull(
        stringResource(R.string.today_sleep_card_a11y, Format.duration(sleep.sleepSeconds)),
        sleep.score?.let {
            "${stringResource(R.string.today_sleep_score)} ${Format.integer(it)}"
        },
        qualifier,
        needLine,
        stages.joinToString(", ") {
            "${it.first} ${shortDuration(it.second)}"
        }.takeIf { it.isNotEmpty() },
        tonight,
    ).joinToString(". ")
    SaltboardCard(
        modifier = Modifier.viewTrendClickable(MaterialTheme.shapes.large) {
            onOpen(DetailMetric.Sleep)
        },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                // The night sky (docs/ux-art.md §6.4): no inset, so the card keeps its size.
                .cardDecoration(
                    sleepDecoration(LocalSurfArt.current),
                    MaterialTheme.shapes.large,
                    colors.surfaceContainerLow,
                    SaltboardSpacing.cardPadding,
                )
                .padding(SaltboardSpacing.cardPadding)
                .semantics(mergeDescendants = true) { contentDescription = description },
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    MetricGlyph.Sleep.duo,
                    contentDescription = null,
                    tint = base,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(SaltboardSpacing.xs))
                Text(
                    stringResource(R.string.today_sleep_title),
                    style = MaterialTheme.typography.titleMedium,
                )
                if (bedWake != null) {
                    Spacer(Modifier.width(SaltboardSpacing.s))
                    Text(
                        bedWake,
                        style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                        color = colors.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.weight(1f))
                TrendChevron()
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
                ) {
                    val durationStyle = MaterialTheme.typography.displaySmall.metricNumber()
                    AutoSizeNumber(
                        durationText(sleep.sleepSeconds, durationStyle),
                        style = durationStyle,
                    )
                    if (needLine != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
                        ) {
                            // Met: a check in trendGood. Short: no icon, no warning colour; it states a fact (D5).
                            if (sleep.needMet == true) {
                                Icon(
                                    Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = SaltboardTheme.colors.trendGood,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            Text(
                                needLine,
                                style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                                color = colors.onSurfaceVariant,
                            )
                        }
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    if (sleep.score != null) {
                        Text(
                            Format.integer(sleep.score),
                            style = MaterialTheme.typography.headlineLarge.metricNumber(),
                        )
                        if (qualifier != null) {
                            Text(
                                stringResource(R.string.today_sleep_score_qualifier, qualifier),
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.onSurfaceVariant,
                            )
                        }
                    } else {
                        Text(
                            stringResource(R.string.today_sleep_no_score),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
            }
            if (stages.isNotEmpty()) {
                SaltboardStackedBar(
                    stages.map {
                        SaltboardStackSegment(it.second.toDouble(), it.third)
                    },
                )
                StageLegend(stages.map { Triple(it.first, shortDuration(it.second), it.third) })
            }
            if (tonight != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
                ) {
                    Icon(
                        Icons.Rounded.Bedtime,
                        contentDescription = null,
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        tonight,
                        style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/**
 * The Sleep card's decoration: the tonal night sky while Illustrations ("Surf art") is on, a plain
 * card otherwise (docs/ux-art.md §6.4).
 */
internal fun sleepDecoration(surfArt: Boolean): CardDecoration =
    if (surfArt) CardDecoration.NightSky else CardDecoration.None

@Composable
private fun sleepQualifier(key: String?): String? = when (key?.uppercase()) {
    "EXCELLENT" -> stringResource(R.string.today_sleep_excellent)
    "GOOD" -> stringResource(R.string.today_sleep_good)
    "FAIR" -> stringResource(R.string.today_sleep_fair)
    "POOR" -> stringResource(R.string.today_sleep_poor)
    else -> null
}

/**
 * Stage legend: equal columns, the word over the duration (4 × 1; 2 × 2 at large font scales and
 * on narrow phones, [CompactLayout.gridColumns]).
 */
@Composable
private fun StageLegend(items: List<Triple<String, String, Color>>) {
    val perRow = CompactLayout.gridColumns(4, windowWidthDp(), currentFontScale())
    val labelStyle = MaterialTheme.typography.labelMedium.copy(hyphens = Hyphens.Auto)
    Column(verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs)) {
        items.chunked(perRow).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { (label, value, color) ->
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(
                                    8.dp,
                                ).clip(MaterialTheme.shapes.extraSmall).background(color),
                            )
                            Spacer(Modifier.width(SaltboardSpacing.xs))
                            // Wraps (hyphenated) before it ellipsizes: "Бодрствование" in a quarter row.
                            Text(
                                label,
                                style = labelStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            value,
                            style = MaterialTheme.typography.labelLarge.tabularNumbers(),
                            modifier = Modifier.padding(
                                start =
                                    SaltboardSpacing.s + SaltboardSpacing.xxs,
                            ),
                            maxLines = 1,
                        )
                    }
                }
                repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/**
 * Today before noon without last night (docs/ux-home.md section 7, docs/ux-empty-states.md section
 * 4): the hint card's sleep variant, which opens Garmin Connect to sync.
 */
@Composable
internal fun SleepNotSyncedCard(onOpenGarminConnect: () -> Unit) {
    SaltboardHintCard(
        title = stringResource(R.string.hint_sleep_title),
        body = stringResource(R.string.today_sleep_not_synced),
        icon = Icons.Rounded.Bedtime,
    ) { SaltboardOpenGarminConnectButton(onOpenGarminConnect) }
}

/**
 * A 56 dp sleep card for a day with other data but no night (docs/ux-empty-states.md section 4):
 * moon, "Sleep", "No sleep recorded …" and a chevron to the Sleep detail. [isToday] picks "last
 * night".
 */
@Composable
internal fun NoSleepCard(isToday: Boolean, onOpen: (DetailMetric) -> Unit = {}) {
    SaltboardCard(
        modifier = Modifier.viewTrendClickable(MaterialTheme.shapes.large) {
            onOpen(DetailMetric.Sleep)
        },
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = SaltboardSpacing.cardPadding, vertical = SaltboardSpacing.xs)
                .semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
        ) {
            Icon(
                MetricGlyph.Sleep.mono,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            Text(
                stringResource(R.string.today_sleep_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                stringResource(
                    if (isToday) {
                        R.string.today_sleep_none_last_night
                    } else {
                        R.string.today_sleep_none_night
                    },
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TrendChevron()
        }
    }
}

/** Plain `7h 20m` for legends and lines. */
private fun shortDuration(seconds: Int): String {
    val totalMinutes = (seconds / 60.0).roundToInt()
    return Format.hoursMinutesText(totalMinutes / 60L, totalMinutes % 60L)
}

private fun minutesText(minutes: Int): String = shortDuration(minutes * 60)
