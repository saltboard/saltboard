// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import io.github.saltboard.R
import io.github.saltboard.core.metric.ChangeRow
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.ShortNights
import io.github.saltboard.core.metric.UsualSleepTimes
import io.github.saltboard.core.stats.Direction
import io.github.saltboard.core.ui.Bidi
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.GuideNumbers
import io.github.saltboard.core.ui.components.BesideOrBelow
import io.github.saltboard.core.ui.components.WholeWordsText
import io.github.saltboard.core.ui.components.WidePart
import io.github.saltboard.core.ui.components.differenceText
import io.github.saltboard.core.ui.components.hrvStatusShareText
import io.github.saltboard.core.ui.components.quietRowDetailStyle
import io.github.saltboard.core.ui.components.rowValue
import io.github.saltboard.core.ui.components.spokenDifference
import io.github.saltboard.core.ui.components.spokenRowValue
import io.github.saltboard.core.ui.inWords
import io.github.saltboard.core.ui.is24HourClock
import io.github.saltboard.core.ui.signedInt
import io.github.saltboard.core.ui.spokenDuration
import io.github.saltboard.core.ui.spokenLabel
import io.github.saltboard.core.ui.spokenList
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.metricNumber

/**
 * The [RangeFacts] of the shown range under its Min / Avg / Max: a line each, in the card's quiet
 * text, with the difference at its end. No colour judges them (docs/health.md section 6).
 */
@Composable
internal fun RangeFactsLines(state: MetricDetailUiState, charge: Boolean) {
    // Unknown is not empty: nothing is compared with days that are loading or failed.
    if (!state.historyComplete) return
    val facts = remember(
        state.history,
        state.readBlocks,
        state.date,
        state.today,
        state.range,
        charge,
    ) { RangeFacts.of(state, charge) } ?: return
    Column(verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs)) {
        facts.change?.let { ChangeFact(facts, it) }
        facts.score?.let { ScoreFact(facts, it) }
        facts.shortNights?.let {
            Fact(
                stringResource(
                    R.string.today_insight_r4,
                    Format.integer(ShortNights.NIGHTS),
                    Format.integer(it),
                    GuideNumbers.sleepHours(),
                ),
            )
        }
        facts.hrvShare?.let { Fact(hrvStatusShareText(it)) }
        facts.usualTimes?.let { UsualTimesFact(it) }
        if (facts.hotSeason) {
            Fact(
                stringResource(
                    if (state.metric == DetailMetric.Sleep) {
                        R.string.trends_sleep_hot_season
                    } else {
                        R.string.trends_rhr_hot_season
                    },
                ),
            )
        }
    }
}

/** How many weigh-ins the numbers above count; nothing while days are loading or failed. */
@Composable
internal fun WeighInCount(state: MetricDetailUiState, count: Int) {
    if (!state.historyComplete) return
    Fact(pluralStringResource(R.plurals.trends_weigh_ins, count, count))
}

/** [text], with [value] at its end or under it; TalkBack reads [spoken]. */
@Composable
private fun Fact(text: String, value: String? = null, spoken: String = text.inWords()) {
    BesideOrBelow(
        wide = WidePart.Main,
        gap = SaltboardSpacing.xs,
        main = {
            WholeWordsText(
                text,
                quietRowDetailStyle(),
                color = SaltboardTheme.topics.neutral.secondaryContent,
            )
        },
        aside = {
            if (value != null) {
                Text(
                    value,
                    style = MaterialTheme.typography.titleSmall.metricNumber(),
                    softWrap = false,
                )
            }
        },
        modifier = Modifier.clearAndSetSemantics { contentDescription = spoken },
    )
}

/** "last 30 days 8,622, before 13,064" with "−34%", or only the words when it is about the same. */
@Composable
private fun ChangeFact(facts: RangeFacts, row: ChangeRow) {
    val changed = row.change.direction != Direction.Same
    val spoken = windowText(
        facts,
        spokenRowValue(row.metric, row.recent),
        spokenRowValue(row.metric, row.before),
    )
    Fact(
        windowText(facts, rowValue(row.metric, row.recent), rowValue(row.metric, row.before)),
        value = if (changed) Bidi.inSentence(differenceText(row)) else null,
        spoken = spokenList(
            listOfNotNull(spoken, if (changed) spokenDifference(row) else null),
        ),
    )
}

@Composable
private fun windowText(facts: RangeFacts, recent: String, before: String): String =
    pluralStringResource(
        if (facts.nights) R.plurals.me_changes_nights else R.plurals.me_changes_days,
        facts.days,
        Format.integer(facts.days),
        recent,
        before,
    )

/** "Average score 78" with "+6" against the nights before. */
@Composable
private fun ScoreFact(facts: RangeFacts, score: ScoreChange) {
    val recent = Format.integer(score.recent)
    val before = score.before?.let {
        windowText(facts, recent, Format.integer(it))
    }
    val change = score.change?.takeIf { it.direction != Direction.Same }
    Fact(
        stringResource(R.string.trends_average_score, recent),
        value = change?.let { Bidi.isolate(signedInt(it.delta)) },
        spoken = spokenList(
            listOfNotNull(spokenLabel(R.string.trends_average_score, recent), before),
        ),
    )
}

/**
 * "Usually 23:20–07:05 · varies by about 40 min" (docs/health.md section 2, sleep timing), or only
 * the times when the variation rounds to 0 min. TalkBack reads them as words.
 */
@Composable
private fun UsualTimesFact(times: UsualSleepTimes) {
    val is24Hour = is24HourClock()
    val window = Bidi.inSentence(Format.timeWindow(times.start, times.end, is24Hour))
    val start = Format.timeOfDay(times.start, is24Hour)
    val end = Format.timeOfDay(times.end, is24Hour)
    if (times.variationMinutes == 0) {
        Fact(
            stringResource(R.string.trends_sleep_usual_times_steady, window),
            spoken = stringResource(R.string.trends_sleep_usual_times_steady_spoken, start, end),
        )
        return
    }
    val seconds = times.variationMinutes * 60
    Fact(
        stringResource(
            R.string.trends_sleep_usual_times,
            window,
            Bidi.inSentence(Format.duration(seconds)),
        ),
        spoken = stringResource(
            R.string.trends_sleep_usual_times_spoken,
            start,
            end,
            spokenDuration(seconds.toDouble()),
        ),
    )
}
