// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.joined

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.withResumed
import io.github.saltboard.R
import io.github.saltboard.core.ui.AutoRefreshEffect
import io.github.saltboard.core.ui.DateSkeleton
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.activityTypeLabel
import io.github.saltboard.core.ui.components.ConnectedChoiceRow
import io.github.saltboard.core.ui.components.DataSourceLine
import io.github.saltboard.core.ui.components.RefreshMessages
import io.github.saltboard.core.ui.components.SaltboardMenuItem
import io.github.saltboard.core.ui.components.SaltboardOverflowMenu
import io.github.saltboard.core.ui.components.SkeletonCards
import io.github.saltboard.core.ui.components.saltboardButtonShapes
import io.github.saltboard.core.ui.components.saltboardIconButtonShapes
import io.github.saltboard.core.ui.rememberSourceStatus
import io.github.saltboard.core.ui.session.SessionNotices
import io.github.saltboard.core.ui.session.SessionPage
import io.github.saltboard.core.ui.session.SessionPageBar
import io.github.saltboard.core.ui.session.SessionPageLoad
import io.github.saltboard.core.ui.session.SessionPageScope
import io.github.saltboard.core.ui.session.SessionPickerDialog
import io.github.saltboard.core.ui.session.pagePart
import io.github.saltboard.core.ui.session.partName
import io.github.saltboard.core.ui.session.sessionTitle
import io.github.saltboard.core.ui.startCased
import io.github.saltboard.core.ui.theme.SaltboardSizes
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.di.saltboardViewModel

/**
 * JOINED SESSIONS (docs/ux-activity-extras.md 3.6): wires [JoinedViewModel] to the stateless
 * [JoinedScreenContent], and leaves when the sessions are separated: back, or on to the one
 * activity that is left when Garmin deleted the others ([onOpenLast]).
 */
