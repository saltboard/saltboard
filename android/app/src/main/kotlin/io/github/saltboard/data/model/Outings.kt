// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.model

/**
 * The sessions the user joined into one outing, and those they chose to keep apart: groups of
 * activity ids and nothing else, not even an order (a screen sorts them by their start). Only the
 * phone has them (docs/adr/0018-joined-sessions-stay-on-the-phone.md); Garmin Connect does not.
 */
data class Outings(
    /** Each activity is in one group at most, and a group has at least two. */
    val joined: List<List<Long>> = emptyList(),
    /** Sessions that are not offered to be joined with each other; joining by hand still works. */
    val apart: List<List<Long>> = emptyList(),
) {
    val isEmpty: Boolean get() = joined.isEmpty() && apart.isEmpty()

    /** The sessions joined with [id], itself included; empty when it stands alone. */
    fun partsOf(id: Long): List<Long> = joined.firstOrNull { id in it }.orEmpty()

    /** Joins [ids] and whatever each of them is already joined with. */
    fun join(ids: List<Long>): Outings {
        val (touched, others) = joined.partition { group -> group.any { it in ids } }
        val parts = (touched.flatten() + ids).distinct()
        if (parts.size < 2) return this
        return copy(
            joined = others + listOf(parts),
            apart = apart.filterNot { parts.containsAll(it) },
        )
    }

    /** Remembers that [ids] are separate sessions, so they are not offered again. */
    fun keepApart(ids: List<Long>): Outings {
        if (ids.size < 2) return this
        return copy(apart = apart.filterNot { ids.containsAll(it) } + listOf(ids))
    }

    /**
     * These with the groups of [older], an earlier state of the same account, where they say
     * nothing else: a session is in the group it is in here, and sessions kept apart here are not
     * joined by [older].
     */
    fun withOlder(older: Outings): Outings {
        val taken = joined.flatten().toSet()
        val stillJoined = older.joined.map { it - taken }.filter { group ->
            group.size >= 2 && apart.none { kept -> kept.count { it in group } >= 2 }
        }
        val stillApart = older.apart.filterNot { kept -> joined.any { it.containsAll(kept) } }
        return Outings(stillJoined + joined, (stillApart + apart).distinct())
    }

    /** Whether the user chose to keep [a] and [b] separate. */
    fun areApart(a: Long, b: Long): Boolean = apart.any { a in it && b in it }

    /**
     * Takes the outing of [id] apart again. Its sessions are then kept separate: an offer to join
     * them would only ask to take that back.
     */
    fun separate(id: Long): Outings {
        val parts = partsOf(id)
        return copy(joined = joined.filterNot { id in it }).keepApart(parts)
    }

    /** Without the activity [id], which Garmin no longer has; a single one left stands alone. */
    fun without(id: Long): Outings {
        fun List<List<Long>>.without() = map { group -> group - id }.filter { it.size >= 2 }
        return copy(joined = joined.without(), apart = apart.without())
    }

    /**
     * Takes [change] back and leaves every other one as it is. Null when it can no longer be told
     * apart from what came after it: a group it made is not there any more, or an activity of a
     * group it took away is in another one now.
     */
    fun undo(change: OutingsChange): Outings? {
        val joinedBefore = undone(joined, change.before.joined, change.after.joined) ?: return null
        val apartBefore = undone(apart, change.before.apart, change.after.apart) ?: return null
        val ids = joinedBefore.flatten()
        val inOneGroupEach = ids.size == ids.toSet().size
        return copy(joined = joinedBefore, apart = apartBefore).takeIf { inOneGroupEach }
    }

    /**
     * [now] with the groups of [after] that are not in [before] swapped back; null without them.
     */
    private fun undone(
        now: List<List<Long>>,
        before: List<List<Long>>,
        after: List<List<Long>>,
    ): List<List<Long>>? {
        val made = after - before.toSet()
        if (!now.containsAll(made)) return null
        return (now - made.toSet() + (before - after.toSet())).distinct()
    }
}

/** What an edit of the joined sessions did, for the words beside its "Undo". */
enum class OutingsEdit { Joined, Separated, KeptApart }

/** One edit: the joins [before] and [after] it, which [Outings.undo] takes back on its own. */
data class OutingsChange(val before: Outings, val after: Outings) {
    /** The ids of the groups the edit made or took away. */
    val ids: List<Long>
        get() {
            val (old, new) = groups(before) to groups(after)
            return ((new - old) + (old - new)).flatten().distinct()
        }

    val edit: OutingsEdit
        get() = when {
            (after.joined - before.joined.toSet()).isNotEmpty() -> OutingsEdit.Joined
            (before.joined - after.joined.toSet()).isNotEmpty() -> OutingsEdit.Separated
            else -> OutingsEdit.KeptApart
        }

    /** The same edit when Garmin no longer has the activity [id]. */
    fun without(id: Long): OutingsChange = OutingsChange(before.without(id), after.without(id))

    private fun groups(outings: Outings): Set<List<Long>> = (outings.joined + outings.apart).toSet()
}

/** What the screen that comes next says about an edit of the joined sessions. */
sealed interface OutingsNotice {
    /** The edit is stored; the message offers "Undo". */
    data class Done(val change: OutingsChange) : OutingsNotice

    /** The edit could not be stored (disk full). */
    data object NotStored : OutingsNotice
}
