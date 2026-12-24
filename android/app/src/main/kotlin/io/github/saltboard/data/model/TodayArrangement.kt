// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.model

/**
 * A card of Today that a person can move and hide (docs/ux-home.md section 4.1), in the default
 * order. The steps and the day's activity are not here: they are the frame of the page and stay on
 * top. What belongs together on one row, such as resting HR, HRV and stress, is one card.
 *
 * @property id the card in the settings store and in the page's list; never changed or used again
 *   for another card, as phones have it stored.
 * @property half the card takes half of the width next to another half ([TodayArrangement.rows]).
 */
enum class TodayCard(val id: String, val half: Boolean = false) {
    BodyBattery("body-battery", half = true),
    Intensity("intensity", half = true),
    Calories("calories"),
    Sleep("sleep"),
    Vitals("vitals"),
    HeartRate("hr"),

    /** What Body Battery gained and lost over the day, and how its stress splits. */
    ChangeAndStress("bb-stress"),
    Spo2("spo2"),

    /** The row of a new VO2max estimate, on the day Garmin made it. */
    NewVo2Max("vo2-max"),
}

/**
 * How a person arranged Today, for every day alike.
 *
 * @property order every [TodayCard] once, the hidden ones too, so a card comes back where it was.
 */
data class TodayArrangement(
    val order: List<TodayCard> = TodayCard.entries,
    val hidden: Set<TodayCard> = emptySet(),
) {
    val isDefault: Boolean get() = this == Default

    /** The cards of the page, from the top. */
    val shown: List<TodayCard> get() = order.filter { it !in hidden }

    /**
     * The rows of the page: two halves that follow each other share one, any other card has its own.
     * Only the arrangement decides, never what a day has data for, so a card keeps its size from
     * day to day and while the page loads.
     */
    val rows: List<List<TodayCard>>
        get() = shown.fold(emptyList()) { rows, card ->
            val before = rows.lastOrNull()?.singleOrNull()
            if (card.half && before?.half == true) {
                rows.dropLast(1) + listOf(listOf(before, card))
            } else {
                rows + listOf(listOf(card))
            }
        }

    /** [card] at the place [index] of [order]; an index past an end means that end. */
    fun moved(card: TodayCard, index: Int): TodayArrangement {
        val others = order - card
        val place = index.coerceIn(0, others.size)
        return copy(order = others.take(place) + card + others.drop(place))
    }

    fun withCard(card: TodayCard, shown: Boolean): TodayArrangement =
        copy(hidden = if (shown) hidden - card else hidden + card)

    /** [order] as it is stored; null for the default, which a later version may change. */
    val storedOrder: String? get() = store(order).takeIf { order != Default.order }

    /** [hidden] as it is stored; null when nothing is. */
    val storedHidden: String? get() = store(order.filter { it in hidden }).ifEmpty { null }

    companion object {
        val Default = TodayArrangement()

        /** Between two ids in the store. */
        const val SEPARATOR = "."

        /**
         * The stored arrangement, whichever version of the app wrote it: an id this version does
         * not know is ignored, a repeated one counts once, and a card that is not named is shown at
         * its default place, after the card it follows there. So null and a damaged text are the
         * default.
         */
        fun read(order: String?, hidden: String?): TodayArrangement {
            val named = cards(order)
            val complete = TodayCard.entries.filter { it !in named }.fold(named) { cards, card ->
                val before = TodayCard.entries.take(card.ordinal).lastOrNull { it in cards }
                val place = before?.let { cards.indexOf(it) + 1 } ?: 0
                cards.take(place) + card + cards.drop(place)
            }
            return TodayArrangement(complete, cards(hidden).toSet())
        }

        private fun store(cards: List<TodayCard>) = cards.joinToString(SEPARATOR) { it.id }

        private fun cards(stored: String?): List<TodayCard> = stored.orEmpty().split(SEPARATOR)
            .mapNotNull { id -> TodayCard.entries.firstOrNull { it.id == id } }
            .distinct()
    }
}
