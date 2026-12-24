// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.FloatingToolbarExitDirection
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.saltboard.R
import io.github.saltboard.core.ui.AutoRefreshEffect
import io.github.saltboard.core.ui.UiState
import io.github.saltboard.core.ui.art.CardDecorationStrategy
import io.github.saltboard.core.ui.art.LocalSurfArt
import io.github.saltboard.core.ui.art.SportHeaderCard
import io.github.saltboard.core.ui.art.SportMotif
import io.github.saltboard.core.ui.art.effectiveSceneSetting
import io.github.saltboard.core.ui.components.FullScreenState
import io.github.saltboard.core.ui.components.GarminSourceLabel
import io.github.saltboard.core.ui.components.SaltboardPullToRefreshBox
import io.github.saltboard.core.ui.components.SaltboardRefreshBar
import io.github.saltboard.core.ui.components.SkeletonCards
import io.github.saltboard.core.ui.components.stateIcon
import io.github.saltboard.core.ui.fullScreenMessageRes
import io.github.saltboard.core.ui.map.TrackMap
import io.github.saltboard.core.ui.map.TrackMapDefaults
import io.github.saltboard.core.ui.messageRes
import io.github.saltboard.core.ui.openActivityInGarminConnect
import io.github.saltboard.core.ui.session.SessionNotices
import io.github.saltboard.core.ui.session.SessionOffer
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.di.saltboardViewModel
import kotlin.math.min
import kotlinx.coroutines.launch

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
            surfMode = it.preferences.surfMode,
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val revalidating by viewModel.revalidating.collectAsStateWithLifecycle()
    val surfMode by viewModel.surfMode.collectAsStateWithLifecycle()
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
        surfMode = surfMode,
        onBack = onBack,
        onShare = onShare,
        onOpenInConnect = { openActivityInGarminConnect(context, activityId) },
        onRefresh = viewModel::refresh,
        onRetryDetails = viewModel::retryDetails,
        onRetryFit = viewModel::retryFit,
    )
}

/**
 * The activity detail from [state], without a ViewModel (previews and Compose tests).
 * Collapsing map header (40% of the height, 28 dp bottom corners, parallax 0.5x) with the GPS
 * track, or a type banner without GPS; per-type stats grid; HR and speed charts; full-screen map on
 * tap. [revalidating] = an automatic refresh runs behind the content; [surfMode] keeps the tropical
 * scene wherever the activity was (docs/ux-art.md §4); "Surf art" comes from [LocalSurfArt].
 * [joining] offers to join the activity with other sessions of its day.
 */
@Composable
fun ActivityDetailScreenContent(
    state: UiState<ActivityDetailData>,
    revalidating: Boolean,
    surfMode: Boolean,
    onBack: () -> Unit,
    onShare: (() -> Unit)?,
    onOpenInConnect: () -> Unit,
    onRefresh: () -> Unit,
    onRetryDetails: () -> Unit,
    onRetryFit: () -> Unit,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
    joining: DetailJoining = DetailJoining(),
) {
    // "Surf art" (docs/ux-art.md §4): playful comparisons on or off; the numbers always stay.
    val surfArt = LocalSurfArt.current
    val data = state.data
    val errorText = state.error?.let { stringResource(it.messageRes()) }
    val retry = stringResource(R.string.action_retry)
    LaunchedEffect(state.error) {
        if (data != null && errorText != null) {
            val result = snackbar.showSnackbar(errorText, actionLabel = retry)
            if (result ==
                androidx.compose.material3.SnackbarResult.ActionPerformed
            ) {
                onRefresh()
            }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        // The Scaffold ignores insets (edge-to-edge map), so lift the snackbar above the navigation bar.
        snackbarHost = { SnackbarHost(snackbar, Modifier.navigationBarsPadding()) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                data == null -> Column(Modifier.fillMaxSize()) {
                    DetailTopBar(
                        title = stringResource(R.string.activity_title),
                        solidness = 1f,
                        onBack = onBack,
                        onOpenMap = null,
                        onOpenInConnect = onOpenInConnect,
                        onShare = null,
                    )
                    // The source is known before the activity: the attribution stays under the
                    // title while it loads and when it failed, "Data from Garmin" until the
                    // activity says its device (#191).
                    GarminSourceLabel(
                        Modifier.padding(
                            start = SaltboardSpacing.gutter,
                            end = SaltboardSpacing.gutter,
                            top = SaltboardSpacing.xs,
                        ),
                    )
                    val error = state.error
                    if (error != null) {
                        FullScreenState(
                            icon = error.stateIcon(),
                            text = stringResource(error.fullScreenMessageRes()),
                            actionLabel = retry,
                            onAction = onRefresh,
                        )
                    } else {
                        SkeletonCards(Modifier.padding(SaltboardSpacing.gutter))
                    }
                }

                else -> DetailContent(
                    ui = data.ui,
                    fitNotice = data.fitNotice,
                    layout = DetailsLayout.of(
                        data.ui,
                        pending = data.detailsPending,
                        failed = data.detailsNotice != null,
                        trackPending = data.fit == FitExtrasState.Loading,
                    ),
                    detailsNotice = data.detailsNotice,
                    onRetryDetails = onRetryDetails,
                    isRefreshing = state.isRefreshing,
                    revalidating = revalidating,
                    onRefresh = onRefresh,
                    onRetryFit = onRetryFit,
                    onBack = onBack,
                    onOpenInConnect = onOpenInConnect,
                    onShare = onShare,
                    surfArt = surfArt,
                    surfMode = surfMode,
                    joining = joining,
                )
            }
        }
    }
}

