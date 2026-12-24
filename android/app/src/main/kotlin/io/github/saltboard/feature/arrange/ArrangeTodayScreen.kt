// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.arrange

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.saltboard.R
import io.github.saltboard.core.ui.components.CARD_LIST_GAP
import io.github.saltboard.core.ui.components.SaltboardMainTopBar
import io.github.saltboard.core.ui.components.announcePolitely
import io.github.saltboard.core.ui.components.cardListPadding
import io.github.saltboard.core.ui.components.rememberTopBarScroll
import io.github.saltboard.core.ui.components.saltboardButtonShapes
import io.github.saltboard.core.ui.components.scrollsTopBar
import io.github.saltboard.core.ui.haptics.SaltboardHaptic
import io.github.saltboard.core.ui.haptics.perform
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.translucent.SaltboardScreenContent
import io.github.saltboard.core.ui.translucent.saltboardScaffoldInsets
import io.github.saltboard.data.model.TodayArrangement
import io.github.saltboard.data.model.TodayCard
import io.github.saltboard.di.saltboardViewModel
import kotlinx.coroutines.launch

/** What the page does with a card; each change is stored at once. */
internal class ArrangeActions(
    /** Puts a card at a place among all of them. */
    val move: (TodayCard, Int) -> Unit,
    /** Moves a card by some places. */
    val step: (TodayCard, Int) -> Unit,
    val show: (TodayCard, Boolean) -> Unit,
    /** Replaces the whole arrangement: the default, or the one before it again. */
    val set: (TodayArrangement) -> Unit,
)

/**
 * ARRANGE TODAY (docs/ux-home.md section 4.1): the order of Today's cards and which of them show, as
 * one list. The steps and the day's activity stand first and are named as fixed.
 */
