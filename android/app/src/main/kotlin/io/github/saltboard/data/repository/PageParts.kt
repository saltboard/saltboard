// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import io.github.saltboard.data.error.GarminException

/**
 * The parts of one page as they arrive: an immutable class with one typed property per part, which
 * is null while its request is pending, else its result. [S] is the class itself, [K] the enum that
 * names its parts. How they are held: android/docs/patterns.md "Parts".
 */
interface PageParts<S : PageParts<S, K>, K> {
    /**
     * When the live data of each part on hand was fetched (epoch millis); a part with final data or
     * none yet has no entry.
     */
    val fetchedAt: Map<K, Long>

    /** These parts with [ages] as their [fetchedAt]. */
    fun withAges(ages: Map<K, Long>): S
}

/** The place of the part [key] in the parts [S] of a page: how it is read and written. */
open class PartSlot<S : PageParts<S, K>, K, T>(
    val key: K,
    private val read: S.() -> Part<T>?,
    private val write: S.(Part<T>) -> S,
) {
    /** Whether [parts] have a value of this part. */
    fun isLoadedIn(parts: S): Boolean = parts.read() is Part.Loaded

    /**
     * [parts] with [fetched] in this place. A failure never replaces a value: the card keeps it
     * with its age, so the page stays stale and the next refresh asks again (architecture.md
     * section 3).
     */
    fun merge(parts: S, fetched: Fetched<Part<T>>): S {
        if (fetched.value is Part.Failed && isLoadedIn(parts)) return parts
        val age = fetched.updatedAtMillis
        val ages = if (age == null) parts.fetchedAt - key else parts.fetchedAt + (key to age)
        return parts.write(fetched.value).withAges(ages)
    }

    /** [fetched] on its way to this place. */
    fun arrival(fetched: Fetched<Part<T>>): PartArrival<S> = PartArrival(
        fetched.value.errorOrNull,
        isMissingIn = { it.read() == null },
        merge = { merge(it, fetched) },
    )
}

/**
 * A part that has arrived, whatever its type: its [error] (null = loaded) and how it goes into the
 * parts [S] on hand, which may have changed since it was asked for.
 */
class PartArrival<S> internal constructor(
    val error: GarminException?,
    private val isMissingIn: (S) -> Boolean,
    private val merge: (S) -> S,
) {
    /** [parts] with this one, by the rule of [PartSlot.merge]. */
    fun into(parts: S): S = merge(parts)

    /**
     * [parts] with this one if it is still pending there: neither a value nor a failure gives way.
     */
    fun intoGap(parts: S): S = if (isMissingIn(parts)) merge(parts) else parts
}

/** A [PartSlot] with the request that fills it. Each screen says in [load] what it asks for. */
abstract class PartRequest<S : PageParts<S, K>, K, T>(
    key: K,
    read: S.() -> Part<T>?,
    write: S.(Part<T>) -> S,
) : PartSlot<S, K, T>(key, read, write) {
    /**
     * Loads the part for the page of [parts]: its result (failures captured) and the age of its
     * live data, where that counts for the page.
     */
    abstract suspend fun load(
        repository: GarminRepository,
        parts: S,
        refresh: Boolean,
    ): Fetched<Part<T>>

    /** Loads the part for the page of [parts], ready to go into the parts on hand by then. */
    suspend fun arrive(repository: GarminRepository, parts: S, refresh: Boolean): PartArrival<S> =
        arrival(load(repository, parts, refresh))

    /**
     * The part from the cache alone (stale entries included, never the network); null when it is
     * not cached or cannot be read: only the network load decides that a card failed
     * (architecture.md section 10.2 rule 9).
     */
    suspend fun peek(repository: GarminRepository, parts: S): PartArrival<S>? =
        repository.cachedOnly { load(repository, parts, refresh = false) }
            ?.takeIf { it.value is Part.Loaded }
            ?.let(::arrival)
}
