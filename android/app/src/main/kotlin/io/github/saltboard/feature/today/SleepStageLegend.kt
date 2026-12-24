// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import io.github.saltboard.R
import io.github.saltboard.core.ui.CompactLayout
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.chart.SaltboardStackSegment
import io.github.saltboard.core.ui.chart.SegmentSwatch
import io.github.saltboard.core.ui.components.EvenColumns
import io.github.saltboard.core.ui.components.WholeWordsText
import io.github.saltboard.core.ui.currentFontScale
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.core.ui.windowWidthDp

/** The word for a stage of the night. */
@Composable
internal fun SleepStage.label(): String = stringResource(
    when (this) {
        SleepStage.Deep -> R.string.today_sleep_stage_deep
        SleepStage.Light -> R.string.today_sleep_stage_light
        SleepStage.Rem -> R.string.today_sleep_stage_rem
        SleepStage.Awake -> R.string.today_sleep_stage_awake
    },
)

/**
 * The night's stages as segments of its bar. They differ in height as well as in tone, the deepest
 * sleep the tallest, so the bar reads without telling the violets apart.
 */
@Composable
internal fun stageSegments(stages: List<StageMinutes>): List<SaltboardStackSegment> =
    stages.map { (stage, minutes) ->
        SaltboardStackSegment(minutes.toDouble(), stage.color(), level = stage.level)
    }

@Composable
private fun SleepStage.color(): Color = SaltboardTheme.topics.data.run {
    when (this@color) {
        SleepStage.Deep -> sleepDeep
        SleepStage.Light -> sleepLight
        SleepStage.Rem -> sleepRem
        SleepStage.Awake -> sleepAwake
    }
}

private val SleepStage.level: Float
    get() = when (this) {
        SleepStage.Deep -> 1f
        SleepStage.Rem -> 0.8f
        SleepStage.Light -> 0.6f
        SleepStage.Awake -> 0.35f
    }

/**
 * The stages in words: each with its duration under it, in one row, two or one ([EvenColumns]), as
 * many as fit without breaking a word or a duration. With very large text a stage takes one line,
 * the duration at its end.
 */
@Composable
internal fun StageLegend(stages: List<StageMinutes>) {
    if (CompactLayout.oneItemPerLine(windowWidthDp(), currentFontScale())) {
        Column {
            stages.forEach { (stage, minutes) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StageName(stage, Modifier.weight(1f))
                    StageDuration(minutes)
                }
            }
        }
    } else {
        EvenColumns(gap = SaltboardSpacing.s, rowGap = SaltboardSpacing.xs) {
            stages.forEach { (stage, minutes) ->
                Column {
                    StageName(stage)
                    StageDuration(minutes)
                }
            }
        }
    }
}

@Composable
private fun StageName(stage: SleepStage, modifier: Modifier = Modifier) {
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
    ) {
        SegmentSwatch(stage.color())
        WholeWordsText(stage.label(), MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun StageDuration(minutes: Int) {
    Text(
        minutesText(minutes),
        style = MaterialTheme.typography.bodyMedium.tabularNumbers()
            .copy(fontWeight = FontWeight.SemiBold),
        maxLines = 1,
        softWrap = false,
    )
}

/** `7h 20m` in the language's symbols. */
internal fun minutesText(minutes: Int): String =
    Format.hoursMinutesText(minutes / 60L, minutes % 60L)
