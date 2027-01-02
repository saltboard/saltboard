// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.spoken

import io.github.saltboard.core.ui.Bidi
import io.github.saltboard.spoken.ReaderNode.Flag

/**
 * A place where TalkBack stops, and what it says there: a model of how TalkBack puts a stop
 * together from the nodes, as far as a phone confirmed it (android/docs/spoken-transcripts.md).
 *
 * @property texts what its parts say, one after the other.
 * @property unread the parts with a written text and another description: a phone read the written
 *   text alone, so each description here is one that nobody hears (#543).
 * @property strayActions actions of a part that is no stop: TalkBack's menu lists those of the
 *   stop.
 */
internal class SpokenStop(
    val node: ReaderNode,
    val texts: List<String>,
    val unread: List<ReaderNode>,
    val strayActions: List<String>,
) {
    /** The stop without its state. */
    val words: String = texts.joinToString(", ")

    /** What is heard: the state comes first. */
    val spoken: String = listOfNotNull(node.state, words.ifEmpty { null }).joinToString(", ")

    private val role = node.role ?: node.children.firstNotNullOfOrNull { it.emptyRole() }

    /** "can be tapped" stands for a control without a role. */
    private val tap = when {
        node.tap != null -> "double tap: ${node.tap}"
        role == null && Flag.Clickable in node -> "can be tapped"
        else -> null
    }

    /** The role, the place, the actions and whether a change is announced, one line of a file. */
    private val facts: List<String> = listOfNotNull(
        role,
        node.place,
        "heading".takeIf { Flag.Heading in node },
        "disabled".takeIf { Flag.Disabled in node },
        tap,
        node.longPress?.let { "long press: $it" },
        node.actions.values.takeIf { it.isNotEmpty() }?.joinToString(prefix = "actions: "),
        strayActions.takeIf { it.isNotEmpty() }?.joinToString(prefix = "not in its menu: "),
        "a change is announced".takeIf { Flag.Live in node },
    )

    /** The lines of a transcript. */
    override fun toString(): String = listOfNotNull(
        spoken.ifEmpty { "(nothing)" }.replace("\n", "\n  "),
        facts.takeIf { it.isNotEmpty() }?.joinToString(prefix = "    ", separator = " | "),
        unread.takeIf { it.isNotEmpty() }
            ?.joinToString(prefix = "    not heard: ") { "“${it.description}”" },
    ).joinToString("\n")

    /** Compose gives the role of a control with parts to an empty node of its own beside them. */
    private fun ReaderNode.emptyRole(): String? =
        role.takeIf { written == null && description == null && children.isEmpty() }
}

/**
 * What TalkBack finds on the window of [root], the top one of [windows], in the order of a swipe
 * from stop to stop.
 */
internal class SpokenScreen(val root: ReaderNode, val windows: Int) {
    val stops: List<SpokenStop> = ordered(find(root, inStop = false)).map(::stop)

    /**
     * What the live regions say, by their ids: all texts in them but those of their buttons. A
     * region can be a stop, or hold several.
     */
    val live: Map<Int, String> = root.all().filter { Flag.Live in it }
        .associate { it.id to plain(it.texts().joinToString(", ")) }

    private fun ReaderNode.texts(): List<String> = own()?.let(::listOf)
        ?: children.filterNot { Flag.Clickable in it }.flatMap { it.texts() }

    /** The stop that has TalkBack's focus. */
    val focused: SpokenStop? get() = stops.firstOrNull { Flag.Focused in it.node }

    /**
     * Collects the stops under [node]: what can be tapped, what the app makes a stop, and text
     * that no stop around it reads ([inStop]).
     */
    private fun find(node: ReaderNode, inStop: Boolean): List<ReaderNode> {
        val stop = node.isStop()
        val own = listOf(node).filter { stop || (!inStop && node.own() != null) }
        return own + node.children.flatMap { find(it, inStop || stop) }
    }

    private fun stop(node: ReaderNode): SpokenStop {
        val parts = node.parts()
        return SpokenStop(
            node,
            parts.mapNotNull { it.own() }.map(::plain),
            parts.filter { it.description != null && it.written != null }
                .filter { it.description != it.written },
            (parts - node).flatMap { it.actions.values },
        )
    }

    /** [text] with usual spaces and without the marks of its direction, which no voice reads. */
    private fun plain(text: String): String = Bidi.strip(text).replace(SPACE, " ")

    private fun ReaderNode.isStop() = Flag.Stop in this || Flag.Clickable in this

    /** What a node says itself: the written text before the description (#543). */
    private fun ReaderNode.own(): String? = written ?: description

    /** The nodes that are read at this stop: itself, or its parts that are no stops themselves. */
    private fun ReaderNode.parts(): List<ReaderNode> = if (own() != null) {
        listOf(this)
    } else {
        children.filterNot { it.isStop() }.flatMap { it.parts() }
    }

    /**
     * The order of [found] that Compose asks for: each node names the one it comes before. A node
     * that is in no such chain keeps its place before the next one of the tree.
     */
    private fun ordered(found: List<ReaderNode>): List<ReaderNode> {
        val byId = found.associateBy { it.id }
        val later = found.mapNotNull { it.before }.toSet()
        val chains = found.filter { it.before != null && it.id !in later }
            .flatMap { start -> generateSequence(start) { byId[it.before] }.toList() }
            .distinct().toMutableList()
        found.asReversed().filterNot { it in chains }.forEach { node ->
            val next = found.drop(found.indexOf(node) + 1).firstOrNull()
            chains.add(if (next == null) chains.size else chains.indexOf(next), node)
        }
        return chains
    }
    private companion object {
        val SPACE = Regex("""\p{Zs}""")
    }
}
