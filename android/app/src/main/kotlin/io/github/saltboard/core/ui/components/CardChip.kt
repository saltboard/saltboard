// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.SaltboardCorners
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.tabularNumbers

/**
 * A short fact on a coloured card ("Last night: Good 87", "Average score 73") on the page's colour,
 * so it reads as a label and not as a button. A pill: one line at 100 % font has round ends, and a
 * longer text takes more lines between corners of the same radius ([ChipCorner]).
 */
@Composable
fun CardChip(text: String, modifier: Modifier = Modifier) {
    WholeWordsText(
        text,
        MaterialTheme.typography.labelLarge.tabularNumbers(),
        modifier
            .clip(SaltboardCorners.Circular.shape(ChipCorner))
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = SaltboardSpacing.s, vertical = SaltboardSpacing.xxs),
        color = MaterialTheme.colorScheme.onSurface,
    )
}

/** Half the height of a one-line chip. It does not grow with the chip, or it would cut the text. */
internal val ChipCorner = 14.dp