@Composable
fun ArrangeTodayScreen(onBack: () -> Unit) {
    val viewModel = saltboardViewModel {
        ArrangeTodayViewModel(it.preferences, it.repository, it.clock)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val actions = remember(viewModel) {
        ArrangeActions(viewModel::move, viewModel::step, viewModel::show, viewModel::set)
    }
    ArrangeTodayContent(state, actions, onBack)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ArrangeTodayContent(
    state: ArrangeTodayUiState,
    actions: ArrangeActions,
    onBack: () -> Unit,
) {
    val topBarScroll = rememberTopBarScroll()
    val snackbar = remember { SnackbarHostState() }
    Scaffold(
        contentWindowInsets = saltboardScaffoldInsets(),
        topBar = {
            SaltboardMainTopBar(
                title = stringResource(R.string.arrange_title),
                subtitle = null,
                onBack = onBack,
                scroll = topBarScroll,
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        SaltboardScreenContent(padding) {
            // Read in a few milliseconds; until then the page is empty.
            state.arrangement?.let { arrangement ->
                CardList(
                    arrangement,
                    state.withoutData,
                    actions,
                    snackbar,
                    Modifier.fillMaxSize().scrollsTopBar(topBarScroll),
                )
            }
        }
    }
}

@Composable
private fun CardList(
    arrangement: TodayArrangement,
    withoutData: Set<TodayCard>,
    actions: ArrangeActions,
    snackbar: SnackbarHostState,
    modifier: Modifier,
) {
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val drag = remember(list) { RowDrag(list, arrangement.order, scope) }
    val haptics = LocalHapticFeedback.current
    RowDragEffect(drag, list) { haptics.perform(SaltboardHaptic.RowPassed) }

    // The row moved by a button or an action: it is said where it is now, and it stays in view.
    var stepped by remember { mutableStateOf<TodayCard?>(null) }
    LaunchedEffect(arrangement.order) {
        drag.show(arrangement.order)
        val card = stepped ?: return@LaunchedEffect
        stepped = null
        awaitLayout()
        list.reveal(ROWS_ABOVE + arrangement.order.indexOf(card))
    }
    val restored = stringResource(R.string.arrange_restored)
    val undo = stringResource(R.string.share_sessions_undo)
    // An older "Undo" would take back more than the restoring.
    val changed = { snackbar.currentSnackbarData?.dismiss() ?: Unit }
    LazyColumn(
        state = list,
        modifier = modifier,
        contentPadding = cardListPadding(),
        verticalArrangement = Arrangement.spacedBy(CARD_LIST_GAP),
    ) {
        item(key = "hint") { Hint() }
        item(key = "steps") {
            FixedRow(stringResource(R.string.today_steps_title)) { StepsBadge() }
        }
        item(key = "activity") {
            FixedRow(stringResource(R.string.arrange_activity)) { ActivityBadge() }
        }
        itemsIndexed(drag.order, key = { _, card -> card.id }) { index, card ->
            val place = RowPlace(index + 1, drag.order.size)
            val step = announced(card, place) { steps ->
                changed()
                stepped = card
                actions.step(card, steps)
            }
            ArrangeRow(
                card = card,
                place = place,
                shown = card !in arrangement.hidden,
                note = note(card, withoutData),
                lifted = card == drag.lifted,
                onShow = { shown ->
                    changed()
                    actions.show(card, shown)
                },
                onStep = step,
                modifier = Modifier.rowMotion(this, card, drag),
                rowDrag = Modifier.lifts(card, drag, longPress = true) { to ->
                    changed()
                    actions.move(card, to)
                },
                handleDrag = Modifier.lifts(card, drag, longPress = false) { to ->
                    changed()
                    actions.move(card, to)
                },
            )
        }
        item(key = "restore") {
            RestoreButton(enabled = !arrangement.isDefault) {
                actions.set(TodayArrangement.Default)
                scope.launch {
                    val result = snackbar.showSnackbar(
                        restored,
                        actionLabel = undo,
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) actions.set(arrangement)
                }
            }
        }
    }
}

/** [onStep], which moves [card] by a number of places, and the new place in words for TalkBack. */
@Composable
private fun announced(card: TodayCard, place: RowPlace, onStep: (Int) -> Unit): (Int) -> Unit {
    val view = LocalView.current
    val before = spokenPlace(card, place.copy(position = (place.position - 1).coerceAtLeast(1)))
    val after =
        spokenPlace(card, place.copy(position = (place.position + 1).coerceAtMost(place.count)))
    return { steps ->
        onStep(steps)
        view.announcePolitely(if (steps < 0) before else after)
    }
}

/** Why a card that is switched on is not on Today. */
@Composable
private fun note(card: TodayCard, withoutData: Set<TodayCard>): String? = when (card) {
    TodayCard.NewVo2Max -> stringResource(R.string.arrange_estimate_day)
    in withoutData -> stringResource(R.string.arrange_no_data)
    else -> null
}

/** The lifted row follows the finger over the others, which spring to their places. */
@Composable
private fun Modifier.rowMotion(scope: LazyItemScope, card: TodayCard, drag: RowDrag): Modifier {
    if (drag.moves(card)) {
        return zIndex(1f).graphicsLayer { translationY = drag.shift(card) }
    }
    val spring = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    return with(scope) {
        animateItem(fadeInSpec = null, placementSpec = spring, fadeOutSpec = null)
    }
}

/**
 * A drag that lifts [card], at once or after a [longPress], and lets it go at the place [onMoved]
 * gets.
 */
@Composable
private fun Modifier.lifts(
    card: TodayCard,
    drag: RowDrag,
    longPress: Boolean,
    onMoved: (Int) -> Unit,
): Modifier {
    val haptics = LocalHapticFeedback.current
    val spec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val moved by rememberUpdatedState(onMoved)
    return pointerInput(card, drag, longPress) {
        val lift = { if (drag.lift(card)) haptics.perform(SaltboardHaptic.RowLifted) }
        val drop = {
            drag.drop(card, spec)?.let { to ->
                haptics.perform(SaltboardHaptic.RowDropped)
                moved(to)
            }
            Unit
        }
        val follow = { change: PointerInputChange, amount: Offset ->
            change.consume()
            drag.moveBy(card, amount.y)
        }
        try {
            if (longPress) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { lift() },
                    onDragEnd = drop,
                    onDragCancel = drop,
                    onDrag = follow,
                )
            } else {
                detectDragGestures(
                    onDragStart = { lift() },
                    onDragEnd = drop,
                    onDragCancel = drop,
                    onDrag = follow,
                )
            }
        } finally {
            // The row left the window under the finger, which no callback tells: without this it
            // would stay lifted and no other row could be.
            drop()
        }
    }
}

/** What the page does, and where a hidden card still is. */
@Composable
private fun Hint() {
    Text(
        stringResource(R.string.arrange_hint),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(bottom = SaltboardSpacing.xs),
    )
}

@Composable
private fun RestoreButton(enabled: Boolean, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        TextButton(onClick = onClick, enabled = enabled, shapes = saltboardButtonShapes()) {
            Text(stringResource(R.string.arrange_restore), textAlign = TextAlign.Center)
        }
    }
}

/** The rows of the list above the first movable one. */
private const val ROWS_ABOVE = 3
