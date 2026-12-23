// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.model

import kotlinx.serialization.Serializable

/**
 * The sessions the user joined into one outing: groups of activity ids and nothing else, not even
 * an order (a screen sorts them by their start). It is the first data a person creates in the app
 * (docs/adr/0018-joined-sessions-stay-on-the-phone.md); Garmin Connect does not know about it.
 */
@Serializable
data class Outings(
    val version: Int = FORMAT_VERSION,
    /** Each activity is in one group at most, and a group has at least two. */
    val joined: List<List<Long>> = emptyList(),
) {
    /** The sessions joined with [id], itself included; empty when it stands alone. */
    fun partsOf(id: Long): List<Long> = joined.firstOrNull { id in it }.orEmpty()

    /** Joins [ids] and whatever each of them is already joined with. */
    fun join(ids: List<Long>): Outings {
        val (touched, others) = joined.partition { group -> group.any { it in ids } }
        val parts = (touched.flatten() + ids).distinct()
        return if (parts.size < 2) this else copy(joined = others + listOf(parts))
    }

    /** Takes the outing of [id] apart again. */
    fun separate(id: Long): Outings = copy(joined = joined.filterNot { id in it })

    /** Without the activity [id], which Garmin no longer has; a single one left stands alone. */
    fun without(id: Long): Outings =
        copy(joined = joined.map { group -> group - id }.filter { it.size >= 2 })

    companion object {
        /** Raised when the file's shape changes; a file of another version is not read. */
        const val FORMAT_VERSION = 1
    }
}
