// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.me

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.art.MetricIcon
import io.github.saltboard.core.ui.art.glyph
import io.github.saltboard.core.ui.components.GoalBar
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.components.WholeWordsText
import io.github.saltboard.core.ui.components.quietRowDetailStyle
import io.github.saltboard.core.ui.spokenList
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.topic

/**
 * "Your watch is still getting to know you" (docs/ux-me.md section 7): a row for each thing that is
 * still missing, with how far it is where the phone can count it. Never a date: when it comes is up
 * to Garmin. The bars are neutral; they are no goal.
 */
@Composable
internal fun LearningCard(learning: Learning, modifier: Modifier = Modifier) {
    SaltboardCard(modifier) {
        Column(
            Modifier.padding(horizontal = SaltboardSpacing.m, vertical = SaltboardSpacing.s),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
        ) {
            WholeWordsText(
                stringResource(R.string.me_learning_title),
                MaterialTheme.typography.titleMedium,
                Modifier.semantics { heading() },
            )
            learning.usual?.let {
                LearningRow(
                    DetailMetric.HeartRate,
                    stringResource(R.string.me_learning_usual),
                    learningDays(R.string.me_learning_usual_days, it),
                    it,
                )
            }
            learning.hrvStatus?.let {
                LearningRow(
                    DetailMetric.Hrv,
                    stringResource(R.string.me_learning_hrv),
                    learningDays(R.string.me_learning_hrv_nights, it),
                    it,
                )
            }
            if (learning.vo2Max) {
                LearningRow(
                    DetailMetric.Vo2Max,
                    stringResource(R.string.fitness_vo2max),
                    stringResource(R.string.me_learning_vo2_text),
                )
            }
            if (learning.fitnessAge) {
                LearningRow(
                    DetailMetric.FitnessAge,
                    stringResource(R.string.fitness_age),
                    stringResource(R.string.me_learning_age_text),
                )
            }
        }
    }
}

@Composable
private fun learningDays(text: Int, progress: Progress): String =
    stringResource(text, Format.integer(progress.done), Format.integer(progress.needed))

/** One missing thing under a line of its own; TalkBack reads it once. */
@Composable
private fun LearningRow(
    metric: DetailMetric,
    title: String,
    text: String,
    progress: Progress? = null,
) {
    val tone = SaltboardTheme.topics.neutral
    val spoken = spokenList(listOf(title, text))
    Column(verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.s)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            Modifier.clearAndSetSemantics { contentDescription = spoken },
            horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
        ) {
            MetricIcon(metric.glyph, tint = SaltboardTheme.topics.of(metric.topic).accent)
            Column(Modifier.weight(1f)) {
                WholeWordsText(title, MaterialTheme.typography.titleSmall)
                WholeWordsText(text, quietRowDetailStyle(), color = tone.secondaryContent)
                if (progress != null) {
                    GoalBar(
                        progress = { progress.done.toFloat() / progress.needed },
                        color = tone.secondaryContent,
                        trackColor = lerp(tone.container, tone.secondaryContent, TRACK_STRENGTH),
                        modifier = Modifier.padding(top = SaltboardSpacing.xs),
                        height = 8.dp,
                    )
                }
            }
        }
    }
}

/** How far the empty part of a bar goes from the card's colour to the bar's. */
private const val TRACK_STRENGTH = 0.24f
