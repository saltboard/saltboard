// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
import io.github.saltboard.core.ui.theme.CardTone
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.metricNumber

/**
 * The surface of the one strong card of a screen (android/docs/design.md §1). A tap anywhere on it
 * runs [onOpen], and TalkBack reads [spoken] for all of it: the [content] clears the semantics of
 * its own texts and keeps those of its controls, which stay stops of their own.
 *
 * It adds no padding, so a scene can reach the edge; the texts take [HeroCardPadding].
 *
 * @param onOpen null = not tappable (the shape of the loading card).
 */
@Composable
fun HeroCard(
    spoken: String,
    onOpen: (() -> Unit)?,
    modifier: Modifier = Modifier,
    tone: CardTone = SaltboardTheme.topics.hero,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = MaterialTheme.shapes.extraLarge
    SaltboardCard(
        modifier
            .viewTrendClickable(shape, onOpen)
            .semantics { contentDescription = spoken },
        tone = tone,
        shape = shape,
        content = content,
    )
}

/** Between the edge of a [HeroCard] and its texts. */
val HeroCardPadding =
    PaddingValues(horizontal = SaltboardSpacing.m, vertical = SaltboardSpacing.s)

/**
 * The largest number of the screen with its [unit], on one line at any size.
 *
 * @param muted the quieter text colour, for a number that is no longer current.
 */
@Composable
fun HeroNumber(number: String, unit: String?, tone: CardTone, muted: Boolean = false) {
    val color = if (muted) tone.secondaryContent else tone.content
    val style = MaterialTheme.typography.displayLarge.metricNumber()
    AutoSizeNumber(
        numberWithUnit(
            number,
            unit,
            style,
            unitStyle = MaterialTheme.typography.bodyLarge,
            unitColor = color,
        ),
        style = style.copy(color = color),
        minFontSize = 24.sp,
    )
}
