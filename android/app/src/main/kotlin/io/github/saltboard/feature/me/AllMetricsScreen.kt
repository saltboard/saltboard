// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.me

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalShowWeight
import io.github.saltboard.core.ui.LocalUnitSystem
import io.github.saltboard.core.ui.VisibilityEffect
import io.github.saltboard.core.ui.art.glyph
import io.github.saltboard.core.ui.components.AutoSizeNumber
import io.github.saltboard.core.ui.components.BesideOrBelow
import io.github.saltboard.core.ui.components.CARD_LIST_GAP
import io.github.saltboard.core.ui.components.GarminSourceLabel
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.components.SaltboardMainTopBar
import io.github.saltboard.core.ui.components.TopicBadge
import io.github.saltboard.core.ui.components.TopicBadgeLargeSize
import io.github.saltboard.core.ui.components.TrendChevron
import io.github.saltboard.core.ui.components.WholeWordsText
import io.github.saltboard.core.ui.components.WidePart
import io.github.saltboard.core.ui.components.cardListPadding
import io.github.saltboard.core.ui.components.numberWithUnit
import io.github.saltboard.core.ui.components.quietRowDetailStyle
import io.github.saltboard.core.ui.components.rememberTopBarScroll
import io.github.saltboard.core.ui.components.scrollsTopBar
import io.github.saltboard.core.ui.components.viewTrendClickable
import io.github.saltboard.core.ui.formatValue
import io.github.saltboard.core.ui.session.insideSentence
import io.github.saltboard.core.ui.spokenMeasure
import io.github.saltboard.core.ui.spokenMetricNumber
import io.github.saltboard.core.ui.spokenMetricValue
import io.github.saltboard.core.ui.spokenParts
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.Topic
import io.github.saltboard.core.ui.theme.metricNumber
import io.github.saltboard.core.ui.titleRes
import io.github.saltboard.core.ui.topic
import io.github.saltboard.core.ui.translucent.SaltboardScreenContent
import io.github.saltboard.core.ui.translucent.saltboardScaffoldInsets
import io.github.saltboard.core.ui.unitOf
import io.github.saltboard.di.saltboardViewModel
import java.time.LocalDate

/**
 * ALL METRICS (docs/ux-me.md section 6): the way to every metric's detail, by topic, each with the
 * latest value that is on the phone.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AllMetricsScreen(onBack: () -> Unit, onOpenMetric: (DetailMetric, LocalDate) -> Unit) {
    val viewModel = saltboardViewModel {
        AllMetricsViewModel(
            it.repository,
            it.vo2HistoryDepth,
            clock = it.clock,
            compute = it.dispatchers.compute,
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    VisibilityEffect(onVisible = viewModel::onVisible, onHidden = {})
    AllMetricsContent(state, LocalShowWeight.current, onBack) { onOpenMetric(it, state.today) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AllMetricsContent(
    state: AllMetricsUiState,
    showWeight: Boolean,
    onBack: () -> Unit,
    onOpen: (DetailMetric) -> Unit,
) {
    val topBarScroll = rememberTopBarScroll()
    Scaffold(
        contentWindowInsets = saltboardScaffoldInsets(),
        topBar = {
            SaltboardMainTopBar(
                title = stringResource(R.string.me_all_metrics),
                subtitle = null,
                onBack = onBack,
                scroll = topBarScroll,
            )
        },
    ) { padding ->
        SaltboardScreenContent(padding) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().scrollsTopBar(topBarScroll),
                contentPadding = cardListPadding(),
                verticalArrangement = Arrangement.spacedBy(CARD_LIST_GAP),
            ) {
                item(key = "source") { GarminSourceLabel() }
                items(AllMetrics.groups(showWeight), key = { (topic, _) -> topic.name }) {
                    val (topic, metrics) = it
                    TopicCard(topic, metrics, state, onOpen)
                }
            }
        }
    }
}

/** The metrics of one [topic] under its name. */
@Composable
internal fun TopicCard(
    topic: Topic,
    metrics: List<DetailMetric>,
    state: AllMetricsUiState,
    onOpen: (DetailMetric) -> Unit,
) {
    SaltboardCard {
        Column(Modifier.padding(vertical = SaltboardSpacing.xs)) {
            WholeWordsText(
                topicName(topic),
                MaterialTheme.typography.titleMedium,
                Modifier
                    .padding(horizontal = SaltboardSpacing.m, vertical = SaltboardSpacing.xxs)
                    .semantics { heading() },
            )
            metrics.forEach { MetricRow(it, state.readings[it], state.today) { onOpen(it) } }
        }
    }
}

