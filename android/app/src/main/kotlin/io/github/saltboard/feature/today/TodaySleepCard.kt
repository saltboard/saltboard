// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.ui.CompactLayout
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.art.MetricGlyph
import io.github.saltboard.core.ui.chart.SaltboardStackedBar
import io.github.saltboard.core.ui.components.AutoSizeNumber
import io.github.saltboard.core.ui.components.CardSkeleton
import io.github.saltboard.core.ui.components.HeaderDetail
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.components.SaltboardHintCard
import io.github.saltboard.core.ui.components.SaltboardOpenGarminConnectButton
import io.github.saltboard.core.ui.components.StatusLine
import io.github.saltboard.core.ui.components.TopicBadge
import io.github.saltboard.core.ui.components.TopicBadgeLargeSize
import io.github.saltboard.core.ui.components.TrendChevron
import io.github.saltboard.core.ui.components.WholeWordsText
import io.github.saltboard.core.ui.components.WideCardHeader
import io.github.saltboard.core.ui.components.durationText
import io.github.saltboard.core.ui.components.viewTrendClickable
import io.github.saltboard.core.ui.currentFontScale
import io.github.saltboard.core.ui.is24HourClock
import io.github.saltboard.core.ui.loadingText
import io.github.saltboard.core.ui.spokenDuration
import io.github.saltboard.core.ui.spokenList
import io.github.saltboard.core.ui.spokenParts
import io.github.saltboard.core.ui.spokenSentences
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.Topic
import io.github.saltboard.core.ui.theme.metricNumber
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.core.ui.windowWidthDp
import java.time.LocalTime

/**
 * The night on the purple block (docs/ux-home.md section 5.5): the time asleep, Garmin's word and
 * score in a chip, the stages as a bar (totals, not chronology) that adds up to the time asleep, and
 * one line of an insight rule when it says something. On today's evening Garmin's sleep need for
 * tonight stands last; the need of the shown night is in the Sleep detail, which a tap opens.
 *
 * @param isToday false names an earlier night "that night".
 * @param onOpen null = not tappable (the shape of the loading card).
 */
@Composable
internal fun SleepCard(
    sleep: SleepModel,
    onOpen: ((DetailMetric) -> Unit)?,
    modifier: Modifier = Modifier,
    isToday: Boolean = true,
    showTonight: Boolean = false,
    insight: Insight? = null,
) {
    val tone = SaltboardTheme.topics.of(Topic.Sleep).block
    val is24Hour = is24HourClock()
    val stages = sleep.stages
    val times = bedWakeText(sleep, is24Hour)
    val verdict = verdictText(sleep, isToday)
    val line = insight?.let { insightText(it) }
    val spoken = spokenSentences(
        spokenParts(stringResource(R.string.today_sleep_title), spokenMinutes(sleep.sleepMinutes)),
        times,
        verdict,
        stages.map { (stage, minutes) -> "${stage.label()} ${spokenMinutes(minutes)}" }
            .takeIf { it.isNotEmpty() }?.let { spokenList(it) },
        line,
        if (showTonight) tonightText(sleep, is24Hour) { spokenMinutes(it) } else null,
    )
    SaltboardCard(
        modifier
            .viewTrendClickable(
                MaterialTheme.shapes.large,
                onOpen?.let { open -> { open(DetailMetric.Sleep) } },
            )
            // After the click, which it would clear: the card is read once, in words.
            .clearAndSetSemantics { contentDescription = spoken },
        tone = tone,
    ) {
        Column(
            Modifier.padding(horizontal = SaltboardSpacing.m, vertical = SaltboardSpacing.s),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
        ) {
            SleepHeader(sleep.sleepSeconds, times, verdict)
            if (stages.isNotEmpty()) {
                SaltboardStackedBar(stageSegments(stages), height = 28.dp)
                StageLegend(stages)
            }
            if (line != null) StatusLine(line)
            if (showTonight) {
                tonightText(sleep, is24Hour) { minutesText(it) }?.let { TonightLine(it) }
            }
        }
    }
}

/**
 * The badge with "Sleep 10:57 PM – 6:04 AM" beside it and the time asleep under that, so the night
 * starts high on the first view of Today. Where the window is narrow for its text size, the time
 * asleep stands under the header, with the whole width of the card.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SleepHeader(sleepSeconds: Int, times: String?, verdict: String) {
    val tone = SaltboardTheme.topics.of(Topic.Sleep).block
    val title = stringResource(R.string.today_sleep_title)
    if (CompactLayout.tileForm(windowWidthDp(), currentFontScale()).ownRow) {
        WideCardHeader(
            topic = Topic.Sleep,
            glyph = MetricGlyph.Sleep,
            title = title,
            tone = tone,
            detail = times?.let { { HeaderDetail(it) } },
        )
        TimeAsleep(sleepSeconds, verdict)
        return
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
    ) {
        TopicBadge(Topic.Sleep, MetricGlyph.Sleep, size = TopicBadgeLargeSize)
        Column(Modifier.weight(1f)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                WholeWordsText(title, MaterialTheme.typography.titleMedium)
                if (times != null) HeaderDetail(times)
            }
            TimeAsleep(sleepSeconds, verdict)
        }
        TrendChevron(tint = tone.secondaryContent)
    }
}

/** The time asleep with the [verdict] at the end of its line, or under it where both do not fit. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TimeAsleep(sleepSeconds: Int, verdict: String) {
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        val style = MaterialTheme.typography.headlineLarge.metricNumber()
        AutoSizeNumber(durationText(sleepSeconds, style), style = style)
        VerdictChip(verdict)
    }
}

/**
 * Garmin's word and score on the page's colour, so it reads as a label and not as a button. One line
 * at 100 % font is a pill; a longer text takes more lines, clear of the corners ([ChipCorner]).
 */
