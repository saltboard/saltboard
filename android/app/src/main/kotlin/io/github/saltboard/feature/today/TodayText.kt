// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.GuideNumbers

/*
 * Words the cards of Today share: why a value is missing, how a card's parts are read as one text,
 * and the lines of the insight rules.
 */

/** The line under a "—" (docs/ux-empty-states.md section 4.2). */
@Composable
internal fun reasonText(reason: MissingReason): String = stringResource(
    when (reason) {
        MissingReason.NotSynced -> R.string.reason_not_synced
        MissingReason.NoReading -> R.string.reason_no_reading
        MissingReason.Offline -> R.string.reason_offline
        MissingReason.NotLoaded -> R.string.reason_not_loaded
    },
)

/** The reason a "—" is read with by TalkBack, never "dash" (docs/ux-empty-states.md section 7). */
@Composable
internal fun spokenReasonText(reason: MissingReason): String = stringResource(
    when (reason) {
        MissingReason.NotSynced -> R.string.reason_a11y_not_synced
        MissingReason.NoReading -> R.string.reason_a11y_no_reading
        MissingReason.Offline -> R.string.reason_a11y_offline
        MissingReason.NotLoaded -> R.string.reason_a11y_not_loaded
    },
)

/**
 * "Not synced yet." after a 0 on a day without watch data; null when the 0 needs no explanation.
 */
@Composable
internal fun zeroSentenceText(reason: MissingReason): String? = when (reason) {
    MissingReason.NotSynced -> stringResource(R.string.reason_sentence_not_synced)
    MissingReason.NoReading -> stringResource(R.string.reason_sentence_no_reading)
    MissingReason.Offline, MissingReason.NotLoaded -> null
}

/** This text followed by [sentence] ("Steps, 0 of 10,000. Not synced yet."), or unchanged. */
@Composable
internal fun String.withSentence(sentence: String?): String =
    if (sentence == null) this else stringResource(R.string.today_a11y_with_reason, this, sentence)

/** The [parts] of a card as TalkBack reads them, one after the other; null ones are left out. */
@Composable
internal fun spokenParts(vararg parts: String?): String = spokenList(parts.filterNotNull())

/** [spokenParts] of a list with at least one part. */
@Composable
internal fun spokenList(parts: List<String>): String =
    parts.reduce { spoken, next -> stringResource(R.string.today_a11y_join, spoken, next) }

/** The [sentences] of a card with a pause after each: one card, several statements. */
@Composable
internal fun spokenSentences(vararg sentences: String?): String =
    sentences.filterNotNull().reduce { spoken, next -> spoken.withSentence(next) }

/** What TalkBack reads for a card that loads: "Sleep, loading". */
@Composable
internal fun loadingText(title: String): String =
    spokenParts(title, stringResource(R.string.metric_loading_value))

/** The one line of an insight rule in the card it concerns ([DayInsights]). */
@Composable
internal fun insightText(insight: Insight): String = when (insight.rule) {
    InsightRule.R1 -> stringResource(R.string.today_insight_r1)

    InsightRule.R2 -> stringResource(R.string.today_insight_r2)

    InsightRule.R3 ->
        stringResource(R.string.today_insight_r3, Format.integer(TodayInsights.SHORT_SLEEP_HOURS))

    InsightRule.R4 -> stringResource(
        R.string.today_insight_r4,
        Format.integer(TodayInsights.NIGHTS),
        Format.integer(insight.shortNights),
        GuideNumbers.sleepHours(),
    )

    InsightRule.R7 -> stringResource(R.string.today_insight_r7)

    InsightRule.R8 -> stringResource(R.string.today_insight_r8)

    InsightRule.R10 -> stringResource(R.string.today_insight_r10)
}
