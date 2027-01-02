// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.spoken

import io.github.saltboard.spoken.ReaderNode.Flag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * How [SpokenScreen] and [SpokenChange] put together what TalkBack says, on the nodes of places
 * where a phone was heard (android/docs/spoken-transcripts.md, "What the model is built on").
 */
class SpokenScreenTest {
    private fun node(
        id: Int,
        vararg children: ReaderNode,
        written: String? = null,
        description: String? = null,
        state: String? = null,
        role: String? = null,
        before: Int? = null,
        flags: Set<Flag> = emptySet(),
    ) = ReaderNode(
        id = id,
        written = written,
        description = description,
        state = state,
        role = role,
        before = before,
        actions = emptyMap(),
        tap = null,
        longPress = null,
        flags = flags,
        place = null,
        children = children.toList(),
    )

    private val control = setOf(Flag.Stop, Flag.Clickable)

    private fun screen(vararg nodes: ReaderNode) = SpokenScreen(node(-1, *nodes), windows = 1)

    /** The chip "Time of day" of the Share screen (#543). */
    @Test
    fun theWrittenTextIsReadAndNotItsDescription() {
        val label = node(2, written = "Time of day", description = "Time of day: daylight")
        val role = node(3, role = "checkbox")
        val stop = screen(node(1, label, role, state = "Selected", flags = control)).stops.single()
        assertEquals("Selected, Time of day", stop.spoken)
        assertEquals(listOf(label), stop.unread)
        assertEquals(
            "Selected, Time of day\n    checkbox | can be tapped\n" +
                "    not heard: “Time of day: daylight”",
            "$stop",
        )
    }

    /** A card reads its parts, but not a button in it, which is a stop of its own. */
    @Test
    fun aStopReadsItsPartsButNotTheStopsInIt() {
        val button = node(3, node(4, description = "Share"), flags = control)
        val card = node(1, node(2, written = "Steps"), button, flags = control)
        assertEquals(listOf("Steps", "Share"), screen(card).stops.map { it.spoken })
    }

    /** The bars come after the page in the tree, and Compose names who comes before whom. */
    @Test
    fun theOrderIsTheOneThatComposeGives() {
        val page = node(1, written = "Page", flags = setOf(Flag.Stop))
        val loose = node(2, description = "Loose")
        val end = node(3, written = "End", flags = setOf(Flag.Stop))
        val title = node(4, written = "Title", before = 1, flags = setOf(Flag.Stop))
        val order = screen(page.copy(before = 3), loose, end, title).stops.map { it.spoken }
        assertEquals(listOf("Title", "Page", "Loose", "End"), order)
    }

    /** The arrow to the day before (#541): its new name, then the title. */
    @Test
    fun theFocusedStopIsReadBeforeTheLiveRegion() {
        fun bar(day: String, target: String) = screen(
            node(1, description = day, flags = control + Flag.Live),
            node(2, node(3, description = target), flags = control + Flag.Focused),
        )
        val before = bar("Today", "Previous day, Wednesday")
        val change = SpokenChange(
            step = Tap("Previous day"),
            stop = before.stops[1],
            before = before,
            after = bar("Yesterday", "Previous day, Tuesday"),
            changed = setOf(1, 3),
            messages = emptyList(),
        )
        assertEquals(
            listOf("Previous day, Tuesday (the focused stop)", "Yesterday"),
            change.said,
        )
    }

    /** A chosen lap says "Selected" once, and nothing says what Android was not told. */
    @Test
    fun aNewStateIsReadAloneAndOnlyWhenReported() {
        fun chip(state: String) = screen(
            node(1, node(2, description = "Lap 2"), state = state, flags = control + Flag.Focused),
        )
        val before = chip("Not selected")
        fun change(changed: Set<Int>) = SpokenChange(
            step = Tap("Lap 2"),
            stop = before.stops.single(),
            before = before,
            after = chip("Selected"),
            changed = changed,
            messages = emptyList(),
        )
        assertEquals(listOf("Selected (the state of the focused stop)"), change(setOf(1)).said)
        assertEquals(emptyList<String>(), change(emptySet()).said)
        assertNull(change(setOf(1)).renamed)
    }
}
