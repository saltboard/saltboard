// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.arrange

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.saltboard.core.time.AppClock
import io.github.saltboard.data.model.TodayArrangement
import io.github.saltboard.data.model.TodayCard
import io.github.saltboard.data.prefs.AppPreferences
import io.github.saltboard.data.repository.DayCall
import io.github.saltboard.data.repository.DayCalls
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.loadPart
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the page shows. */
data class ArrangeTodayUiState(
    /** Null until the setting is read. */
    val arrangement: TodayArrangement? = null,
    /** The cards whose values the watch has never sent, as far as the phone knows. */
    val withoutData: Set<TodayCard> = emptySet(),
)

/** Every change is stored at once; Today follows the stored arrangement. */
class ArrangeTodayViewModel(
    private val preferences: AppPreferences,
    private val repository: GarminRepository,
    private val clock: AppClock,
) : ViewModel() {
    private val withoutData = MutableStateFlow<Set<TodayCard>>(emptySet())

    val state: StateFlow<ArrangeTodayUiState> =
        combine(preferences.todayArrangement, withoutData) { arrangement, missing ->
            ArrangeTodayUiState(arrangement, missing)
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS),
            ArrangeTodayUiState(),
        )

    init {
        viewModelScope.launch {
            withoutData.value = CardsWithoutData.of(
                days = saved(DayCalls.contextDays),
                nights = saved(DayCalls.contextSleep),
            )
        }
    }

    /** Today's [call] from the cache, never from Garmin; null when it is not on the phone. */
    private suspend fun <T> saved(call: DayCall<T>): T? =
        repository.cachedOnly { loadPart { call.load(repository, clock.today()) } }?.valueOrNull

    /** Puts [card] at the place [index] of all cards. */
    fun move(card: TodayCard, index: Int) = edit { it.moved(card, index) }

    /** Moves [card] by [steps] places, from where it is stored: two quick steps count twice. */
    fun step(card: TodayCard, steps: Int) = edit { it.moved(card, it.order.indexOf(card) + steps) }

    fun show(card: TodayCard, shown: Boolean) = edit { it.withCard(card, shown) }

    /** Stores [arrangement] whole: the default, or the one before it again. */
    fun set(arrangement: TodayArrangement) = edit { arrangement }

    private fun edit(change: (TodayArrangement) -> TodayArrangement) {
        viewModelScope.launch { preferences.editTodayArrangement(change) }
    }

    private companion object {
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
