// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import io.github.saltboard.R
import io.github.saltboard.core.ui.Section
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.translucent.withTranslucentChrome

/*
 * What the pages of cards share (Today, Me): the rhythm of the list and how a card comes and goes.
 */

/** Between two cards, and between the tiles of a row: one rhythm for the whole page. */
val CARD_LIST_GAP = SaltboardSpacing.xs

/**
 * Content padding of a list of cards, the same for its skeleton, so the cards do not move when the
 * data arrives. The wavy refresh bar runs in the space between the top bar and the attribution
 * line and never covers the age of the data.
 */
@Composable
fun cardListPadding(): PaddingValues = PaddingValues(
    start = SaltboardSpacing.gutter,
    end = SaltboardSpacing.gutter,
    top = SaltboardSpacing.m,
    bottom = SaltboardSpacing.l,
).withTranslucentChrome()

/**
 * One card of the list at [key]: its skeleton while it loads ([loading]; null: nothing), "Couldn't
 * load" with Retry when its own request failed, nothing without data. It takes its place with a fade
 * and the cards under it move, so nothing jumps.
 */
fun <T> LazyListScope.cardSection(
    key: String,
    section: Section<T>,
    titleRes: Int,
    onRetry: () -> Unit,
    loading: (@Composable (Modifier) -> Unit)? = null,
    content: @Composable (T, Modifier) -> Unit,
) {
    when (section) {
        Section.Hidden -> Unit

        Section.Loading -> if (loading != null) item(key = key) { loading(Modifier.moving(this)) }

        is Section.Failed -> item(key = key) {
            Box(Modifier.moving(this)) { FailedCard(stringResource(titleRes), onRetry) }
        }

        is Section.Shown -> item(key = key) { content(section.value, Modifier.moving(this)) }
    }
}

/** How a card of the list of [scope] comes, goes and moves when one above it changes. */
@Composable
fun Modifier.moving(scope: LazyItemScope): Modifier {
    val motion = MaterialTheme.motionScheme
    return with(scope) {
        animateItem(
            fadeInSpec = motion.defaultEffectsSpec(),
            placementSpec = motion.defaultSpatialSpec(),
            fadeOutSpec = motion.defaultEffectsSpec(),
        )
    }
}

/** The last line of the list: trends from a watch are no medical advice. */
@Composable
fun DisclaimerLine(modifier: Modifier = Modifier) {
    Text(
        stringResource(R.string.today_disclaimer),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = modifier.fillMaxWidth().padding(top = SaltboardSpacing.xs),
    )
}