@Composable
private fun VerdictChip(text: String) {
    WholeWordsText(
        text,
        MaterialTheme.typography.labelLarge.tabularNumbers(),
        Modifier
            .clip(SaltboardTheme.corners.shape(ChipCorner))
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = SaltboardSpacing.s, vertical = SaltboardSpacing.xxs),
        color = MaterialTheme.colorScheme.onSurface,
    )
}

/** Half the height of a one-line chip. It does not grow with the chip, or it would cut the text. */
internal val ChipCorner = 14.dp

@Composable
private fun TonightLine(text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
    ) {
        Icon(Icons.Rounded.Bedtime, contentDescription = null, Modifier.size(16.dp))
        StatusLine(text)
    }
}

/** `10:57 PM – 6:04 AM`; null when Garmin sends no times. */
@Composable
private fun bedWakeText(sleep: SleepModel, is24Hour: Boolean): String? {
    val bedtime = sleep.bedtime ?: return null
    val wake = sleep.wake ?: return null
    return stringResource(
        R.string.today_sleep_bed_wake,
        Format.timeOfDay(bedtime, is24Hour),
        Format.timeOfDay(wake, is24Hour),
    )
}

/** "Last night: Good 87", with what Garmin gives of the word and the score. */
@Composable
private fun verdictText(sleep: SleepModel, isToday: Boolean): String {
    val score = sleep.score?.let { Format.integer(it) }
        ?: return stringResource(R.string.today_sleep_no_score)
    val word = sleepQualifier(sleep.qualifier)
        ?: return stringResource(R.string.today_sleep_score_only, score)
    return stringResource(
        if (isToday) R.string.today_sleep_last_night else R.string.today_sleep_that_night,
        word,
        score,
    )
}

@Composable
private fun sleepQualifier(key: String?): String? = when (key?.uppercase()) {
    "EXCELLENT" -> stringResource(R.string.today_sleep_excellent)
    "GOOD" -> stringResource(R.string.today_sleep_good)
    "FAIR" -> stringResource(R.string.today_sleep_fair)
    "POOR" -> stringResource(R.string.today_sleep_poor)
    else -> null
}

/** Tonight's sleep need and bedtime window, written by [duration]; null without a need. */
@Composable
private fun tonightText(
    sleep: SleepModel,
    is24Hour: Boolean,
    duration: @Composable (Int) -> String,
): String? {
    val need = sleep.tonightNeedMinutes ?: return null
    val bed = sleep.tonightBedtime
        ?: return stringResource(R.string.today_sleep_tonight, duration(need))
    return stringResource(
        R.string.today_sleep_tonight_bedtime,
        duration(need),
        Format.timeWindow(bed.start, bed.end, is24Hour),
    )
}

/** [minutes] in words for TalkBack: "7 hours 16 minutes". */
@Composable
private fun spokenMinutes(minutes: Int): String = spokenDuration(minutes * 60.0)

/** The sleep card while its parts load, in its size. */
@Composable
internal fun SleepSkeleton(modifier: Modifier = Modifier) {
    CardSkeleton(
        label = loadingText(stringResource(R.string.today_sleep_title)),
        tone = SaltboardTheme.topics.of(Topic.Sleep).block,
        modifier = modifier,
        lines = 3,
    ) {
        SleepCard(UsualNight, onOpen = null)
    }
}

/** Usual values, for the size of the loading card. */
private val UsualNight = SleepModel(
    score = 80,
    qualifier = "GOOD",
    sleepSeconds = 7 * 3_600,
    deepSeconds = 90 * 60,
    lightSeconds = 230 * 60,
    remSeconds = 100 * 60,
    awakeSeconds = 20 * 60,
    bedtime = LocalTime.of(23, 0),
    wake = LocalTime.of(6, 20),
)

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
 * A low neutral card for a day with other data but no night (docs/ux-empty-states.md section 4):
 * "Sleep", "No sleep recorded …" and a chevron to the Sleep detail. [isToday] picks "last
 * night".
 */
@Composable
internal fun NoSleepCard(isToday: Boolean, onOpen: (DetailMetric) -> Unit = {}) {
    val quiet = SaltboardTheme.topics.neutral.secondaryContent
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
            TopicBadge(Topic.Sleep, MetricGlyph.Sleep, size = TopicBadgeLargeSize)
            Column(Modifier.weight(1f)) {
                WholeWordsText(
                    stringResource(R.string.today_sleep_title),
                    MaterialTheme.typography.titleMedium,
                )
                WholeWordsText(
                    stringResource(
                        if (isToday) {
                            R.string.today_sleep_none_last_night
                        } else {
                            R.string.today_sleep_none_night
                        },
                    ),
                    MaterialTheme.typography.bodyMedium,
                    color = quiet,
                )
            }
            TrendChevron(tint = quiet)
        }
    }
}
