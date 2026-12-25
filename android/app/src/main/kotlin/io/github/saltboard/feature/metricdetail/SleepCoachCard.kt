// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.metric.CoachNight
import io.github.saltboard.core.metric.SleepAlignmentStatus
import io.github.saltboard.core.metric.SleepCoach
import io.github.saltboard.core.metric.SleepNeedNote
import io.github.saltboard.core.metric.SleepTiming
import io.github.saltboard.core.ui.Bidi
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.components.SaltboardShape
import io.github.saltboard.core.ui.components.saltboardIconButtonShapes
import io.github.saltboard.core.ui.components.saltboardShape
import io.github.saltboard.core.ui.is24HourClock
import io.github.saltboard.core.ui.spokenDuration
import io.github.saltboard.core.ui.spokenSentences
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.metricNumber
import io.github.saltboard.core.ui.theme.saltboardSheetShape
import io.github.saltboard.core.ui.theme.tabularNumbers
import java.time.LocalDate
import kotlin.math.abs

/**
 * Garmin Sleep Coach card on the Sleep detail (docs/ux-sleep-coach.md): Garmin's sleep need for
 * the night with the change against the baseline, Garmin's suggested bedtime window (in the
 * phone's 12/24-hour setting), why Garmin adjusted the need, and the last sleep's timing check.
 * Everything is labelled as Garmin's; the ⓘ sheet explains the figures.
 *
 * @param date the shown day, for the "Night to ‹date›" label of past days.
 */
