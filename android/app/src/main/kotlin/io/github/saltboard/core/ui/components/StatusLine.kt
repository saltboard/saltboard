// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.sp

/**
 * What the number above it means, in words ("about usual"). It wraps between words into lines of
 * similar length and is never cut, so it may take more lines in a narrow tile
 * ([WholeWordsText]).
 */
@Composable
fun StatusLine(text: String, modifier: Modifier = Modifier) {
    WholeWordsText(text, statusLineStyle(), modifier)
}

/**
 * The style of a [StatusLine]; its skeleton uses it too. No extra letter spacing: in a third of the
 * row it decides whether a long word ("Ausgeglichen") fits.
 */
@Composable
internal fun statusLineStyle(): TextStyle = MaterialTheme.typography.bodyMedium.copy(
    letterSpacing = 0.sp,
    lineBreak = LineBreak(
        LineBreak.Strategy.Balanced,
        LineBreak.Strictness.Strict,
        LineBreak.WordBreak.Phrase,
    ),
)
