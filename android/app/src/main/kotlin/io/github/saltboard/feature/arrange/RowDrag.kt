// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.arrange

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import io.github.saltboard.data.model.TodayCard
import kotlin.math.sign
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * The movable rows of the page in [list], keyed by [TodayCard.id], and the one a finger has lifted.
 * The lifted row is drawn where the finger holds it, whatever its place in the list is; it changes
 * places with a row once it covers half of it, so the two never change back and forth.
 */
@Stable
internal class RowDrag(
    private val list: LazyListState,
    stored: List<TodayCard>,
    /** The page's own: a row that leaves the window must not take its spring with it. */
    private val scope: CoroutineScope,
) {
    /**
     * The rows from the top: the stored order, or what it becomes when the lifted row is let go.
     */
    var order by mutableStateOf(stored)
        private set

    /** The row under the finger. */
    var lifted by mutableStateOf<TodayCard?>(null)
        private set

    /** The row that was let go and springs to its place. */
    private var settling by mutableStateOf<TodayCard?>(null)
    private var settleJob: Job? = null

    /** Where the top of the [lifted] or [settling] row is drawn, px in the list. */
    private var top by mutableFloatStateOf(0f)

    /** [card] is drawn by [shift], not by the list's own motion. */
    fun moves(card: TodayCard): Boolean = card == lifted || card == settling

    /** How far below its place in the list [card] is drawn, px. */
    fun shift(card: TodayCard): Float {
        if (!moves(card)) return 0f
        return row(card)?.let { top - it.offset } ?: 0f
    }

    private fun row(card: TodayCard): LazyListItemInfo? =
        list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == card.id }

    /** Lifts [card]; false when a second finger tries while another row is up. */
    fun lift(card: TodayCard): Boolean {
        val row = row(card)
        if (row == null || lifted != null) return false
        top = row.offset + shift(card)
        settleJob?.cancel()
        settling = null
        lifted = card
        return true
    }

    /** The finger that holds [card] moved by [distance] px. */
    fun moveBy(card: TodayCard, distance: Float) {
        if (card == lifted) top += distance
    }

    /**
     * Lets [card] go: it springs to its place with [spec]. Returns that place in [order], or null
     * when another row is lifted.
     */
    fun drop(card: TodayCard, spec: FiniteAnimationSpec<Float>): Int? {
        if (card != lifted) return null
        pass()
        settling = card
        lifted = null
        settleJob = scope.launch {
            awaitLayout()
            row(card)?.let { place ->
                animate(top, place.offset.toFloat(), animationSpec = spec) { value, _ ->
                    top = value
                }
            }
            settling = null
        }
        return order.indexOf(card)
    }

    /** The stored order changed; a lifted row keeps the finger's one. */
    fun show(stored: List<TodayCard>) {
        if (lifted == null) reorder(stored)
    }

    /** Moves the lifted row past the rows it covers by half. True when it has a new place. */
    fun pass(): Boolean {
        val card = lifted ?: return false
        val rows = list.layoutInfo.visibleItemsInfo.filter { row -> order.any { it.id == row.key } }
        val keys = rows.map { it.key }
        val at = keys.indexOf(card.id)
        // Not before the list has drawn the last change.
        if (at < 0 || keys != order.map { it.id }.filter { it in keys }) return false
        val bottom = top + rows[at].size
        val below = rows.drop(at + 1).takeWhile { bottom > it.middle }.lastOrNull()
        val above = rows.take(at).takeLastWhile { top < it.middle }.firstOrNull()
        val passed = below ?: above ?: return false
        val place = order.indexOfFirst { it.id == passed.key }
        val others = order - card
        reorder(others.take(place) + card + others.drop(place))
        return true
    }

    private val LazyListItemInfo.middle: Float get() = offset + size / 2f

    /** The page keeps its scroll place; by itself the list would follow its first row. */
    private fun reorder(cards: List<TodayCard>) {
        if (cards == order) return
        list.requestScrollToItem(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset)
        order = cards
    }

    /**
     * How far the lifted row is out of the window, as a share of its height: from -1 above to 1
     * below, 0 inside.
     */
    fun beyondEdge(): Float {
        val row = lifted?.let(::row) ?: return 0f
        val end = list.contentEnd
        val beyond = when {
            top < 0 -> top
            top + row.size > end -> top + row.size - end
            else -> 0f
        }
        return (beyond / row.size).coerceIn(-1f, 1f)
    }

    /** What decides about [pass]: where the row is drawn, and how the list lies under it. */
    fun position(): Any = top to list.layoutInfo
}

/** The end of the area rows are drawn in, px in the list: above what covers its end. */
private val LazyListState.contentEnd: Int
    get() = layoutInfo.viewportEndOffset - layoutInfo.afterContentPadding

/**
 * While a row is lifted: it passes the others ([onPass] each time), and the list scrolls under it
 * when it is held beyond an end of the window, the faster the further.
 */
@Composable
internal fun RowDragEffect(drag: RowDrag, list: LazyListState, onPass: () -> Unit) {
    val perSecond = with(LocalDensity.current) { SCROLL_PER_SECOND.toPx() }
    LaunchedEffect(drag, drag.lifted) {
        if (drag.lifted == null) return@LaunchedEffect
        launch {
            snapshotFlow { sign(drag.beyondEdge()) }.collectLatest { end ->
                if (end == 0f) return@collectLatest
                var before = withFrameNanos { it }
                do {
                    val now = withFrameNanos { it }
                    val speed = drag.beyondEdge() * perSecond
                    val distance = speed * (now - before) / NANOS_PER_SECOND
                    before = now
                    // Not a scroll of its own, which a change of the order would cancel.
                    val scrolled = list.dispatchRawDelta(distance)
                } while (scrolled != 0f)
            }
        }
        snapshotFlow { drag.position() }.collect { if (drag.pass()) onPass() }
    }
}

/**
 * Waits until the list has laid out what changed before the call: what waits for a frame runs
 * before the layout of that frame.
 */
internal suspend fun awaitLayout() = repeat(2) { withFrameNanos { } }

/** Scrolls until the row at [index] is whole in the window. */
internal suspend fun LazyListState.reveal(index: Int) {
    val row = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
    when {
        row == null -> animateScrollToItem(index)

        row.offset < 0 -> animateScrollBy(row.offset.toFloat())

        row.offset + row.size > contentEnd ->
            animateScrollBy((row.offset + row.size - contentEnd).toFloat())
    }
}

/** The speed of the list under a row that is held wholly outside the window. */
private val SCROLL_PER_SECOND = 900.dp
private const val NANOS_PER_SECOND = 1_000_000_000f