@Composable
internal fun SleepCoachCard(coach: SleepCoach, date: LocalDate) {
    val colors = MaterialTheme.colorScheme
    val is24Hour = is24HourClock()
    var showInfo by rememberSaveable { mutableStateOf(false) }
    val needText = Format.duration(coach.needMinutes * 60)
    val baselineLine = baselineText(coach)
    val bedtime = coach.bedtime?.let { Format.timeWindow(it.start, it.end, is24Hour) }
    val bedtimeLine = bedtime?.let {
        stringResource(R.string.sleep_coach_bedtime, Bidi.inSentence(it))
    }
    val timingLine = coach.timing?.let { stringResource(it.status.textRes()) }
    val nightLabel = when (coach.night) {
        CoachNight.Tonight -> stringResource(R.string.sleep_coach_tonight)
        CoachNight.LastNight -> stringResource(R.string.sleep_coach_last_night)
        CoachNight.ShownDay -> stringResource(R.string.sleep_coach_night_to, Format.date(date))
    }
    val reasons = coach.reasons.map { stringResource(it.textRes()) }
    val needLabel = stringResource(R.string.sleep_coach_need_label)
    // Garmin's times in words: TalkBack reads only this for the figures below the title.
    val spoken = spokenSentences(
        listOfNotNull(
            nightLabel,
            "$needLabel ${spokenDuration(coach.needMinutes * 60.0)}",
            spokenBaselineText(coach),
            bedtime?.let { stringResource(R.string.sleep_coach_bedtime, it) },
        ) + reasons + listOfNotNull(timingLine),
    )
    SaltboardCard {
        Column(
            Modifier.padding(SaltboardSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CoachGlyph()
                Column(
                    Modifier
                        .weight(1f)
                        .padding(start = SaltboardSpacing.s)
                        .semantics { heading() },
                ) {
                    Text(
                        stringResource(R.string.sleep_coach_title),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        nightLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { showInfo = true }, shapes = saltboardIconButtonShapes()) {
                    Icon(
                        Icons.Outlined.Info,
                        contentDescription = stringResource(R.string.sleep_coach_info),
                    )
                }
            }
            Column(
                Modifier.clearAndSetSemantics { contentDescription = spoken },
                verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.numberToLabel)) {
                    Text(
                        needLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant,
                    )
                    Text(needText, style = MaterialTheme.typography.displaySmall.metricNumber())
                    if (baselineLine != null) {
                        Text(
                            baselineLine,
                            style = MaterialTheme.typography.labelLarge.tabularNumbers(),
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
                if (bedtimeLine != null) BedtimePill(bedtimeLine)
                reasons.forEach { reason ->
                    Text("• $reason", style = MaterialTheme.typography.bodyMedium)
                }
                coach.timing?.let { TimingLine(it.status, stringResource(it.status.textRes())) }
            }
        }
    }
    if (showInfo) SleepCoachInfoSheet(coach.timing, is24Hour) { showInfo = false }
}

/**
 * The need against the baseline ("−20m vs your baseline 8h 00m"), or that they are the same;
 * null without a baseline.
 */
@Composable
private fun baselineText(coach: SleepCoach): String? {
    val baseline = coach.baselineMinutes?.let { Bidi.inSentence(Format.duration(it * 60)) }
        ?: return null
    val delta = coach.deltaMinutes ?: 0
    if (delta == 0) return stringResource(R.string.sleep_coach_same_as_baseline, baseline)
    val signed = Bidi.inSentence(Format.signedMinutes(delta))
    return stringResource(R.string.sleep_coach_vs_baseline, signed, baseline)
}

/** [baselineText] for TalkBack: "20 minutes less than your baseline of 8 hours", without a sign. */
@Composable
private fun spokenBaselineText(coach: SleepCoach): String? {
    val baseline = coach.baselineMinutes?.let { spokenDuration(it * 60.0) } ?: return null
    val delta = coach.deltaMinutes ?: 0
    if (delta == 0) return stringResource(R.string.sleep_coach_same_as_baseline, baseline)
    return stringResource(
        if (delta > 0) {
            R.string.sleep_coach_above_baseline_spoken
        } else {
            R.string.sleep_coach_below_baseline_spoken
        },
        spokenDuration(abs(delta) * 60.0),
        baseline,
    )
}

/** The moon in a 16 % tint of the sleep series colour, clipped to the M3E `Cookie9Sided`. */
@Composable
private fun CoachGlyph() {
    val tint = SaltboardTheme.colors.seriesSteps
    Box(
        Modifier
            .size(40.dp)
            .clip(saltboardShape(SaltboardShape.Cookie9))
            .background(tint.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.Bedtime, contentDescription = null, tint = tint)
    }
}

/** Garmin's bedtime window on a tonal pill: the one time the card asks the reader to notice. */
@Composable
private fun BedtimePill(text: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .padding(horizontal = SaltboardSpacing.s, vertical = SaltboardSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
    ) {
        Icon(
            Icons.Rounded.Schedule,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text,
            style = MaterialTheme.typography.titleSmall.tabularNumbers(),
            color = MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }
}

/** The timing check: a check in `trendGood` when aligned; no warning colour otherwise (a fact). */
@Composable
private fun TimingLine(status: SleepAlignmentStatus, text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
    ) {
        if (status == SleepAlignmentStatus.Aligned) {
            Icon(
                Icons.Rounded.Check,
                contentDescription = null,
                tint = SaltboardTheme.colors.trendGood,
                modifier = Modifier.size(16.dp),
            )
        }
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** What Garmin's figures mean, with the optimal sleep window and midpoints of the timing check. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SleepCoachInfoSheet(timing: SleepTiming?, is24Hour: Boolean, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = saltboardSheetShape(),
    ) {
        Column(
            Modifier.padding(horizontal = SaltboardSpacing.l).padding(bottom = SaltboardSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
        ) {
            val body = MaterialTheme.typography.bodyLarge
            Text(
                stringResource(R.string.sleep_coach_title),
                style = MaterialTheme.typography.titleLarge,
            )
            Text(stringResource(R.string.metric_about_sleep_need), style = body)
            Text(stringResource(R.string.sleep_coach_info_baseline), style = body)
            Text(stringResource(R.string.sleep_coach_info_bedtime), style = body)
            if (timing != null) {
                Text(stringResource(R.string.sleep_coach_info_alignment), style = body)
                timing.window?.let {
                    Text(
                        stringResource(
                            R.string.sleep_coach_info_window,
                            Bidi.inSentence(Format.timeWindow(it.start, it.end, is24Hour)),
                        ),
                        style = body.tabularNumbers(),
                    )
                }
                if (timing.lastMidpoint != null && timing.optimalMidpoint != null) {
                    Text(
                        stringResource(
                            R.string.sleep_coach_info_midpoints,
                            Format.timeOfDay(timing.lastMidpoint, is24Hour),
                            Format.timeOfDay(timing.optimalMidpoint, is24Hour),
                        ),
                        style = body.tabularNumbers(),
                    )
                }
            }
        }
    }
}

@StringRes
private fun SleepAlignmentStatus.textRes(): Int = when (this) {
    SleepAlignmentStatus.Aligned -> R.string.sleep_coach_timing_aligned
    SleepAlignmentStatus.NotAligned -> R.string.sleep_coach_timing_not_aligned
}

/** The plain line for a sleep-need adjustment (shared with the About card). */
@StringRes
internal fun SleepNeedNote.textRes(): Int = when (this) {
    SleepNeedNote.LowerAfterGoodSleep -> R.string.metric_sleep_need_lower_good_sleep
    SleepNeedNote.HigherAfterShortSleep -> R.string.metric_sleep_need_higher_short_sleep
    SleepNeedNote.HigherWithHrv -> R.string.metric_sleep_need_higher_hrv
    SleepNeedNote.LowerWithHrv -> R.string.metric_sleep_need_lower_hrv
    SleepNeedNote.LowerAfterNap -> R.string.metric_sleep_need_lower_nap
    SleepNeedNote.HigherAfterTraining -> R.string.metric_sleep_need_higher_training
    SleepNeedNote.LowerAfterTraining -> R.string.metric_sleep_need_lower_training
}
