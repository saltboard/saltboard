// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R

/* How the parts of a card are read as one text by TalkBack. */

/**
 * This text followed by [sentence] ("Steps, 0 of 10,000. Not synced yet."), or unchanged. A text
 * that has its own end mark ("Why is Sleep empty?") gets no second one.
 */
@Composable
fun String.withSentence(sentence: String?): String = when {
    sentence == null -> this
    lastOrNull() in END_MARKS -> "$this $sentence"
    else -> stringResource(R.string.sentence_join, this, sentence)
}

/** What ends a sentence in the shipped languages. */
private val END_MARKS = setOf('.', '!', '?', '。', '！', '？', '؟')

/** [parts] on one line as the language lists them, for the screen; at least one part. */
@Composable
fun listText(parts: List<String>): String =
    parts.reduce { text, next -> stringResource(R.string.list_join, text, next) }

/**
 * The [parts] of a card as TalkBack reads them, one after the other, a short label in whole words
 * ([inWords]); null ones are left out.
 */
@Composable
fun spokenParts(vararg parts: String?): String = spokenList(parts.filterNotNull())

/** [spokenParts] of a list with at least one part. */
@Composable
fun spokenList(parts: List<String>): String = listText(parts.map { it.inWords() })

/**
 * [name], which a person wrote, then the [parts] as [spokenParts] reads them. The name is read as it
 * is: an activity called "Max" is no maximum.
 */
@Composable
fun spokenNamed(name: String, vararg parts: String?): String =
    listText(listOf(name) + parts.filterNotNull().map { it.inWords() })

/**
 * The [sentences] of a card with a pause after each: one card, several statements. A short label in
 * them is read in whole words, as by [spokenParts].
 */
@Composable
fun spokenSentences(vararg sentences: String?): String = spokenSentences(sentences.filterNotNull())

/** [spokenSentences] of a list with at least one sentence. */
@Composable
fun spokenSentences(sentences: List<String>): String =
    sentences.map { it.inWords() }.reduce { spoken, next -> spoken.withSentence(next) }

/** What TalkBack reads for a card that loads: "Sleep, loading". */
@Composable
fun loadingText(title: String): String =
    spokenParts(title, stringResource(R.string.metric_loading_value))
