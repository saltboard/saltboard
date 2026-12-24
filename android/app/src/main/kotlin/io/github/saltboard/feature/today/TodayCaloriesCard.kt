// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.art.MetricGlyph
import io.github.saltboard.core.ui.chart.SaltboardStackSegment
import io.github.saltboard.core.ui.chart.SaltboardStackedBar
import io.github.saltboard.core.ui.chart.SegmentSwatch
import io.github.saltboard.core.ui.components.AutoSizeNumber
import io.github.saltboard.core.ui.components.BesideOrBelow
import io.github.saltboard.core.ui.components.CardSkeleton
import io.github.saltboard.core.ui.components.EvenColumns
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.components.StatusLine
import io.github.saltboard.core.ui.components.TopicBadge
import io.github.saltboard.core.ui.components.TopicBadgeLargeSize
import io.github.saltboard.core.ui.components.TrendChevron
import io.github.saltboard.core.ui.components.WholeWordsText
import io.github.saltboard.core.ui.components.WidePart
import io.github.saltboard.core.ui.components.numberWithUnit
import io.github.saltboard.core.ui.components.viewTrendClickable
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.Topic
import io.github.saltboard.core.ui.theme.metricNumber
import io.github.saltboard.core.ui.theme.tabularNumbers

/**
 * The day's calories, one low neutral card (docs/ux-home.md section 5.4): the total, and at its side
 * (under it where both do not fit) a bar of the active and the resting part. Always drawn: an
 * unknown value shows "—" without a bar (docs/ux-empty-states.md section 4).
 *
 * @param caption why the parts are missing or only resting.
 * @param onOpen null = not tappable (the shape of the loading card).
 */
@Composable
internal fun CaloriesCard(
    calories: CaloriesModel?,
    onOpen: ((DetailMetric) -> Unit)?,
    modifier: Modifier = Modifier,
    isToday: Boolean = true,
    caption: CaloriesCaption? = null,
    missing: MissingReason = MissingReason.NoReading,
) {
    val captionText = when (caption) {
        CaloriesCaption.AfterSync -> stringResource(R.string.today_calories_caption_after_sync)
        CaloriesCaption.RestingOnly -> stringResource(R.string.today_calories_caption_resting_only)
        null -> null
    }
    val spoken = spokenCalories(calories, isToday, missing)
        .withSentence(captionText?.let { "$it." })
    val reason = reasonText(missing)
    val parts = calories?.takeIf { it.hasBar }
    SaltboardCard(
        modifier
            .viewTrendClickable(
                MaterialTheme.shapes.large,
                onOpen?.let { open -> { open(DetailMetric.ActiveKcal) } },
            )
            // After the click, which it would clear: the card is read once, in words.
            .clearAndSetSemantics { contentDescription = spoken },
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = SaltboardSpacing.m, vertical = SaltboardSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
        ) {
            Column(Modifier.weight(1f)) {
                if (parts != null) {
                    BesideOrBelow(
                        wide = WidePart.Aside,
                        gap = SaltboardSpacing.s,
                        main = { CaloriesTotal(calories.total) },
                        aside = { CaloriesParts(parts) },
                    )
                } else {
                    CaloriesTotal(calories?.total)
                }
                val line = captionText ?: reason.takeIf { calories == null }
                if (line != null) StatusLine(line)
            }
            TrendChevron(tint = SaltboardTheme.topics.neutral.secondaryContent)
        }
    }
}

/** "Calories so far, 1,337 kilocalories: 211 active, 1,126 resting". */
@Composable
private fun spokenCalories(
    calories: CaloriesModel?,
    isToday: Boolean,
    missing: MissingReason,
): String {
    val label =
        stringResource(if (isToday) R.string.today_calories_so_far else R.string.today_calories)
    return when {
        calories == null -> spokenParts(label, spokenReasonText(missing))

        calories.hasBar -> stringResource(
            R.string.today_calories_a11y,
            label,
            Format.integer(calories.total),
            Format.integer(calories.active),
            Format.integer(calories.resting),
        )

        else -> stringResource(
            R.string.today_calories_a11y_total,
            label,
            Format.integer(calories.total),
        )
    }
}

/** The badge, "Calories" and the [total]; null = unknown. */
@Composable
private fun CaloriesTotal(total: Int?) {
    val quiet = SaltboardTheme.topics.neutral.secondaryContent
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
    ) {
        TopicBadge(Topic.Activity, MetricGlyph.Calories, size = TopicBadgeLargeSize)
        Column {
            Text(
                stringResource(R.string.today_calories),
                style = MaterialTheme.typography.titleSmall,
            )
            val style = MaterialTheme.typography.headlineMedium.metricNumber()
            if (total == null) {
                Text(
                    stringResource(R.string.today_value_missing),
                    style = style,
                    color = quiet,
                )
            } else {
                AutoSizeNumber(
                    numberWithUnit(
                        Format.integer(total),
                        Format.kcalSymbol(),
                        style,
                        unitStyle = MaterialTheme.typography.bodyMedium,
                        unitColor = quiet,
                    ),
                    style = style,
                )
            }
        }
    }
}

/** The bar of both parts of [calories] and their legend; active first, in the topic's accent. */
@Composable
private fun CaloriesParts(calories: CaloriesModel) {
    val active = calories.active ?: return
    val resting = calories.resting ?: return
    val activeColor = SaltboardTheme.topics.of(Topic.Activity).accent
    val restingColor = SaltboardTheme.topics.data.caloriesResting
    // Each part keeps a visible sliver even when it is tiny next to the other.
    val floor = calories.total * MIN_SEGMENT_FRACTION
    Column(verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs)) {
        SaltboardStackedBar(
            listOf(
                SaltboardStackSegment(maxOf(active.toDouble(), floor), activeColor),
                SaltboardStackSegment(maxOf(resting.toDouble(), floor), restingColor),
            ),
        )
        EvenColumns(gap = SaltboardSpacing.s, rowGap = SaltboardSpacing.xxs) {
            LegendEntry(activeColor, active, stringResource(R.string.today_calories_active))
            LegendEntry(restingColor, resting, stringResource(R.string.today_calories_resting))
        }
    }
}

/** A swatch, the number and the word: "211 active". */
@Composable
private fun LegendEntry(color: Color, number: Int, word: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
    ) {
        SegmentSwatch(color)
        Text(
            Format.integer(number),
            style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
        )
        WholeWordsText(word, MaterialTheme.typography.bodyMedium)
    }
}

/** The calories card while the day's summary loads, in its size. */
@Composable
internal fun CaloriesSkeleton(modifier: Modifier = Modifier) {
    CardSkeleton(
        label = loadingText(stringResource(R.string.today_calories)),
        tone = SaltboardTheme.topics.neutral,
        modifier = modifier,
        lines = 0,
    ) {
        CaloriesCard(CaloriesModel(total = 2_000, active = 500, resting = 1_500), onOpen = null)
    }
}

/** Below this share of the total a part is widened, so it never disappears. */
private const val MIN_SEGMENT_FRACTION = 0.03
