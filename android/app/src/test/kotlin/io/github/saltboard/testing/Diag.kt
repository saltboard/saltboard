// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.testing

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.ComposeTestRule
import java.io.File

fun ComposeTestRule.diag(label: String) {
    val nodes = onAllNodes(SemanticsMatcher("any") { true }, useUnmergedTree = true)
        .fetchSemanticsNodes()
    val out = nodes.mapNotNull { n ->
        val t = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("/") { it.text }
        val d = n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString("/")
        if (t == null && d == null) null else "${t.orEmpty()}${d?.let { "{$it}" }.orEmpty()}"
    }
    File("/tmp/diag.txt").appendText(
        "DIAG $label :: ${out.joinToString(" | ").replace("\n", " ").take(2500)}\n",
    )
}