/**
 * The activity once its summary is in. [layout] says where the details (track and series) hold a
 * place while they load or after they failed; [detailsNotice] = they failed with nothing shown,
 * explained by a hint card whose Retry calls [onRetryDetails].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetailContent(
    ui: ActivityDetailUi,
    fitNotice: FitNotice?,
    layout: DetailsLayout,
    detailsNotice: DetailsNotice?,
    onRetryDetails: () -> Unit,
    isRefreshing: Boolean,
    revalidating: Boolean,
    onRefresh: () -> Unit,
    onRetryFit: () -> Unit,
    onBack: () -> Unit,
    onOpenInConnect: () -> Unit,
    onShare: (() -> Unit)?,
    surfArt: Boolean,
    surfMode: Boolean,
    joining: DetailJoining,
) {
    val density = LocalDensity.current
    val scroll = rememberScrollState()
    val activityColor = SaltboardTheme.colors.forActivity(ui.group)
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var fullScreenMap by rememberSaveable { mutableStateOf(false) }
    var selectedRun by rememberSaveable { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()
    val title = ui.title ?: stringResource(R.string.activity_title)
    val transitColor = MaterialTheme.colorScheme.outline
    val runs = ui.runs
    // Laps only when there are no wakesurf runs (docs/ux-activity-extras.md 2.2).
    val laps = if (runs == null) ui.laps else null
    val mapRuns = runs?.mapRuns ?: laps?.mapRuns.orEmpty()
    val scopes = ui.scopeSet
    // A stale selection (e.g. runs not loaded yet after rotation) falls back to the session scope.
    val runScope = scopes?.scope(selectedRun)
    val scopeNoun = scopes?.noun ?: ScopeNoun.Run
    val showScopeBar = scopes != null
    val selectRun: (Int?) -> Unit = { selectedRun = it }
    // The run stepper floats above the gesture bar and hides while scrolling down.
    val toolbarScroll = FloatingToolbarDefaults.exitAlwaysScrollBehavior(
        exitDirection = FloatingToolbarExitDirection.Bottom,
    )
    val toolbarSpace = if (showScopeBar) {
        FloatingToolbarDefaults.ContainerSize +
            FloatingToolbarDefaults.ScreenOffset
    } else {
        0.dp
    }

    // "Surf art" inside cards (docs/ux-art.md §6, §6.1): a water sport without GPS gets the
    // illustrated header card; a water sport with GPS gets the wave in the stats card; every other
    // sport keeps a plain stats card. One art element per screen.
    val motif = remember(ui.typeKey) { SportMotif.fromTypeKey(ui.typeKey) }
    // The map header keeps its place while the details load, and after they failed, when the
    // summary promises a track: no layout jump when the track arrives.
    val hasHeader = layout.hasHeader
    val headerCard = motif?.takeIf { surfArt && it.isWater && !hasHeader }
    val statsDecoration = CardDecorationStrategy.forActivityStats(
        motif,
        surfArt,
        showsHeaderCard = headerCard != null,
    )

    BoxWithConstraints(Modifier.fillMaxSize().nestedScroll(toolbarScroll)) {
        // Without GPS just room for the solid top bar.
        val headerHeight = if (hasHeader) maxHeight * 0.4f else statusTop + TOP_BAR_HEIGHT
        val headerPx = with(density) { headerHeight.toPx() }.coerceAtLeast(1f)
        // The scope bar sticks under the top bar once it would scroll beneath it.
        val barAreaPx = with(density) { (statusTop + TOP_BAR_HEIGHT).toPx() }
        // The top bar is solid by the time the content reaches it: nothing ever shows through it.
        val fadeBasePx = (headerPx - barAreaPx).coerceAtLeast(1f)
        val collapsed = (scroll.value / fadeBasePx).coerceIn(0f, 1f)
        val scopeBarSticky = showScopeBar && headerPx - scroll.value <= barAreaPx

        // Map header sits behind the scrolling content and moves at half speed (parallax).
        if (hasHeader) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(headerHeight)
                    .graphicsLayer { translationY = -min(scroll.value.toFloat(), headerPx) * 0.5f }
                    .clip(SaltboardTheme.corners.shape(0.dp, 0.dp, 28.dp, 28.dp)),
            ) {
                if (ui.hasTrack) {
                    TrackMap(
                        track = ui.track,
                        lineColor = activityColor,
                        modifier = Modifier.fillMaxSize(),
                        cameraPadding = TrackMapDefaults.cameraPadding(extraTop = statusTop),
                        runs = mapRuns,
                        selectedRun = runScope?.number,
                        accentColor = LONGEST_RUN_ACCENT,
                        transitColor = transitColor,
                        runsAreLaps = laps != null,
                    )
                } else {
                    MapPlaceholder(
                        failure = detailsNotice?.takeIf { layout.mapFailed },
                        iconTopPadding = statusTop + TOP_BAR_HEIGHT,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }

        // The indicator sits below the status bar and the (transparent) top bar, not at y = 0.
        SaltboardPullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize(),
            indicatorTopPadding = statusTop + TOP_BAR_HEIGHT,
        ) {
            Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
                // Transparent window onto the header. The map takes no scroll gestures; a tap opens it full screen.
                val openMapLabel = stringResource(R.string.act_open_map)
                // "Map of the whole walk", or the selected entry's; one without GPS says so, as the
                // map draws no route for it (#274).
                val mapLabel = runScope?.let { scope ->
                    stringResource(scopeNoun.mapLabel(scope), scope.number)
                } ?: stringResource(ui.whole.mapOf)
                val loadingMapLabel = stringResource(R.string.act_loading_map)
                Spacer(
                    Modifier
                        .fillMaxWidth()
                        .height(headerHeight)
                        .then(
                            if (ui.hasTrack) {
                                Modifier
                                    .clickable(onClickLabel = openMapLabel, role = Role.Button) {
                                        fullScreenMap =
                                            true
                                    }
                                    .semantics { contentDescription = mapLabel }
                            } else if (layout.mapPending) {
                                // One TalkBack node for the loading map (ux-empty-states.md 2).
                                Modifier.semantics { contentDescription = loadingMapLabel }
                            } else {
                                Modifier
                            },
                        ),
                )
                if (showScopeBar) {
                    // Invisible while the sticky copy is shown, so TalkBack does not read it twice.
                    ScopeBar(
                        scopes = scopes,
                        selected = runScope?.number,
                        onSelect = selectRun,
                        modifier = if (scopeBarSticky) {
                            Modifier.alpha(0f).clearAndSetSemantics {
                            }
                        } else {
                            Modifier
                        },
                    )
                }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = SaltboardSpacing.gutter)
                        .padding(
                            top = SaltboardSpacing.m,
                            bottom =
                                navBottom + SaltboardSpacing.l + toolbarSpace,
                        ),
                    verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.cardGap),
                ) {
                    if (headerCard != null) {
                        SportHeaderCard(
                            motif = headerCard,
                            setting = effectiveSceneSetting(ui.sceneSetting, surfMode),
                            title = title,
                            subtitle = detailSubtitle(ui),
                            attribution = { ink ->
                                GarminSourceLabel(
                                    deviceModel = ui.deviceModel,
                                    viaConnectOnly = ui.notFromGarminDevice,
                                    modifier = Modifier.padding(top = SaltboardSpacing.xxs),
                                    color = ink,
                                )
                            },
                        )
                        SessionsLine(ui, activityColor)
                    } else {
                        DetailHeader(ui, title, activityColor, motif)
                    }
                    Notes(ui)
                    if (joining.sessions.offer.isNotEmpty()) {
                        SessionOffer(
                            typeKey = ui.typeKey,
                            count = joining.sessions.offer.size,
                            breakSeconds = joining.sessions.breakSeconds,
                            onJoin = joining.onJoin,
                            onKeepApart = joining.onKeepApart,
                        )
                    }
                    // In the sport's own noun: "No GPS for this lap" on a walk, not "run".
                    if (runScope != null && !runScope.hasGps && ui.hasTrack) {
                        NoteRow(stringResource(scopeNoun.noGps))
                    }
                    // Stats and charts follow the scope (session or one run) and cross-fade between scopes.
                    Crossfade(
                        targetState = runScope,
                        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
                        label = "scope-stats",
                    ) { current ->
                        if (current == null) {
                            StatsGrid(
                                ui.stats,
                                ui.calories,
                                activityColor,
                                surfArt,
                                statsDecoration,
                            )
                        } else {
                            StatsGrid(
                                current.stats,
                                null,
                                activityColor,
                                surfArt = false,
                                decoration = statsDecoration,
                            )
                        }
                    }
                    // Runs, laps and the watch model come from the FIT file: say why when they are
                    // missing.
                    fitNotice?.let { FitNoticeView(it, onRetryFit) }
                    detailsNotice?.let { DetailsNoticeView(it, onRetryDetails) }
                    runs?.let { r ->
                        RunsCard(
                            runs = r,
                            color = activityColor,
                            selected = runScope?.number,
                            hasMap = ui.hasTrack,
                            onSelect = { number ->
                                selectedRun = if (runScope?.number == number) null else number
                                // Bring the map back into view to show the selected run.
                                scope.launch { scroll.animateScrollTo(0) }
                            },
                        )
                    }
                    laps?.let { l ->
                        LapsCard(
                            laps = l,
                            color = activityColor,
                            accent = LONGEST_RUN_ACCENT,
                            selected = runScope?.number,
                            onSelect = { number ->
                                selectedRun = if (runScope?.number == number) null else number
                                scope.launch { scroll.animateScrollTo(0) }
                            },
                        )
                    }
                    Crossfade(
                        targetState = runScope,
                        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
                        label = "scope-charts",
                    ) { current -> ScopeCharts(ui, current, runs, layout, activityColor) }
                }
            }
        }

        // Over the map, the top bar fades in once the header has collapsed by 80% (design.md 4); solid without GPS.
        DetailTopBar(
            title = title,
            solidness = if (hasHeader &&
                !scopeBarSticky
            ) {
                ((collapsed - 0.8f) / 0.2f).coerceIn(0f, 1f)
            } else {
                1f
            },
            onBack = onBack,
            onOpenMap = if (ui.hasTrack) ({ fullScreenMap = true }) else null,
            onOpenInConnect = onOpenInConnect,
            onShare = onShare,
            joining = joining,
        )
        // Automatic refresh behind the content: the wavy bar under the top bar, never a spinner
        // over it.
        SaltboardRefreshBar(
            visible = revalidating && !isRefreshing,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = statusTop + TOP_BAR_HEIGHT),
        )
        if (scopeBarSticky) {
            ScopeBar(
                scopes = scopes,
                selected = runScope?.number,
                onSelect = selectRun,
                modifier = Modifier.padding(top = statusTop + TOP_BAR_HEIGHT),
            )
        }

        if (showScopeBar) {
            HorizontalFloatingToolbar(
                expanded = true,
                scrollBehavior = toolbarScroll,
                colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(),
                shape = SaltboardTheme.corners.follow(FloatingToolbarDefaults.ContainerShape),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(bottom = FloatingToolbarDefaults.ScreenOffset),
            ) {
                RunStepper(scopes = scopes, selected = runScope?.number, onSelect = selectRun)
            }
        }

        if (fullScreenMap && ui.hasTrack) {
            FullScreenMap(ui, activityColor, runScope?.number, transitColor, mapRuns, laps != null, onClose = {
                fullScreenMap =
                    false
            })
        }
    }
}

private val TOP_BAR_HEIGHT = 64.dp
