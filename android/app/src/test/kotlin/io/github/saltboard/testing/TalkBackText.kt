// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.testing

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

/**
 * What TalkBack announces for this node of the **unmerged** tree, as Compose hands it to Android
 * accessibility (`AndroidComposeViewAccessibilityDelegateCompat`) and TalkBack reads it: a node
 * that merges its descendants and has semantic children does not expose its own content
 * description (Compose moves it to a fake first child, read before the children's own text);
 * every other node is read by its content description, else by its text, and its children follow;
 * the children of a `clearAndSetSemantics` node are not exposed.
 *
 * The node comes from the unmerged tree (`useUnmergedTree = true`), so its `config` is its own
 * properties only. The parts are joined with ", ". A test that a visible symbol never reaches
 * TalkBack also checks [exposedTexts], since TalkBack's choice between a node's text and its
 * content description can differ by version.
 *
 * This is for a test of one component. What is read on a whole screen, from the nodes that Android
 * gets, is in the spoken transcripts (android/docs/spoken-transcripts.md).
 */
fun SemanticsNode.talkBackText(): String {
    val description = config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull()
    val text = config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text
    val own = description ?: text
    val parts = listOfNotNull(own) + accessibilityChildren().map { it.talkBackText() }
    return parts.filter { it.isNotEmpty() }.joinToString(", ")
}

/**
 * The children accessibility sees: none under `clearAndSetSemantics` (the unmerged tree of a test
 * still lists them), otherwise the unmerged children.
 */
private fun SemanticsNode.accessibilityChildren(): List<SemanticsNode> =
    if (config.isClearingSemantics) emptyList() else children

/**
 * The nodes under this one that TalkBack would stop on by themselves although this one is a stop:
 * each merges its descendants and so is not part of this node. Empty for a card with one stop.
 */
fun SemanticsNode.stopsInside(): List<SemanticsNode> = accessibilityChildren().flatMap {
    if (it.config.isMergingSemanticsOfDescendants) listOf(it) else it.stopsInside()
}

/**
 * Every text this node and its descendants hand to accessibility services (the unmerged tree's
 * [SemanticsProperties.Text]), whether a screen reader reads it or its content description.
 */
fun SemanticsNode.exposedTexts(): List<String> =
    config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
        accessibilityChildren().flatMap { it.exposedTexts() }

/**
 * Fails unless TalkBack reads this node as exactly [spoken], once, and the node and its children
 * hand it no text of their own: a visible unit symbol never reaches a screen reader.
 */
fun SemanticsNode.assertReadsOnly(spoken: String) {
    assertEquals(spoken, talkBackText())
    val texts = exposedTexts()
    assertTrue("exposed: $texts", texts.isEmpty())
}