/** Badge, name and latest value of [metric]; only the name where the phone has no value. */
@Composable
private fun MetricRow(
    metric: DetailMetric,
    reading: MetricReading?,
    today: LocalDate,
    onOpen: () -> Unit,
) {
    val tone = SaltboardTheme.topics.neutral
    val name = stringResource(metric.titleRes())
    val shown = reading?.let { shownValue(metric, it.value) }
    val spoken = spokenParts(
        name,
        shown?.spoken,
        reading?.let { readingDate(metric, it.date, today, long = true) },
    )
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
        TopicBadge(metric.topic, metric.glyph, size = TopicBadgeLargeSize)
        BesideOrBelow(
            wide = WidePart.Main,
            gap = SaltboardSpacing.xs,
            main = {
                Column {
                    WholeWordsText(name, MaterialTheme.typography.titleSmall)
                    reading?.let {
                        WholeWordsText(
                            readingDate(metric, it.date, today),
                            quietRowDetailStyle(),
                            color = tone.secondaryContent,
                        )
                    }
                }
            },
            aside = {
                val style = MaterialTheme.typography.titleMedium.metricNumber()
                if (shown != null) {
                    AutoSizeNumber(
                        numberWithUnit(
                            shown.number,
                            shown.unit,
                            style,
                            MaterialTheme.typography.bodyMedium,
                        ),
                        style = style,
                        minFontSize = NUMBER_MIN_SIZE,
                    )
                }
            },
            modifier = Modifier.weight(1f),
        )
        TrendChevron()
    }
}

/** A value as the list shows and TalkBack reads it. */
private class ShownValue(val number: String, val unit: String?, val spoken: String)

/** [value] of [metric] in the user's units. VO2max and fitness age are whole, as on the watch. */
@Composable
private fun shownValue(metric: DetailMetric, value: Double): ShownValue {
    val units = LocalUnitSystem.current
    val measure = when (metric) {
        DetailMetric.Distance -> Format.longDistanceMeasure(value, units)
        DetailMetric.Weight -> Format.weightMeasure(value, units)
        else -> null
    }
    return when {
        measure != null -> ShownValue(measure.number, measure.unit.symbol, spokenMeasure(measure))

        metric.isFitnessEstimate -> Format.integer(value).let {
            ShownValue(it, unitOf(metric), spokenMetricNumber(metric, it))
        }

        else -> ShownValue(
            formatValue(metric, value),
            unitOf(metric),
            spokenMetricValue(metric, value),
        )
    }
}

/** Under 200 % font a long unit still fits a 320 dp phone, larger than all of it is at 100 %. */
private val NUMBER_MIN_SIZE = 10.sp

/**
 * The day of a reading: "Today", "Yesterday", "Dec 20". The heart rate says which one it is:
 * "Resting heart rate, today".
 */
@Composable
private fun readingDate(
    metric: DetailMetric,
    date: LocalDate,
    today: LocalDate,
    long: Boolean = false,
): String {
    val word = when (date) {
        today -> stringResource(R.string.period_today)
        today.minusDays(1) -> stringResource(R.string.period_yesterday)
        else -> null
    }
    val day = Format.shortDate(date, today, long = long)
    return if (metric == DetailMetric.HeartRate) {
        val inText = word?.let { insideSentence(it) } ?: day
        spokenParts(stringResource(R.string.fitness_factor_rhr), inText)
    } else {
        word ?: day
    }
}

@Composable
private fun topicName(topic: Topic): String = stringResource(
    when (topic) {
        // Water sports have no metric of their own here.
        Topic.Activity, Topic.Water -> R.string.topic_activity

        Topic.Sleep -> R.string.trends_sleep_title

        Topic.Heart -> R.string.topic_heart

        Topic.Energy -> R.string.topic_energy

        Topic.Fitness -> R.string.fitness_card_title

        Topic.Body -> R.string.topic_body
    },
)
