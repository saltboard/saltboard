// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.saltboard.R
import io.github.saltboard.core.ui.AutoRefreshEffect
import io.github.saltboard.core.ui.UiState
import io.github.saltboard.core.ui.activityTypeLabel
import io.github.saltboard.core.ui.art.LocalSurfArt
import io.github.saltboard.core.ui.components.GarminSourceLabel
import io.github.saltboard.core.ui.components.SaltboardStateView
import io.github.saltboard.core.ui.components.SkeletonCards
import io.github.saltboard.core.ui.components.stateIcon
import io.github.saltboard.core.ui.fullScreenMessageRes
import io.github.saltboard.core.ui.messageRes
import io.github.saltboard.core.ui.openActivityInGarminConnect
import io.github.saltboard.core.ui.session.SessionNotices
import io.github.saltboard.core.ui.session.SessionOffer
import io.github.saltboard.core.ui.session.SessionPage
import io.github.saltboard.core.ui.session.SessionPageBar
import io.github.saltboard.core.ui.session.SessionPageLoad
import io.github.saltboard.core.ui.session.SessionPageScope
import io.github.saltboard.core.ui.session.pagePart
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.di.saltboardViewModel

/**
 * ACTIVITY DETAIL (product.md 5, design.md 4 "Activity detail"): wires [ActivityDetailViewModel]
 * to the stateless [ActivityDetailScreenContent] and retries or reloads when the screen is shown
 * again ([AutoRefreshEffect]).
 */
