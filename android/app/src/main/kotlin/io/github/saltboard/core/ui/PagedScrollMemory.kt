// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow

/**
 * Where the reader is in a paged screen (Today/Day, Week, Month, a metric detail): the first
 * visible item of the page on screen and how far it is scrolled (px). A new page, and the preview
 * of a neighbour during a swipe, opens at the same card and offset instead of jumping to the top.
 * Only reopening the screen from the tab bar starts at the top again ([reset]).
 *
 * Plain fields, not snapshot state: nothing redraws when they change, pages only read them when
 * they are created.
 */
@Stable
class PagedScrollMemory(index: Int = 0, offset: Int = 0) {
    /** Index of the first visible item of the page last read. */
    var index: Int = index
        private set

    /** Scroll offset of that item, px (≥ 0). */
    var offset: Int = offset
        private set

    /** The list of the page on screen, for "scroll to top" on a tab reselect; null between. */
    var current: LazyListState? = null
        internal set

    /** Remembers the reader's position on the page on screen. */
    fun record(index: Int, offset: Int) {
        this.index = index.coerceAtLeast(0)
        this.offset = offset.coerceAtLeast(0)
    }

    /** Back to the top, for the next page: the screen was opened again from the tab bar. */
    fun reset() = record(0, 0)

    companion object {
        /** Keeps the position over configuration changes and process death. */
        val Saver = listSaver<PagedScrollMemory, Int>(
            save = { listOf(it.index, it.offset) },
            restore = { PagedScrollMemory(it[0], it[1]) },
        )
    }
}

/** The screen's [PagedScrollMemory], kept across configuration changes. */
@Composable
fun rememberPagedScrollMemory(): PagedScrollMemory =
    rememberSaveable(saver = PagedScrollMemory.Saver) { PagedScrollMemory() }

/**
 * A list state for the page [page] (a date, a period range), starting where the reader was on the
 * page they came from. Use it for the current page and the swipe previews alike.
 */
@Composable
fun PagedScrollMemory.rememberPageListState(page: Any): LazyListState =
    remember(page) { LazyListState(index, offset) }

/**
 * Records the position of [listState], the list of the page on screen. Call it only while that
 * list shows the page's real cards: a one-item skeleton would clamp the position to the top.
 */
@Composable
fun PagedScrollMemory.TrackPosition(listState: LazyListState) {
    DisposableEffect(listState) {
        current = listState
        onDispose { if (current === listState) current = null }
    }
    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .collect { (index, offset) -> record(index, offset) }
    }
}
