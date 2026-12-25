// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.translucent

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.max

/*
 * Pages run on behind the bars (docs/translucent-bars.md), so the platform's rule, which scrolls a
 * focused item just inside its page, can leave it under one of them: with a keyboard the focus then
 * cannot be seen (WCAG 2.4.11). Here a page scrolls it clear of what covers the page. Only a focus
 * that moves scrolls: a tap on an item gives it none.
 */

/**
 * A [page] whose vertical scroller keeps a focused item clear of the bars it runs on behind
 * ([LocalTranslucentChrome]) and of what [stuck] says stays under the top bar (px: the chips of an
 * activity, a month's header). [SaltboardScreenContent] does it for every screen; a page with
 * something stuck does it again around its scroller.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ClearOfBars(stuck: () -> Int = { 0 }, page: @Composable () -> Unit) {
    val chrome = LocalTranslucentChrome.current
    val density = LocalDensity.current
    val platform = platformSpec()
    val covered by rememberUpdatedState(stuck)
    val spec = remember(chrome, density, platform) {
        with(density) {
            ClearOfBarsSpec(platform, chrome.top.toPx(), chrome.bottom.toPx()) { covered() }
        }
    }
    CompositionLocalProvider(LocalBringIntoViewSpec provides spec, content = page)
}

/**
 * What scrolls sideways inside a page: the pager between periods and rows of chips. No bar covers
 * its ends, so it keeps the platform's rule.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SidewaysScroll(content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalBringIntoViewSpec provides platformSpec(), content = content)

/** The platform's own rule, also inside a page. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun platformSpec(): BringIntoViewSpec =
    LocalBringIntoViewSpec.current.let { (it as? ClearOfBarsSpec)?.platform ?: it }

/**
 * The [platform]'s rule for the part of the page between [top] plus [stuck] and [bottom] (px),
 * which the bars leave free.
 */
@OptIn(ExperimentalFoundationApi::class)
private class ClearOfBarsSpec(
    val platform: BringIntoViewSpec,
    private val top: Float,
    private val bottom: Float,
    private val stuck: () -> Int,
) : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        // Asked in every frame of a scroll and while the page is measured: nothing may follow it.
        val start = top + Snapshot.withoutReadObservation(stuck)
        val free = max(0f, containerSize - start - bottom)
        return platform.calculateScrollDistance(offset - start, size, free)
    }
}