@Composable
fun ActivityDetailScreen(
    activityId: Long,
    onBack: () -> Unit,
    onOpenJoined: (Long) -> Unit,
    onShare: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val viewModel = saltboardViewModel(key = "activity-$activityId") {
        ActivityDetailViewModel(
            activityId,
            it.repository,
            it.outings,
            it.activityRuns,
            clock = it.clock,
            unitSystem = it.preferences.unitSystem,
            compute = it.dispatchers.compute,
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val revalidating by viewModel.revalidating.collectAsStateWithLifecycle()
    // Back on screen: retry what failed and reload a live (today's) activity once it is stale.
    AutoRefreshEffect(onRefreshIfStale = viewModel::refreshIfStale)
    val snackbar = remember { SnackbarHostState() }
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val edits = viewModel.sessionEdits
    val notice by edits.notice.collectAsStateWithLifecycle()
    SessionNotices(notice, snackbar, edits::undo, edits::noticeShown, onOpenJoined)
    ActivityDetailScreenContent(
        state = state,
        snackbar = snackbar,
        joining = DetailJoining(
            sessions,
            onJoin = { edits.join(sessions.offer) },
            onKeepApart = { edits.keepApart(sessions.offer) },
            onJoinWith = { edits.join(sessions.joined + activityId + it) },
        ),
        revalidating = revalidating,
        onBack = onBack,
        onShare = onShare,
        onOpenInConnect = { openActivityInGarminConnect(context, activityId) },
        onRefresh = viewModel::refresh,
        onRetryDetails = viewModel::retryDetails,
        onRetryFit = viewModel::retryFit,
    )
}

/**
 * The activity detail from [state], without a ViewModel (previews and Compose tests): the numbers on
 * the strong card of the sport, the chips of the laps, waves or intervals, the map, the charts, the
 * table of the laps and every other number, on the page it shares with joined sessions
 * ([SessionPage]). [revalidating] = an automatic refresh runs behind the content. [joining] offers to
 * join the activity with other sessions of its day.
 */
@Composable
fun ActivityDetailScreenContent(
    state: UiState<ActivityDetailData>,
    revalidating: Boolean,
    onBack: () -> Unit,
    onShare: (() -> Unit)?,
    onOpenInConnect: () -> Unit,
    onRefresh: () -> Unit,
    onRetryDetails: () -> Unit,
    onRetryFit: () -> Unit,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
    joining: DetailJoining = DetailJoining(),
) {
    val data = state.data
    val errorText = state.error?.let { stringResource(it.messageRes()) }
    val retry = stringResource(R.string.action_retry)
    LaunchedEffect(state.error) {
        if (data != null && errorText != null) {
            val result = snackbar.showSnackbar(errorText, actionLabel = retry)
            if (result == SnackbarResult.ActionPerformed) onRefresh()
        }
    }
    var fullScreenMap by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf<Int?>(null) }
    val ui = data?.ui
    Box {
        SessionPage(
            bar = SessionPageBar(
                title = detailTitle(ui),
                subtitle = ui?.let { detailSubtitle(it) },
                onBack = onBack,
                menu = { DetailMenu(joining, onOpenInConnect) },
            ),
            load = SessionPageLoad(state.isRefreshing, revalidating, onRefresh),
            onShare = onShare.takeIf { data != null },
            snackbar = snackbar,
        ) {
            // The source is known before the activity: "Data from Garmin" also while it loads and
            // when it failed, until the activity says its device (#191).
            GarminSourceLabel(
                deviceModel = ui?.deviceModel,
                viaConnectOnly = ui?.notFromGarminDevice ?: false,
            )
            val error = state.error
            when {
                data != null -> DetailCards(
                    data = data,
                    selected = selected,
                    onSelect = { selected = it },
                    onOpenMap = { fullScreenMap = true },
                    onRetryDetails = onRetryDetails,
                    onRetryFit = onRetryFit,
                    joining = joining,
                )

                error != null -> SaltboardStateView(
                    icon = error.stateIcon(),
                    text = stringResource(error.fullScreenMessageRes()),
                    actionLabel = retry,
                    onAction = onRefresh,
                )

                else -> SkeletonCards()
            }
        }
        if (fullScreenMap && ui?.hasTrack == true) {
            FullScreenMap(
                ui,
                mapLook(ui),
                ui.scopeSet?.scope(selected)?.number,
                onClose = { fullScreenMap = false },
            )
        }
    }
}

/** The activity's name, or its sport for one without; "Activity" while it loads. */
@Composable
private fun detailTitle(ui: ActivityDetailUi?): String = when {
    ui == null -> stringResource(R.string.activity_title)
    ui.title.isNullOrBlank() -> activityTypeLabel(ui.typeKey)
    else -> ui.title
}

/** The track in the color of the sport, with its waves or laps. */
@Composable
private fun mapLook(ui: ActivityDetailUi) = DetailMapLook(
    color = SaltboardTheme.colors.forActivity(ui.group),
    transitColor = MaterialTheme.colorScheme.outline,
    runs = ui.runs?.mapRuns ?: ui.laps?.mapRuns.orEmpty(),
    // Laps only where there are no waves (docs/ux-activity-extras.md 2.2).
    runsAreLaps = ui.runs == null && ui.laps != null,
)

/**
 * The cards once the summary is in. [selected] is the number of the lap, wave, split or interval that
 * the chips show, null the whole activity: the strong card, the map, the charts and the other numbers
 * follow it, and its row in the table is marked.
 */
@Composable
private fun SessionPageScope.DetailCards(
    data: ActivityDetailData,
    selected: Int?,
    onSelect: (Int?) -> Unit,
    onOpenMap: () -> Unit,
    onRetryDetails: () -> Unit,
    onRetryFit: () -> Unit,
    joining: DetailJoining,
) {
    val ui = data.ui
    // "Surf art" (docs/ux-art.md §4): playful comparisons on or off; the numbers always stay.
    val surfArt = LocalSurfArt.current
    val color = SaltboardTheme.colors.forActivity(ui.group)
    val scopes = ui.scopeSet
    // A stale selection (the laps are not loaded yet after a rotation) shows the whole activity.
    val scope = scopes?.scope(selected)
    val layout = DetailsLayout.of(
        ui,
        pending = data.detailsPending,
        failed = data.detailsNotice != null,
        trackPending = data.fit == FitExtrasState.Loading,
    )
    SessionsLine(ui)
    DetailHero(ui, scopes, scope, surfArt, Modifier.pagePart("numbers"))
    if (joining.sessions.offer.isNotEmpty()) {
        SessionOffer(
            typeKey = ui.typeKey,
            count = joining.sessions.offer.size,
            breakSeconds = joining.sessions.breakSeconds,
            onJoin = joining.onJoin,
            onKeepApart = joining.onKeepApart,
        )
    }
    if (scopes != null) Sticky { ScopeBar(scopes, scope?.number, onSelect) }
    if (layout.hasMap) {
        DetailMap(
            ui = ui,
            look = mapLook(ui),
            scopes = scopes,
            scope = scope,
            failure = data.detailsNotice?.takeIf { layout.mapFailed },
            onOpen = onOpenMap,
            modifier = Modifier.pagePart("map"),
        )
    }
    // In the sport's own noun: "No GPS for this lap" on a walk, not "wave".
    if (scope != null && !scope.hasGps && ui.hasTrack) {
        NoteRow(stringResource(scopes.noun.noGps))
    }
    Notes(ui)
    // Waves, laps and the watch model come from the FIT file: say why when they are missing.
    data.fitNotice?.let { FitNoticeView(it, onRetryFit) }
    data.detailsNotice?.let { DetailsNoticeView(it, onRetryDetails) }
    // The charts and the other numbers cross-fade from one scope to the next.
    Crossfade(
        targetState = scope,
        modifier = Modifier.pagePart("charts"),
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "scope-charts",
    ) { current -> ScopeCharts(ui, current, ui.runs, layout, color) }
    val table = Modifier.pagePart("laps")
    ui.runs?.let { RunsCard(it, color, scope?.number, table) }
    ui.laps?.takeIf { ui.runs == null }?.let {
        LapsCard(it, color, LONGEST_RUN_ACCENT, scope?.number, table)
    }
    Crossfade(
        targetState = scope,
        modifier = Modifier.pagePart("more"),
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "scope-stats",
    ) { current ->
        StatsGrid(
            stats = ui.detailNumbers(current).rest,
            calories = ui.calories.takeIf { current == null },
            activityColor = color,
            surfArt = surfArt && current == null,
        )
    }
}
