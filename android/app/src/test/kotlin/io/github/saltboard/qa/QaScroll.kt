// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import io.github.saltboard.data.model.TodayCard

/**
 * Where the screen's list is scrolled before the capture: the `scroll_to` input
 * (android/docs/qa-screenshots.md), a comma list with one screenshot per position, so a screen
 * longer than the window is shown in several images of the same window instead of one taller
 * than the job allows. [name] is the file name's `at-<name>` part; the top has none, so an image
 * at the top keeps the name it has without `scroll_to`.
 */
sealed class QaScroll(val name: String?) {
    /** The top of the screen, as it opens. */
    data object Top : QaScroll(null)

    /** The end of the screen's list or column: its last card, About in Settings. */
    data object End : QaScroll("end")

    /** [dp] of scrolling down, as a finger moves (a collapsing title bar takes its part first). */
    data class Offset(val dp: Int) : QaScroll("${dp}dp")

    /**
     * The item of the screen's lazy list whose key is [key] at the top of the window: the keys
     * of the cards of Today, Day and Trends, written in lower case with hyphens (`body-battery`
     * for the card key `BodyBattery`, `weight`, `recovery-title`).
     */
    data class Item(val key: String) : QaScroll(key)

    companion object {
        /** The longest [Offset], in dp. */
        const val MAX_OFFSET = 20_000

        /** At most this many positions per run. */
        const val MAX_POSITIONS = 10

        private val WORD = Regex("[a-z0-9]+(?:-[a-z0-9]+)*")
        private val OFFSET = Regex("([0-9]+)(?:dp)?")
        private const val MAX_KEY = 32

        /** The positions of `scroll_to`, in input order without repeats; empty = the top. */
        fun parseList(text: String): List<QaScroll> {
            val items = text.split(',', ' ', ';').map(String::trim).filter(String::isNotEmpty)
            val positions = items.map(::parse).distinct().ifEmpty { listOf(Top) }
            if (positions.size > MAX_POSITIONS) {
                throw QaInputException(
                    "scroll_to has ${positions.size} positions; at most $MAX_POSITIONS per run.",
                )
            }
            return positions
        }

        fun parse(text: String): QaScroll {
            val value = text.trim()
            // Digits are always an offset, never a card key: a wrong offset fails as one.
            val offset = OFFSET.matchEntire(value)?.groupValues?.get(1)
            return when {
                value == "top" -> Top

                value == "end" -> End

                offset != null -> offset.toIntOrNull()?.takeIf { it in 1..MAX_OFFSET }
                    ?.let(::Offset)
                    ?: throw QaInputException("scroll_to=$value: an offset is 1 to $MAX_OFFSET dp.")

                WORD.matches(value) && value.length <= MAX_KEY -> Item(value)

                else -> throw QaInputException(
                    "scroll_to=$value: expected top, end, an offset in dp (e.g. 1800) or the key " +
                        "of a card in lower case with hyphens (e.g. body-battery).",
                )
            }
        }

        /**
         * The keys a lazy list may use for [key]: as written (`weight`, `bb-stress`), as an
         * enum name (`body-battery` → `BodyBattery`), and for the halves of Today the rows they
         * can stand in, whichever way the cards are arranged.
         */
        fun candidateKeys(key: String): List<String> = listOf(
            key,
            key.split('-').joinToString("") { part -> part.replaceFirstChar(Char::uppercaseChar) },
        ).plus(rowsOfHalves(key)).distinct()

        /**
         * The rows of Today with the half [key] (`intensity`), or with the first half of the pair
         * [key] (`body-battery-intensity`): the pair either way round, then the half alone.
         */
        private fun rowsOfHalves(key: String): List<String> {
            val halves = TodayCard.entries.filter { it.half }.map { it.id }
            val pairs = halves.flatMap { a -> (halves - a).map { b -> listOf(a, b) } }
            val pair = pairs.firstOrNull { it.joinToString("-") == key }
            val half = pair?.first() ?: key.takeIf { it in halves } ?: return emptyList()
            return pairs.filter { half in it }.map { it.joinToString("-") } + half
        }
    }
}
