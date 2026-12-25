// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.me

import io.github.saltboard.data.activities.ActivityIndex
import io.github.saltboard.data.activities.PastSport
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.HrvSummary
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.Part
import io.github.saltboard.data.repository.loadPart
import io.github.saltboard.data.repository.map
import java.time.LocalDate

/** One request behind Me's cards ([MeRequests]). */
enum class MePart {
    Days,
    Nights,
    Hrv,
    Vo2Max,
    FitnessAge,
    WeighIn,
    DaysBefore,
    NightsBefore,
    Months,
}

/**
 * The parts of Me as they arrive. A part is null while its request is pending, else its result; a
 * card is built once every part it reads is there ([MeModelBuilder.build]).
 *
 * @property daysBefore the days that the last weeks are compared with, as [nightsBefore].
 * @property months the person's own months ([MonthsRead]).
 * @property pastAges the fitness ages of half a year that are on the phone ([PastAges]).
 * @property activities the activity index as it lies on the phone; null when there is none.
 * @property pastSports the sports that are over, as far as the phone knows ([pastSports]).
 * @property fetchedAt when the live data of each part was fetched (epoch millis).
 */
data class MeParts(
    val today: LocalDate,
    val days: Part<List<DailySummaryV2>>? = null,
    val nights: Part<List<DailySleep>>? = null,
    val hrv: Part<List<HrvSummary>>? = null,
    val vo2: Part<Vo2Read>? = null,
    val fitnessAge: Part<DatedAge>? = null,
    val weighIn: Part<WeightEntry?>? = null,
    val daysBefore: Part<List<DailySummaryV2>>? = null,
    val nightsBefore: Part<List<DailySleep>>? = null,
    val months: Part<MonthsRead>? = null,
    val pastAges: Map<LocalDate, Double> = emptyMap(),
    val activities: ActivityIndex? = null,
    val pastSports: List<PastSport> = emptyList(),
    val fetchedAt: Map<MePart, Long> = emptyMap(),
) {
    private val all
        get() = listOf(
            days,
            nights,
            hrv,
            vo2,
            fitnessAge,
            weighIn,
            daysBefore,
            nightsBefore,
            months,
        )

    /** A part has loaded: there is something to show. */
    val anyLoaded: Boolean get() = all.any { it is Part.Loaded }

    /** These parts with "Show weight" off. */
    fun withoutWeighIn(): MeParts = copy(weighIn = null, fetchedAt = fetchedAt - MePart.WeighIn)

    /** The errors of the parts that failed with nothing cached. */
    val errors: List<GarminException> get() = all.mapNotNull { it?.errorOrNull }

    /**
     * Fetch time of the oldest live data on hand ("as of 14:05"); null when all is final. Not the
     * HRV's, which is read until the last night has a status and is final then ([MeLoader.hrv]).
     */
    val updatedAtMillis: Long? get() = (fetchedAt - MePart.Hrv).values.minOrNull()
}

/** The request of one part and where its result goes. */
class MeRequest<T>(
    val key: MePart,
    private val call: suspend MeLoader.(LocalDate, Boolean) -> T,
    private val read: MeParts.() -> Part<T>?,
    private val write: MeParts.(Part<T>) -> MeParts,
) {
    /** The part of [today] from the cache when it is fresh, else from Garmin; never throws. */
    suspend fun load(
        repository: GarminRepository,
        loader: MeLoader,
        today: LocalDate,
        refresh: Boolean,
    ): Arrived {
        val fetched = repository.withDataAge { loadPart { loader.call(today, refresh) } }
        return Arrived(fetched.value.errorOrNull) {
            it.with(fetched.value, fetched.updatedAtMillis)
        }
    }

    /**
     * The part from the cache alone, stale or not: that of [today], else the newest that one of the
     * last days left there, with its age ([GarminRepository.newestCached]); null without any.
     */
    suspend fun peek(repository: GarminRepository, loader: MeLoader, today: LocalDate): Arrived? =
        repository.newestCached(today) { day ->
            load(repository, loader, day, refresh = false).takeIf { it.error == null }
        }

    /** Whether [parts] have the value of this part. */
    fun isIn(parts: MeParts): Boolean = parts.read() is Part.Loaded

    /** A failure never replaces a value: the card keeps it, with its age. */
    private fun MeParts.with(part: Part<T>, updatedAtMillis: Long?): MeParts {
        if (part is Part.Failed && this.read() is Part.Loaded) return this
        val ages = updatedAtMillis?.let { fetchedAt + (key to it) } ?: (fetchedAt - key)
        return this.write(part).copy(fetchedAt = ages)
    }
}

/** A part that has arrived: its [error] (null = loaded) and how it goes into the parts on hand. */
class Arrived(val error: GarminException?, private val apply: (MeParts) -> MeParts) {
    fun into(parts: MeParts): MeParts = apply(parts)
}

/** The requests of Me, one per [MePart]. */
object MeRequests {
    private val days: MeRequest<List<DailySummaryV2>> =
        MeRequest(MePart.Days, MeLoader::days, { days }) { copy(days = it) }
    private val nights: MeRequest<List<DailySleep>> =
        MeRequest(MePart.Nights, MeLoader::nights, { nights }) { copy(nights = it) }
    private val hrv: MeRequest<List<HrvSummary>> =
        MeRequest(MePart.Hrv, MeLoader::hrv, { hrv }) { copy(hrv = it) }

    /** A read keeps the older years that an earlier one found. */
    val vo2: MeRequest<Vo2Read> = MeRequest(MePart.Vo2Max, MeLoader::vo2, { vo2 }) { part ->
        val shown = vo2?.valueOrNull
        copy(vo2 = part.map { it.over(shown) })
    }
    private val fitnessAge: MeRequest<DatedAge> =
        MeRequest(MePart.FitnessAge, MeLoader::fitnessAge, { fitnessAge }) { copy(fitnessAge = it) }

    /** Only with "Show weight" on. */
    val weighIn: MeRequest<WeightEntry?> =
        MeRequest(MePart.WeighIn, MeLoader::weighIn, { weighIn }) { copy(weighIn = it) }

    private val daysBefore: MeRequest<List<DailySummaryV2>> =
        MeRequest(MePart.DaysBefore, { d, _ -> daysBefore(d) }, { daysBefore }) {
            copy(daysBefore = it)
        }
    private val nightsBefore: MeRequest<List<DailySleep>> =
        MeRequest(MePart.NightsBefore, { d, _ -> nightsBefore(d) }, { nightsBefore }) {
            copy(nightsBefore = it)
        }

    /** What the last weeks are compared with: once "Over the last months" comes into view. */
    val compared: List<MeRequest<*>> = listOf(daysBefore, nightsBefore)

    /** The own months, once their card comes into view. */
    val months: MeRequest<MonthsRead> =
        MeRequest(MePart.Months, { d, _ -> months(d) }, { months }) { copy(months = it) }

    /** What Me always reads: everything but the [weighIn] and the past further down. */
    val always: List<MeRequest<*>> = listOf(days, nights, hrv, vo2, fitnessAge)
}
