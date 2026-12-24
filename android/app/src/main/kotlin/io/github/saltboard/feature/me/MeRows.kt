// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.me

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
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
import io.github.saltboard.core.ui.LocalUnitSystem
import io.github.saltboard.core.ui.art.MetricGlyph
import io.github.saltboard.core.ui.art.MetricIcon
import io.github.saltboard.core.ui.art.glyph
import io.github.saltboard.core.ui.components.BesideOrBelow
import io.github.saltboard.core.ui.components.GoalBar
import io.github.saltboard.core.ui.components.LastWeighInLine
import io.github.saltboard.core.ui.components.QuietRow
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.components.TrendChevron
import io.github.saltboard.core.ui.components.WholeWordsText
import io.github.saltboard.core.ui.components.WidePart
import io.github.saltboard.core.ui.components.lastWeighInText
import io.github.saltboard.core.ui.components.quietRowDetailStyle
import io.github.saltboard.core.ui.components.viewTrendClickable
import io.github.saltboard.core.ui.spokenList
import io.github.saltboard.core.ui.spokenMeasure
import io.github.saltboard.core.ui.spokenParts
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.Topic
import io.github.saltboard.core.ui.topic
import java.time.LocalDate

/**
 * The latest weigh-in with its day; an old one is muted, with the history icon before its day. The
 * weight is a fact without a comparison (docs/health.md).
 */
@Composable
internal fun WeightRow(
    weight: WeightModel,
    today: LocalDate,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = stringResource(R.string.today_weight_title)
    val shown = Format.weightMeasure(weight.kg, LocalUnitSystem.current)
    val bodyFat = weight.bodyFatPercent?.let {
        stringResource(R.string.today_weight_body_fat, Format.decimal(it))
    }
    QuietRow(
        topic = Topic.Body,
        glyph = MetricGlyph.Weight,
        title = title,
        value = shown.number,
        unit = shown.unit.symbol,
        spoken = spokenParts(
            title,
            spokenMeasure(shown),
            lastWeighInText(weight.date, today, long = true),
            bodyFat,
        ),
        onClick = onOpen,
        modifier = modifier,
        muted = weight.outOfDate,
    ) {
        LastWeighInLine(
            lastWeighInText(weight.date, today),
            weight.outOfDate,
            quietRowDetailStyle(),
        )
        bodyFat?.let {
            WholeWordsText(
                it,
                quietRowDetailStyle(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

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

/**
 * One metric as a row of a card: [leading], then [main] with [aside] at its end or, where both do
 * not fit, under it, and a chevron. A tap opens the metric; TalkBack stops once and reads [spoken].
 *
 * @param onOpen null = not tappable (the shape of a loading card).
 */
@Composable
internal fun MetricListRow(
    spoken: String,
    onOpen: (() -> Unit)?,
    leading: @Composable () -> Unit,
    main: @Composable ColumnScope.() -> Unit,
    aside: @Composable () -> Unit,
) {
    Row(
        Modifier
            .viewTrendClickable(MaterialTheme.shapes.large, onOpen)
            .heightIn(min = 56.dp)
            .padding(
                start = SaltboardSpacing.m,
                end = SaltboardSpacing.xs,
                top = SaltboardSpacing.xs,
                bottom = SaltboardSpacing.xs,
            )
            // After the click, which it would clear: the row is read once, in words.
            .clearAndSetSemantics { contentDescription = spoken },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
    ) {
        leading()
        BesideOrBelow(
            wide = WidePart.Main,
            gap = SaltboardSpacing.xs,
            main = { Column(content = main) },
            aside = aside,
            modifier = Modifier.weight(1f),
        )
        TrendChevron()
    }
}

/** How far the empty part of a bar goes from the card's colour to the bar's. */
private const val TRACK_STRENGTH = 0.24f