@Composable
fun JoinedScreen(
    activityId: Long,
    onBack: () -> Unit,
    onOpenActivity: (Long) -> Unit,
    onOpenLast: (Long) -> Unit,
    onShare: (Long) -> Unit,
) {
    val viewModel = saltboardViewModel(key = "joined-$activityId") {
        JoinedViewModel(
            activityId,
            it.repository,
            it.activityRuns,
            it.outings,
            unitSystem = it.preferences.unitSystem,
            compute = it.dispatchers.compute,
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(state.end) {
        val end = state.end ?: return@LaunchedEffect
        // Not while the Share screen, where they can be separated too, is still on top.
        lifecycle.withResumed {
            when (end) {
                JoinedEnd.Separated -> onBack()
                is JoinedEnd.OneLeft -> onOpenLast(end.id)
            }
        }
    }
    AutoRefreshEffect(onRefreshIfStale = viewModel::refreshIfStale)
    val snackbar = remember { SnackbarHostState() }
    val edits = viewModel.sessionEdits
    val notice by edits.notice.collectAsStateWithLifecycle()
    // Also while the parts still load: left untaken, the list would open this view again on the way
    // back. Once the sessions are separated, the screen before says so.
    if (state.end == null) {
        SessionNotices(notice, snackbar, edits::undo, edits::noticeShown)
        RefreshMessages(
            error = state.refreshError,
            offline = state.offline,
            // The card of a missing part has a Retry of its own.
            explained = state.ui == null || state.ui?.missingPart != null,
            snackbar = snackbar,
            onRetry = viewModel::refresh,
        )
    }
    JoinedScreenContent(
        state = state,
        snackbar = snackbar,
        actions = JoinedActions(
            onBack = onBack,
            onOpenActivity = onOpenActivity,
            onShare = { onShare(state.ui?.parts?.firstOrNull()?.id ?: activityId) },
            onJoinWith = viewModel::joinWith,
            onSeparate = viewModel::separate,
            onRetry = viewModel::retryParts,
            onRefresh = viewModel::refresh,
        ),
    )
}

/** What the user can do on the joined view. */
class JoinedActions(
    val onBack: () -> Unit = {},
    val onOpenActivity: (Long) -> Unit = {},
    val onShare: () -> Unit = {},
    val onJoinWith: (Long) -> Unit = {},
    val onSeparate: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onRefresh: () -> Unit = {},
)

/**
 * The joined view from [state], without a ViewModel (previews and Compose tests): the numbers of
 * the whole or of one part, the map with every track, the heart rate with its gap, the parts in a
 * table, the break, and one Share button.
 */
@Composable
fun JoinedScreenContent(
    state: JoinedUiState,
    actions: JoinedActions,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
) {
    val ui = state.ui
    SessionPage(
        bar = SessionPageBar(
            title = ui?.let { it.name ?: activityTypeLabel(it.typeKey) }
                ?: stringResource(R.string.activity_title),
            subtitle = ui?.let { subtitle(it) },
            onBack = actions.onBack,
            menu = ui?.let { @Composable { JoinedMenu(state, actions) } },
        ),
        load = SessionPageLoad(state.isRefreshing, state.revalidating, actions.onRefresh),
        onShare = actions.onShare.takeIf { ui != null },
        snackbar = snackbar,
    ) {
        SourceLine(state, actions.onRefresh)
        if (ui == null) SkeletonCards() else JoinedCards(ui, actions)
    }
}

/** Where the sessions come from, with the device they share, and how old they are. */
@Composable
private fun SourceLine(state: JoinedUiState, onRefresh: () -> Unit) {
    val status = rememberSourceStatus(
        state.staleSinceMillis,
        state.offline,
        refreshing = state.isRefreshing || state.revalidating,
    )
    DataSourceLine(
        // While nothing is there yet, there is no saved data to speak of.
        status.takeIf { state.ui != null },
        onRefresh = onRefresh,
        deviceModel = state.ui?.deviceModel,
        viaConnectOnly = state.ui?.viaConnectOnly ?: false,
    )
}

@Composable
private fun SessionPageScope.JoinedCards(ui: JoinedUi, actions: JoinedActions) {
    var chosen by rememberSaveable { mutableStateOf<Int?>(null) }
    // A part that was deleted meanwhile falls back to the whole.
    val selected = chosen?.takeIf { it in ui.parts.indices }
    JoinedHero(ui, selected, Modifier.pagePart("numbers"))
    // The buttons fill their height, so they would touch the top bar.
    Sticky(room = SaltboardSpacing.xs) {
        Box(Modifier.padding(horizontal = SaltboardSpacing.gutter)) {
            ConnectedChoiceRow(
                options = listOf<Int?>(null) + ui.parts.indices,
                selected = selected,
                label = { it?.let { i -> partName(i) } ?: stringResource(R.string.joined_whole) },
                onSelect = { chosen = it },
                buttonHeight = SaltboardSizes.minTouchTarget,
            )
        }
    }
    selected?.let { ui.parts[it].id }?.takeIf { it > 0 }?.let { id ->
        TextButton(onClick = { actions.onOpenActivity(id) }, shapes = saltboardButtonShapes()) {
            Text(stringResource(R.string.joined_part_details, Format.integer(selected + 1)))
        }
    }
    ui.missingPart?.let { MissingPartCard(it, actions.onRetry) }
    MapCard(ui, selected, Modifier.pagePart("map"))
    HeartRateCard(ui, selected, Modifier.pagePart("charts"))
    JoinedTable(ui, Modifier.pagePart("parts"))
    BreakCard(ui, Modifier.pagePart("break"))
}

/** "Saturday, Dec 19, 2 parts". */
@Composable
private fun subtitle(ui: JoinedUi): String {
    val date = ui.date?.let { Format.date(it, DateSkeleton.WEEKDAY_DAY_MONTH_LONG) }.orEmpty()
    return startCased(sessionTitle(date, ui.parts.size))
}

/** "Join with…", while the day has another session of the sport, and "Separate sessions". */
@Composable
private fun JoinedMenu(state: JoinedUiState, actions: JoinedActions) {
    var open by remember { mutableStateOf(false) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, shapes = saltboardIconButtonShapes()) {
            Icon(
                Icons.Filled.MoreVert,
                contentDescription = stringResource(R.string.joined_more),
            )
        }
        val joinWith = SaltboardMenuItem(
            stringResource(R.string.sessions_join_with),
            Icons.Filled.Link,
        ) { choosing = true }
        val separate = SaltboardMenuItem(
            stringResource(R.string.share_sessions_separate),
            Icons.AutoMirrored.Filled.CallSplit,
            actions.onSeparate,
        )
        SaltboardOverflowMenu(
            expanded = open,
            onDismissRequest = { open = false },
            items = listOfNotNull(joinWith.takeIf { state.addable.isNotEmpty() }, separate),
        )
    }
    if (choosing && state.addable.isNotEmpty()) {
        SessionPickerDialog(
            title = stringResource(R.string.sessions_join_with),
            sessions = state.addable,
            onPick = {
                choosing = false
                actions.onJoinWith(it)
            },
            onDismiss = { choosing = false },
        )
    }
}
