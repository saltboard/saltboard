// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R

/* How the parts of a card are read as one text by TalkBack. */

/** This text followed by [sentence] ("Steps, 0 of 10,000. Not synced yet."), or unchanged. */
@Composable
fun String.withSentence(sentence: String?): String =
    if (sentence == null) this else stringResource(R.string.today_a11y_with_reason, this, sentence)

/** The [parts] of a card as TalkBack reads them, one after the other; null ones are left out. */
@Composable
fun spokenParts(vararg parts: String?): String = spokenList(parts.filterNotNull())

/** [spokenParts] of a list with at least one part. */
@Composable
fun spokenList(parts: List<String>): String =
    parts.reduce { spoken, next -> stringResource(R.string.today_list_join, spoken, next) }

/** The [sentences] of a card with a pause after each: one card, several statements. */
@Composable
fun spokenSentences(vararg sentences: String?): String = spokenSentences(sentences.filterNotNull())

/** [spokenSentences] of a list with at least one sentence. */
@Composable
fun spokenSentences(sentences: List<String>): String =
    sentences.reduce { spoken, next -> spoken.withSentence(next) }

/** What TalkBack reads for a card that loads: "Sleep, loading". */
@Composable
fun loadingText(title: String): String =
    spokenParts(title, stringResource(R.string.metric_loading_value))
