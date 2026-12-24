// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.metric.ChangeRow
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.stats.Direction
import io.github.saltboard.core.ui.Bidi
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalUnitSystem
import io.github.saltboard.core.ui.art.MetricGlyph
import io.github.saltboard.core.ui.art.MetricIcon
import io.github.saltboard.core.ui.art.glyph
import io.github.saltboard.core.ui.signed
import io.github.saltboard.core.ui.signedDecimal
import io.github.saltboard.core.ui.signedDuration
import io.github.saltboard.core.ui.signedInt
import io.github.saltboard.core.ui.signedPercent
import io.github.saltboard.core.ui.spokenBpm
import io.github.saltboard.core.ui.spokenDuration
import io.github.saltboard.core.ui.spokenMetricNumber
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.Topic
import io.github.saltboard.core.ui.theme.metricNumber
import io.github.saltboard.core.ui.titleRes
import io.github.saltboard.core.ui.topic
import kotlin.math.abs

/*
 * Rows that state a value, the value before or a reference, and open the metric (Me, Trends and the
 * comparison in the metric detail). No colour judges.
 */

/** A neutral card with a heading over rows as wide as the card. */
@Composable
fun RowsCard(
    @StringRes title: Int,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) = SaltboardCard(modifier) {
    Column(Modifier.padding(vertical = SaltboardSpacing.s)) {
        WholeWordsText(
            stringResource(title),
            MaterialTheme.typography.titleMedium,
            Modifier.padding(horizontal = SaltboardSpacing.m).semantics { heading() },
        )
        content()
    }
}

/**
 * One metric as a row of a card: [leading], then [main] with [aside] at its end or, where both do
 * not fit, under it, and a chevron. A tap opens the metric; TalkBack stops once and reads [spoken].
 *
 * @param onOpen null = not tappable (the shape of a loading card).
 * @param clickLabel what a tap opens, when it is not the metric's trend.
 */
@Composable
fun MetricListRow(
    spoken: String,
    onOpen: (() -> Unit)?,
    leading: @Composable () -> Unit,
    main: @Composable ColumnScope.() -> Unit,
    aside: @Composable () -> Unit,
    @StringRes clickLabel: Int = R.string.metric_view_trend,
) {
    Row(
        Modifier
            .viewTrendClickable(MaterialTheme.shapes.large, onOpen, clickLabel)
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

/**
 * [value] of a row; the unit only where the number alone could be read as another one. A line never
 * ends inside it.
 */
@Composable
fun rowValue(metric: DetailMetric, value: Double): String = when {
    metric == DetailMetric.Sleep -> unbroken(Format.duration(value))

    metric == DetailMetric.Intensity ->
        unbroken("${Format.integer(value)} ${stringResource(R.string.unit_min)}")

    metric == DetailMetric.Distance ->
        unbroken("${Format.decimal(value)} ${LocalUnitSystem.current.distanceUnit.symbol}")

    metric.isFitnessEstimate -> Format.decimal(value)

    else -> Format.integer(value)
}

/** [value] with its parts held together in a sentence, on one line and in their order. */
fun unbroken(value: String): String = Bidi.inSentence(value.replace(' ', '\u00A0'))

/** [rowValue] for TalkBack, without a symbol. */
@Composable
fun spokenRowValue(metric: DetailMetric, value: Double): String = when (metric) {
    DetailMetric.Sleep -> spokenDuration(value)
    DetailMetric.Intensity -> spokenMetricNumber(metric, Format.integer(value))
    DetailMetric.Distance -> spokenMetricNumber(metric, Format.decimal(value))
    else -> rowValue(metric, value)
}

/** "+14%", "−22m", "+4 bpm", "+1.2", "−6". */
fun differenceText(row: ChangeRow): String {
    val delta = row.change.delta
    return when {
        row.change.isPercent -> signedPercent(delta)
        row.metric == DetailMetric.Sleep -> signedDuration(delta)
        row.metric == DetailMetric.HeartRate -> signed(delta, Format.bpm(abs(delta)))
        row.metric.isFitnessEstimate -> signedDecimal(delta)
        else -> signedInt(delta)
    }
}

/** "14% higher", "22 minutes lower", "1.2 higher". */
@Composable
fun spokenDifference(row: ChangeRow): String {
    val delta = abs(row.change.delta)
    val amount = when {
        row.change.isPercent -> Format.integer(delta) + "%"
        row.metric == DetailMetric.Sleep -> spokenDuration(delta)
        row.metric == DetailMetric.HeartRate -> spokenBpm(delta)
        row.metric.isFitnessEstimate -> return fitnessChangeAmount(row.change, spoken = true)
        else -> Format.integer(delta)
    }
    val up = row.change.direction == Direction.Up
    return stringResource(if (up) R.string.change_higher else R.string.change_lower, amount)
}

/** The resting heart rate has the detail of the heart rate, and its own name here. */
@Composable
fun rowTitle(metric: DetailMetric, spoken: Boolean = false): String = stringResource(
    when {
        metric != DetailMetric.HeartRate -> metric.titleRes()
        spoken -> R.string.fitness_factor_rhr
        else -> R.string.today_vitals_rhr
    },
)

/**
 * Glyph, [title] over [detail], and [value] at the end where there is one ([MetricListRow]). Without
 * a [metric] the row is about the time of the activities.
 */
@Composable
fun MetricTextRow(
    metric: DetailMetric?,
    title: String,
    detail: String,
    value: String?,
    spoken: String,
    onOpen: (() -> Unit)?,
    @StringRes clickLabel: Int = R.string.metric_view_trend,
) = MetricListRow(
    spoken = spoken,
    onOpen = onOpen,
    clickLabel = clickLabel,
    leading = {
        MetricIcon(
            metric?.glyph ?: MetricGlyph.Duration,
            tint = SaltboardTheme.topics.of(metric?.topic ?: Topic.Water).accent,
        )
    },
    main = {
        WholeWordsText(title, MaterialTheme.typography.titleSmall)
        WholeWordsText(
            detail,
            quietRowDetailStyle(),
            color = SaltboardTheme.topics.neutral.secondaryContent,
        )
    },
    aside = {
        if (value != null) {
            Text(
                value,
                style = MaterialTheme.typography.titleMedium.metricNumber(),
                softWrap = false,
            )
        }
    },
)
