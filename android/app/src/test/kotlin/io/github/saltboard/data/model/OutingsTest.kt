// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The groups of joined sessions, and "Undo", which takes back one edit and no other. */
class OutingsTest {
    private fun Outings.change(edit: (Outings) -> Outings) = OutingsChange(this, edit(this))

    @Test
    fun joiningMergesTheGroupsItTouches() {
        val two = Outings().join(listOf(1, 2))
        assertEquals(listOf(1L, 2L), two.partsOf(2))
        assertEquals(emptyList<Long>(), two.partsOf(3))
        assertEquals(listOf(listOf(1L, 2L, 3L)), two.join(listOf(2, 3)).joined)
        val others = two.join(listOf(8, 9))
        assertEquals(listOf(listOf(1L, 2L), listOf(8L, 9L)), others.joined)
        assertEquals(1, others.join(listOf(1, 9)).joined.size)
        assertEquals(two, two.join(listOf(5)))
    }

    @Test
    fun anOutingOfOneIsNone() {
        val three = Outings().join(listOf(1, 2, 3))
        assertEquals(listOf(listOf(1L, 3L)), three.without(2).joined)
        assertEquals(Outings(), three.without(2).without(1))
        assertEquals(three, three.without(7))
    }

    /** Separating is a decision: the list does not offer to take it back at once. */
    @Test
    fun separatedSessionsAreKeptApart() {
        val apart = Outings().join(listOf(1, 2)).separate(2)
        assertEquals(emptyList<List<Long>>(), apart.joined)
        assertTrue(apart.areApart(1, 2))
        // Joining them by hand is a new decision.
        assertEquals(Outings().join(listOf(1, 2)), apart.join(listOf(1, 2)))
        assertEquals(Outings(), Outings().separate(3))
    }

    @Test
    fun keepingApartReplacesWhatItCovers() {
        val kept = Outings().keepApart(listOf(1, 2)).keepApart(listOf(1, 2, 3))
        assertEquals(listOf(listOf(1L, 2L, 3L)), kept.apart)
        assertEquals(listOf(listOf(1L, 3L)), kept.without(2).apart)
        assertEquals(Outings(), Outings().keepApart(listOf(1)))
    }

    /** Joined sessions that come back: what the person has chosen since then is left as it is. */
    @Test
    fun anOlderStateGivesWayToANewerOne() {
        val older = Outings(
            joined = listOf(listOf(1, 2, 3), listOf(4, 5)),
            apart = listOf(listOf(6, 7)),
        )
        assertEquals(older, Outings().withOlder(older))
        assertEquals(older, older.withOlder(Outings()))
        val joined = Outings().join(listOf(3, 8)).join(listOf(6, 7)).withOlder(older)
        val groups = setOf(listOf(1L, 2L), listOf(4L, 5L), listOf(3L, 8L), listOf(6L, 7L))
        assertEquals(groups, joined.joined.toSet())
        assertEquals(emptyList<List<Long>>(), joined.apart)
        val apart = Outings().keepApart(listOf(4, 5)).withOlder(older)
        assertEquals(listOf(listOf(1L, 2L, 3L)), apart.joined)
        assertEquals(listOf(listOf(6L, 7L), listOf(4L, 5L)), apart.apart)
    }

    @Test
    fun undoTakesBackItsOwnEditAndNoOther() {
        val start = Outings().join(listOf(8, 9))
        val join = start.change { it.join(listOf(1, 2)) }
        val later = join.after.join(listOf(5, 6)).keepApart(listOf(3, 4))
        val undone = checkNotNull(later.undo(join))
        assertEquals(setOf(listOf(8L, 9L), listOf(5L, 6L)), undone.joined.toSet())
        assertEquals(listOf(listOf(3L, 4L)), undone.apart)

        val apart = later.change { it.separate(5) }
        assertEquals(later.joined.toSet(), checkNotNull(apart.after.undo(apart)).joined.toSet())
        assertEquals(later.apart, checkNotNull(apart.after.undo(apart)).apart)
    }

    /** A join that added to an older one goes back to the older one. */
    @Test
    fun undoingALargerJoinKeepsTheSmaller() {
        val two = Outings().join(listOf(1, 2))
        val join = two.change { it.join(listOf(1, 2, 3)) }
        assertEquals(two, join.after.undo(join))
    }

    @Test
    fun anEditThatAnotherBuiltOnCannotBeUndone() {
        val join = Outings().change { it.join(listOf(1, 2)) }
        assertNull(join.after.join(listOf(2, 3)).undo(join))
        assertNull(join.after.separate(1).undo(join))
        val separate = join.after.change { it.separate(1) }
        assertNull(separate.after.join(listOf(2, 3)).undo(separate))
    }

    @Test
    fun aChangeKnowsWhatItDid() {
        val join = Outings().change { it.join(listOf(1, 2)) }
        assertEquals(OutingsEdit.Joined, join.edit)
        assertEquals(listOf(1L, 2L), join.ids)
        val separate = join.after.change { it.separate(1) }
        assertEquals(OutingsEdit.Separated, separate.edit)
        assertEquals(OutingsEdit.KeptApart, Outings().change { it.keepApart(listOf(1, 2)) }.edit)
    }
}
