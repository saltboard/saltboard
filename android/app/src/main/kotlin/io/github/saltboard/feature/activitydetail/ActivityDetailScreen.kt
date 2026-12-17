// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.FloatingToolbarExitDirection
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.saltboard.R
import io.github.saltboard.core.ui.AutoRefreshEffect
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalAppContainer
import io.github.saltboard.core.ui.LocalUnitSystem
import io.github.saltboard.core.ui.Measure
import io.github.saltboard.core.ui.art.CardDecoration
import io.github.saltboard.core.ui.art.CardDecorationStrategy
import io.github.saltboard.core.ui.art.SportHeaderCard
import io.github.saltboard.core.ui.art.SportMotif
import io.github.saltboard.core.ui.art.cardDecoration
import io.github.saltboard.core.ui.art.effectiveSceneSetting
import io.github.saltboard.core.ui.chart.SaltboardLineChart
import io.github.saltboard.core.ui.components.ActivityGlyph
import io.github.saltboard.core.ui.components.ChannelBadge
import io.github.saltboard.core.ui.components.ChartSkeleton
import io.github.saltboard.core.ui.components.FullScreenState
import io.github.saltboard.core.ui.components.GarminSourceLabel
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.components.SaltboardHintActionButton
import io.github.saltboard.core.ui.components.SaltboardHintCard
import io.github.saltboard.core.ui.components.SaltboardHintTone
import io.github.saltboard.core.ui.components.SaltboardPullToRefreshBox
import io.github.saltboard.core.ui.components.SaltboardRefreshBar
import io.github.saltboard.core.ui.components.SaltboardRetryIcon
import io.github.saltboard.core.ui.components.SkeletonCards
import io.github.saltboard.core.ui.components.SkeletonText
import io.github.saltboard.core.ui.components.loadingCard
import io.github.saltboard.core.ui.components.saltboardIconButtonShapes
import io.github.saltboard.core.ui.components.stateIcon
import io.github.saltboard.core.ui.fullScreenMessageRes
import io.github.saltboard.core.ui.haptics.rememberScrollHaptics
import io.github.saltboard.core.ui.is24HourClock
import io.github.saltboard.core.ui.map.TrackMap
import io.github.saltboard.core.ui.map.TrackMapDefaults
import io.github.saltboard.core.ui.map.TrackRun
import io.github.saltboard.core.ui.messageRes
import io.github.saltboard.core.ui.motion.edgeSpring
import io.github.saltboard.core.ui.motion.rememberEdgeSpring
import io.github.saltboard.core.ui.openActivityInGarminConnect
import io.github.saltboard.core.ui.saltboardViewModel
import io.github.saltboard.core.ui.spokenMeasure
import io.github.saltboard.core.ui.spokenValue
import io.github.saltboard.core.ui.theme.ActivityGroup
import io.github.saltboard.core.ui.theme.SaltboardCorners
import io.github.saltboard.core.ui.theme.SaltboardSizes
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.activityTypeIcon
import io.github.saltboard.core.ui.theme.metricNumber
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.core.units.UnitSystem
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.min
import kotlinx.coroutines.launch

/**
 * ACTIVITY DETAIL (product.md 5, design.md 4 "Activity detail").
 * Collapsing map header (40% of the height, 28 dp bottom corners, parallax 0.5x) with the GPS track,
 * or a type banner without GPS; per-type stats grid; HR and speed charts; full-screen map on tap.
 */
@Composable
fun ActivityDetailScreen(activityId: Long, onBack: () -> Unit, onShare: (() -> Unit)? = null) {
    val context = LocalContext.current
    // "Surf art" (docs/ux-art.md §4): playful comparisons on or off; the numbers always stay.
    val surfArt by LocalAppContainer.current.preferences.surfArt.collectAsStateWithLifecycle(
        initialValue = true,
    )
    val viewModel = saltboardViewModel(key = "activity-$activityId") {
        ActivityDetailViewModel(
            activityId,
            it.repository,
            it.activityRuns,
            unitSystem = it.preferences.unitSystem,
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val revalidating by viewModel.revalidating.collectAsStateWithLifecycle()
    // Back on screen: retry what failed and reload a live (today's) activity once it is stale.
    AutoRefreshEffect(onRefreshIfStale = viewModel::refreshIfStale)
    val data = state.data
    val snackbar = remember { SnackbarHostState() }
    val errorText = state.error?.let { stringResource(it.messageRes()) }
    val retry = stringResource(R.string.action_retry)
    LaunchedEffect(state.error) {
        if (data != null && errorText != null) {
            val result = snackbar.showSnackbar(errorText, actionLabel = retry)
            if (result ==
                androidx.compose.material3.SnackbarResult.ActionPerformed
            ) {
                viewModel.refresh()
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
                        onOpenInConnect = { openActivityInGarminConnect(context, activityId) },
                        onShare = null,
                    )
                    val error = state.error
                    if (error != null) {
                        FullScreenState(
                            icon = error.stateIcon(),
                            text = stringResource(error.fullScreenMessageRes()),
                            actionLabel = retry,
                            onAction = viewModel::refresh,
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
                    onRetryDetails = viewModel::retryDetails,
                    isRefreshing = state.isRefreshing,
                    revalidating = revalidating,
                    onRefresh = viewModel::refresh,
                    onRetryFit = viewModel::retryFit,
                    onBack = onBack,
                    onOpenInConnect = { openActivityInGarminConnect(context, activityId) },
                    onShare = onShare,
                    surfArt = surfArt,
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
    // "Surf mode" keeps the tropical scene wherever the activity was (docs/ux-art.md §4).
    val surfMode by LocalAppContainer.current.preferences.surfMode
        .collectAsStateWithLifecycle(initialValue = false)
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
                val mapLabel = runScope?.let { stringResource(scopeNoun.mapOf, it.number) }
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
                                    .semantics {
                                        if (mapLabel !=
                                            null
                                        ) {
                                            contentDescription = mapLabel
                                        }
                                    }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetailTopBar(
    title: String,
    solidness: Float,
    onBack: () -> Unit,
    onOpenMap: (() -> Unit)?,
    onOpenInConnect: () -> Unit,
    onShare: (() -> Unit)?,
) {
    val container = MaterialTheme.colorScheme.surfaceContainer
    TopAppBar(
        title = {
            Text(
                title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.alpha(solidness),
            )
        },
        navigationIcon = {
            FilledTonalIconButton(
                onClick = onBack,
                shapes = saltboardIconButtonShapes(),
                modifier = Modifier.padding(start = SaltboardSpacing.xxs),
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.action_back),
                )
            }
        },
        actions = {
            ChannelBadge(Modifier.padding(end = SaltboardSpacing.xs))
            // Share image (docs/ux-activity-extras.md 3): visible over the map and in the solid bar.
            if (onShare != null) {
                FilledTonalIconButton(
                    onClick = onShare,
                    shapes = saltboardIconButtonShapes(),
                    modifier = Modifier.padding(end = SaltboardSpacing.xxs),
                ) {
                    Icon(
                        Icons.Filled.Share,
                        contentDescription = stringResource(R.string.share_action),
                    )
                }
            }
            // Companion role: the same activity in Garmin Connect (app if installed, else the website).
            FilledTonalIconButton(
                onClick = onOpenInConnect,
                shapes = saltboardIconButtonShapes(),
                modifier = Modifier.padding(end = SaltboardSpacing.xxs),
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = stringResource(R.string.act_open_in_connect),
                )
            }
            if (onOpenMap != null) {
                FilledTonalIconButton(
                    onClick = onOpenMap,
                    shapes = saltboardIconButtonShapes(),
                    modifier = Modifier.padding(end = SaltboardSpacing.xxs),
                ) {
                    Icon(
                        Icons.Filled.Fullscreen,
                        contentDescription = stringResource(R.string.act_open_map),
                    )
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = container.copy(alpha = solidness),
            scrolledContainerColor = container.copy(alpha = solidness),
        ),
    )
}

@Composable
private fun DetailHeader(ui: ActivityDetailUi, title: String, color: Color, motif: SportMotif?) {
    Row(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
    ) {
        ActivityGlyph(ui.group, motif = motif, icon = activityTypeIcon(ui.typeKey))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle = detailSubtitle(ui)
            if (subtitle.isNotEmpty()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // Data-source attribution right under the title (Garmin API Brand Guidelines).
            GarminSourceLabel(
                deviceModel = ui.deviceModel,
                viaConnectOnly = ui.notFromGarminDevice,
                modifier = Modifier.padding(top = SaltboardSpacing.xxs),
            )
            SessionsLine(ui, color)
        }
    }
}

/** "Date, time · place" under the activity title; empty when neither is known. */
@Composable
private fun detailSubtitle(ui: ActivityDetailUi): String = listOfNotNull(
    ui.start?.let { Format.dateTime(it, is24HourClock()) },
    ui.location?.takeIf { it.isNotBlank() },
).joinToString(" · ")

/** "Session 2 of 3" for a multi-session activity, in the activity [color]; nothing otherwise. */
@Composable
private fun SessionsLine(ui: ActivityDetailUi, color: Color) {
    ui.sessions?.takeIf { it.total > 1 }?.let { sessions ->
        Text(
            stringResource(R.string.act_session_of, sessions.index, sessions.total),
            style = MaterialTheme.typography.labelLarge,
            color = color,
        )
    }
}

@Composable
private fun Notes(ui: ActivityDetailUi) {
    val notes = buildList {
        if (ui.distanceApprox) add(R.string.act_gps_approx_note)
        if (ui.hrNotRecorded) add(R.string.act_hr_not_recorded)
        if (ui.hotSeasonRun) add(R.string.act_hot_season_note)
    }
    notes.forEach { NoteRow(stringResource(it)) }
}

/**
 * The charts of one scope ([current] run or lap, null = the whole activity): the details'
 * heart-rate and speed cards, their placeholders while the details load ([layout]), and the FIT
 * charts and HR zones.
 */
@Composable
private fun ScopeCharts(
    ui: ActivityDetailUi,
    current: RunScope?,
    runs: RunsUi?,
    layout: DetailsLayout,
    activityColor: Color,
) {
    Column(verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.cardGap)) {
        // FIT charts and HR zones (docs/ux-activity-extras.md 5) replace the details-based HR and
        // speed cards where they have the same metric.
        val fitCharts = ui.charts?.forScope(current?.number)
        val hr = (if (current == null) ui.heartRate else current.heartRate)
            .takeUnless { fitCharts?.hasHeartRate == true }
        val speed = (if (current == null) ui.speed else current.speed)
            .takeUnless { fitCharts?.hasSpeed == true }
        // Session scope shades each run; a run scope already shows only that run's window.
        val bands = if (current == null) runs?.chartBands.orEmpty() else emptyList()
        hr?.let {
            HeartRateCard(it, dimmed = ui.waterHrCaveat, color = activityColor, runBands = bands)
        }
        speed?.let { SpeedCard(it, color = activityColor, runBands = bands) }
        // The details charts the summary promises hold their place while the details load.
        val pending = layout.pendingCharts(
            ui,
            heartRateCovered = hr != null || fitCharts?.hasHeartRate == true,
            speedCovered = speed != null || fitCharts?.hasSpeed == true,
            runBands = bands.isNotEmpty(),
        )
        pending.heartRate?.let { slot ->
            ChartPlaceholder(
                label = stringResource(R.string.act_loading_heart_rate_chart),
                title = stringResource(R.string.act_chart_heart_rate),
                note = heartRateNote(ui.waterHrCaveat, bands).takeIf { slot.note },
            )
        }
        pending.speed?.let { slot ->
            ChartPlaceholder(
                label = stringResource(R.string.act_loading_speed_chart),
                title = stringResource(R.string.act_chart_speed),
                note = speedNote(bands).takeIf { slot.note },
            )
        }
        fitCharts?.let {
            ActivityChartsSection(it, activityColor, waterHrNote = ui.waterHrCaveat)
        }
    }
}

/**
 * Why runs, laps or the watch model are missing ([FitNotice]): a hint card with Retry for a failed
 * download (disabled while a retry runs), a quiet note when Garmin has no file or it cannot be
 * read.
 */
@Composable
private fun FitNoticeView(notice: FitNotice, onRetry: () -> Unit) {
    if (!notice.retry) {
        NoteRow(stringResource(notice.bodyRes))
        return
    }
    SaltboardHintCard(
        title = stringResource(notice.titleRes),
        body = stringResource(notice.bodyRes),
        icon = notice.reason.noticeIcon(),
        tone = SaltboardHintTone.Neutral,
        action = {
            SaltboardHintActionButton(
                label = stringResource(R.string.action_retry),
                onClick = onRetry,
                icon = SaltboardRetryIcon,
                enabled = !notice.retrying,
            )
        },
    )
}

/**
 * Why the map and charts are missing ([DetailsNotice]): a hint card with Retry, disabled while a
 * retry runs.
 */
@Composable
private fun DetailsNoticeView(notice: DetailsNotice, onRetry: () -> Unit) {
    SaltboardHintCard(
        title = stringResource(notice.titleRes),
        body = stringResource(notice.bodyRes),
        icon = notice.reason.noticeIcon(),
        tone = SaltboardHintTone.Neutral,
        action = {
            SaltboardHintActionButton(
                label = stringResource(R.string.action_retry),
                onClick = onRetry,
                icon = SaltboardRetryIcon,
                enabled = !notice.retrying,
            )
        },
    )
}

/** The icon of a notice that explains a failed download: offline or any other failure. */
private fun FitReason.noticeIcon() =
    if (this == FitReason.Offline) Icons.Outlined.CloudOff else Icons.Outlined.ErrorOutline

/**
 * The map header's surface while the details load, or after they failed ([failure]: its icon,
 * centred below the top bar ([iconTopPadding]); the hint card below says why). Decorative: the
 * window above it carries the TalkBack label.
 */
@Composable
private fun MapPlaceholder(
    failure: DetailsNotice?,
    iconTopPadding: Dp,
    modifier: Modifier = Modifier,
) {
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
        failure?.let {
            Box(
                Modifier.fillMaxSize().padding(top = iconTopPadding),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    it.reason.noticeIcon(),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(32.dp),
                )
            }
        }
    }
}

/**
 * A details chart while the details load: the same [ChartCardFrame] as the real card, with its
 * [title] and [note] (null = none, see [ChartSlot]) as [SkeletonText] of the real words, so the
 * lines wrap exactly as the real card's, and a [ChartSkeleton] of the chart's height; read by
 * TalkBack as one [label] node.
 */
@Composable
internal fun ChartPlaceholder(label: String, title: String, note: String?) {
    val typography = MaterialTheme.typography
    ChartCardFrame(
        title = { SkeletonText(title, typography.titleMedium) },
        note = note?.let { { SkeletonText(it, typography.labelMedium) } },
        modifier = Modifier.loadingCard(label),
    ) {
        ChartSkeleton()
    }
}

@Composable
private fun NoteRow(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
    ) {
        Icon(
            Icons.Outlined.Info,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * 3-column grid of stat tiles (2 columns at large font scales, design.md 8). [decoration] is drawn
 * along the card's bottom edge with its own inset below the last row (docs/ux-art.md §6.1):
 * the wave for water sports, nothing otherwise ([CardDecorationStrategy]).
 */
@Composable
private fun StatsGrid(
    stats: List<StatItem>,
    calories: CaloriesBreakdown?,
    activityColor: Color,
    surfArt: Boolean,
    decoration: CardDecoration,
) {
    if (stats.isEmpty() && calories == null) return
    val columns = if (LocalDensity.current.fontScale > 1.3f) 2 else 3
    SaltboardCard {
        Column(
            Modifier
                .fillMaxWidth()
                .cardDecoration(
                    decoration,
                    MaterialTheme.shapes.large,
                    MaterialTheme.colorScheme.surfaceContainerLow,
                    contentBottomPadding = SaltboardSpacing.xs,
                )
                .padding(SaltboardSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
        ) {
            statRows(stats, columns).forEach { row ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
                ) {
                    row.forEach { StatTile(it, Modifier.weight(1f), surfArt) }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            // Calories always come last, spanning the whole row (ux-activity-extras.md §6).
            calories?.takeIf { it.hasParts }?.let { CaloriesTile(it, activityColor) }
        }
    }
}

/** Full-width Calories tile: total as the hero, a two-segment active/resting bar and a legend (ux-activity-extras.md §6). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CaloriesTile(calories: CaloriesBreakdown, activeColor: Color) {
    val active = calories.active ?: return
    val resting = calories.resting ?: return
    val restingColor = MaterialTheme.colorScheme.outlineVariant
    val description = stringResource(
        R.string.act_calories_description,
        Format.integer(calories.total),
        Format.integer(active),
        Format.integer(resting),
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(SaltboardSpacing.xs)
            .clearAndSetSemantics { contentDescription = description },
    ) {
        Row {
            Text(
                Format.integer(calories.total),
                style = MaterialTheme.typography.titleLarge.metricNumber(),
                maxLines = 1,
                modifier = Modifier.alignByBaseline(),
            )
            Text(
                " " + Format.kcalSymbol(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier.alignByBaseline(),
            )
        }
        Spacer(Modifier.height(SaltboardSpacing.numberToLabel))
        Text(
            stringResource(R.string.act_stat_calories),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(SaltboardSpacing.xs))
        BoxWithConstraints(Modifier.fillMaxWidth().height(8.dp)) {
            val gap = 2.dp
            val barShape = SaltboardTheme.corners.shape(4.dp)
            val available = (maxWidth - gap).coerceAtLeast(0.dp)
            val total = (active + resting).toFloat()
            val restingWidth = (available * (resting / total)).coerceAtLeast(
                4.dp,
            ).coerceAtMost(available)
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                Box(
                    Modifier.width(
                        available - restingWidth,
                    ).fillMaxHeight().clip(barShape).background(activeColor),
                )
                Box(
                    Modifier.width(
                        restingWidth,
                    ).fillMaxHeight().clip(barShape).background(restingColor),
                )
            }
        }
        Spacer(Modifier.height(SaltboardSpacing.xxs))
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            LegendEntry(
                active,
                stringResource(R.string.act_calories_active),
                activeColor,
                Modifier.padding(end = SaltboardSpacing.m),
            )
            LegendEntry(resting, stringResource(R.string.act_calories_resting), restingColor)
        }
    }
}

@Composable
private fun LegendEntry(value: Long, word: String, swatch: Color, modifier: Modifier = Modifier) {
    val numberColor = MaterialTheme.colorScheme.onSurface
    val wordColor = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
    ) {
        Box(Modifier.size(8.dp).clip(SaltboardTheme.corners.shape(2.dp)).background(swatch))
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(color = numberColor)) { append(Format.integer(value)) }
                append(" ")
                withStyle(SpanStyle(color = wordColor)) { append(word) }
            },
            style = MaterialTheme.typography.labelMedium.tabularNumbers(),
        )
    }
}

/**
 * One stat tile: the value on top, then the icon and the label (wrapping to two lines under the
 * label's own start, so icons stay in one column). Its height never depends on extras: a
 * comparison or "Garmin estimate" lives in the info sheet, opened by tapping a tile with
 * [StatItem.hasInfoSheet]. One rule: an ⓘ, inline right after the label's last
 * word, always means the tile is tappable (ripple, TalkBack "double-tap to show details"); a tile
 * with nothing to explain has none.
 */
@Composable
private fun StatTile(item: StatItem, modifier: Modifier = Modifier, surfArt: Boolean = false) {
    val label = stringResource(item.label)
    // The caveat is read with the tile; the sheet behind the tap explains it.
    val note = when (item.info) {
        StatInfo.WaterHeartRate -> stringResource(R.string.act_water_hr_note)
        StatInfo.UnreliableElevation -> stringResource(R.string.act_elevation_unreliable_note)
        else -> null
    }
    val valueSpoken = spokenValue(item.value.number, item.value.unit)
    val hasSheet = item.hasInfoSheet(surfArt)
    var showSheet by rememberSaveable(item.label) { mutableStateOf(false) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .then(
                if (hasSheet) {
                    Modifier.clickable(
                        onClickLabel = stringResource(R.string.act_stat_info_action),
                    ) { showSheet = true }
                } else {
                    Modifier
                },
            )
            .padding(horizontal = SaltboardSpacing.xs, vertical = SaltboardSpacing.xs)
            .semantics(mergeDescendants = true) {
                contentDescription = listOfNotNull(label, valueSpoken, note).joinToString(", ")
            },
        verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.numberToLabel),
    ) {
        // Dimmed (water-sport HR) values use onSurfaceVariant instead of alpha, so text keeps 4.5:1 contrast.
        val valueColor = if (item.dimmed) muted else MaterialTheme.colorScheme.onSurface
        Row {
            Text(
                item.value.number,
                style = MaterialTheme.typography.titleLarge.metricNumber(),
                color = valueColor,
                maxLines = 1,
                modifier = Modifier.alignByBaseline(),
            )
            if (item.value.unit.isNotEmpty()) {
                Text(
                    " " + item.value.unit,
                    style = MaterialTheme.typography.labelMedium,
                    color = muted,
                    maxLines = 1,
                    modifier = Modifier.alignByBaseline(),
                )
            }
        }
        // Top-aligned: a wrapping label grows downwards; the icon stays level with its first line.
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
        ) {
            statGlyph(item.label)?.let { StatTileIcon(it, surfArt) }
            Text(
                buildAnnotatedString {
                    append(label)
                    if (hasSheet) {
                        append("\u00A0")
                        appendInlineContent(INFO_MARK, "ⓘ")
                    }
                },
                inlineContent = if (hasSheet) infoMarkContent(muted) else emptyMap(),
                style = MaterialTheme.typography.labelMedium,
                color = muted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false).padding(top = 1.dp),
            )
        }
    }
    if (showSheet) StatInfoSheet(item, surfArt) { showSheet = false }
}

/** Inline-content id of the ⓘ after a tappable tile's label. */
private const val INFO_MARK = "info"

/** The ⓘ as inline text content: 12 sp, centred on the label's line, in [tint]; decorative. */
private fun infoMarkContent(tint: Color): Map<String, InlineTextContent> = mapOf(
    INFO_MARK to InlineTextContent(
        Placeholder(12.sp, 12.sp, PlaceholderVerticalAlign.TextCenter),
    ) {
        Icon(
            Icons.Outlined.Info,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.fillMaxSize(),
        )
    },
)

/** A details chart card: [title], an optional [note] line under it, then the chart ([content]). */
@Composable
internal fun ChartCard(title: String, note: String?, content: @Composable () -> Unit) {
    ChartCardFrame(
        title = { Text(title, style = MaterialTheme.typography.titleMedium) },
        note = note?.let {
            {
                Text(
                    it,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        content = content,
    )
}

/**
 * The layout of a details chart card, shared by [ChartCard] and [ChartPlaceholder] so a placeholder
 * has the real card's padding and spacing: [title], an optional [note] line, then the chart.
 */
@Composable
private fun ChartCardFrame(
    title: @Composable () -> Unit,
    note: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    SaltboardCard(modifier) {
        Column(
            Modifier.padding(SaltboardSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
        ) {
            title()
            note?.invoke()
            content()
        }
    }
}

/** Runs shaded on a session chart: 12% of the activity color (ux-activity-extras.md §7). */
private const val RUN_BAND_ALPHA = 0.12f

/** Legend under the chart title when runs are shaded, so the bands are not explained by color alone. */
@Composable
private fun runBandsNote(runBands: List<ClosedFloatingPointRange<Double>>): String? =
    if (runBands.isEmpty()) null else stringResource(R.string.act_chart_runs_legend)

/**
 * The heart-rate card's note line: the water-sport caveat ([dimmed]) and the runs legend; null =
 * none ([heartRateCardHasNote], the rule its placeholder follows too).
 */
@Composable
private fun heartRateNote(
    dimmed: Boolean,
    runBands: List<ClosedFloatingPointRange<Double>>,
): String? {
    if (!heartRateCardHasNote(dimmed, runBands.isNotEmpty())) return null
    return listOfNotNull(
        if (dimmed) stringResource(R.string.act_water_hr_note) else null,
        runBandsNote(runBands),
    ).joinToString(" · ")
}

/** The speed card's note line: the runs legend; null = none ([speedCardHasNote]). */
@Composable
private fun speedNote(runBands: List<ClosedFloatingPointRange<Double>>): String? =
    if (speedCardHasNote(runBands.isNotEmpty())) runBandsNote(runBands) else null

/** Chart description with the number of shaded runs appended for TalkBack. */
@Composable
private fun withRunBands(
    description: String,
    runBands: List<ClosedFloatingPointRange<Double>>,
): String = if (runBands.isEmpty()) {
    description
} else {
    description + ". " +
        pluralStringResource(R.plurals.act_chart_runs_description, runBands.size, runBands.size)
}

@Composable
private fun HeartRateCard(
    series: ChartSeries,
    dimmed: Boolean,
    color: Color,
    runBands: List<ClosedFloatingPointRange<Double>> = emptyList(),
) {
    val description = withRunBands(
        stringResource(
            R.string.act_hr_chart_description,
            Format.integer(series.average),
            Format.integer(series.max),
        ),
        runBands,
    )
    ChartCard(
        title = stringResource(R.string.act_chart_heart_rate),
        note = heartRateNote(dimmed, runBands),
    ) {
        SaltboardLineChart(
            x = series.x,
            y = series.y,
            height = SaltboardSizes.chartOnDetail,
            // Dim only the line, not the axis labels (contrast).
            color = if (dimmed) color.copy(alpha = 0.6f) else color,
            areaFill = true,
            unit = stringResource(R.string.unit_bpm),
            gapThreshold = 1.0,
            contentDescription = description,
            xBands = runBands,
            xBandColor = color.copy(alpha = RUN_BAND_ALPHA),
        )
    }
}

@Composable
private fun SpeedCard(
    series: ChartSeries,
    color: Color,
    runBands: List<ClosedFloatingPointRange<Double>> = emptyList(),
) {
    val units = LocalUnitSystem.current
    val top = Measure(Format.decimal(series.max), units.speedUnit)
    val description =
        withRunBands(
            stringResource(R.string.act_speed_chart_description, spokenMeasure(top)),
            runBands,
        )
    ChartCard(title = stringResource(R.string.act_chart_speed), note = speedNote(runBands)) {
        SaltboardLineChart(
            x = series.x,
            y = series.y,
            height = SaltboardSizes.chartOnDetail,
            color = color,
            unit = units.speedUnit.symbol,
            gapThreshold = 1.0,
            contentDescription = description,
            xBands = runBands,
            xBandColor = color.copy(alpha = RUN_BAND_ALPHA),
        )
    }
}

/**
 * Interactive full-screen route (pan, zoom, rotate). Back or the close button returns to the detail.
 * While the back gesture is dragged the map shrinks to 90% and rounds its corners to `extraLarge`
 * (predictive-back preview for an in-screen overlay).
 */
@Composable
private fun FullScreenMap(
    ui: ActivityDetailUi,
    color: Color,
    selectedRun: Int?,
    transitColor: Color,
    mapRuns: List<TrackRun>,
    runsAreLaps: Boolean,
    onClose: () -> Unit,
) {
    var backProgress by remember { mutableFloatStateOf(0f) }
    PredictiveBackHandler { events ->
        try {
            events.collect { event -> backProgress = event.progress }
            onClose()
        } catch (e: CancellationException) {
            backProgress = 0f
            throw e
        }
    }
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val corner = MaterialTheme.shapes.extraLarge.topStart
    val corners = SaltboardTheme.corners
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                val scale = 1f - 0.1f * backProgress
                scaleX = scale
                scaleY = scale
                shape = corners.shapePx(corner.toPx(size, this) * backProgress)
                clip = backProgress > 0f
            }
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        TrackMap(
            track = ui.track,
            lineColor = color,
            modifier = Modifier.fillMaxSize(),
            interactive = true,
            cameraPadding = TrackMapDefaults.cameraPadding(
                extraTop =
                    statusTop + SaltboardSpacing.xxl,
            ),
            runs = mapRuns,
            selectedRun = selectedRun,
            accentColor = LONGEST_RUN_ACCENT,
            transitColor = transitColor,
            runsAreLaps = runsAreLaps,
        )
        FilledTonalIconButton(
            onClick = onClose,
            shapes = saltboardIconButtonShapes(),
            modifier = Modifier
                .align(Alignment.TopStart)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(SaltboardSpacing.xs),
        ) {
            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.act_close_map))
        }
    }
}

/**
 * Accent of the longest run on the map and in the list: amber, distinct from every activity color and
 * visible on both the light and the dark basemap (always paired with the "Longest" label).
 */
private val LONGEST_RUN_ACCENT = Color(0xFFE38A00)

/** Words of a [ScopeSet]: lowercase and title-case noun, the whole-scope chip and its full name, the star word. */
private data class ScopeWords(
    val noun: String,
    val nounTitle: String,
    val wholeChip: String,
    val wholeName: String,
    val star: String,
    val count: String,
)

@Composable
private fun scopeWords(set: ScopeSet): ScopeWords {
    val (noun, title) = when (set.noun) {
        ScopeNoun.Run -> stringResource(R.string.act_noun_run) to
            stringResource(R.string.act_noun_run_title)

        ScopeNoun.Lap -> stringResource(R.string.act_noun_lap) to
            stringResource(R.string.act_noun_lap_title)

        ScopeNoun.Split -> if (LocalUnitSystem.current == UnitSystem.Imperial) {
            stringResource(R.string.act_noun_split_mi) to
                stringResource(R.string.act_noun_split_title_mi)
        } else {
            stringResource(R.string.act_noun_split) to stringResource(R.string.act_noun_split_title)
        }

        ScopeNoun.Interval -> stringResource(R.string.act_noun_interval) to
            stringResource(R.string.act_noun_interval_title)
    }
    val wholeName = when (set.whole) {
        WholeNoun.Session -> stringResource(R.string.act_scope_session_cd)
        WholeNoun.Run -> stringResource(R.string.act_whole_run)
        WholeNoun.Walk -> stringResource(R.string.act_whole_walk)
        WholeNoun.Hike -> stringResource(R.string.act_whole_hike)
        WholeNoun.Ride -> stringResource(R.string.act_whole_ride)
        WholeNoun.Swim -> stringResource(R.string.act_whole_swim)
        WholeNoun.Activity -> stringResource(R.string.act_whole_activity)
    }
    val count = when (set.noun) {
        ScopeNoun.Run -> pluralStringResource(R.plurals.act_count_runs, set.count, set.count)

        ScopeNoun.Lap -> pluralStringResource(R.plurals.act_count_laps, set.count, set.count)

        ScopeNoun.Split -> pluralStringResource(
            if (LocalUnitSystem.current ==
                UnitSystem.Imperial
            ) {
                R.plurals.act_count_splits_mi
            } else {
                R.plurals.act_count_splits
            },
            set.count,
            set.count,
        )

        ScopeNoun.Interval -> pluralStringResource(
            R.plurals.act_count_intervals,
            set.count,
            set.count,
        )
    }
    return ScopeWords(
        noun = noun,
        nounTitle = title,
        wholeChip = if (set.whole ==
            WholeNoun.Session
        ) {
            stringResource(R.string.act_whole_session)
        } else {
            wholeName
        },
        wholeName = wholeName,
        star = stringResource(
            if (set.noun ==
                ScopeNoun.Run
            ) {
                R.string.act_run_longest
            } else {
                R.string.act_laps_fastest
            },
        ),
        count = count,
    )
}

/**
 * Whole-activity / entry scope (ux-activity-extras.md §7, docs/ux-activity-extras.md 2.3): a row of single-select chips
 * ("Session" or "Whole run", then 1..n, a star on the longest run or fastest lap). Drives the map, stats and charts.
 * Opaque surface so it can stick under the top bar. The "‹ label ›" stepper lives in a floating toolbar ([RunStepper]).
 */
@Composable
private fun ScopeBar(
    scopes: ScopeSet,
    selected: Int?,
    onSelect: (Int?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val chipState = rememberLazyListState()
    // A drag against either end of the row: one "wall" double click (design.md §8) and the
    // pager's stretch and spring-back (§2.4).
    val edgeHaptics = rememberScrollHaptics(chipState.interactionSource)
    val edge = rememberEdgeSpring(chipState.interactionSource)
    val words = scopeWords(scopes)
    val selectedIndex =
        selected?.let { n -> scopes.entries.indexOfFirst { it.number == n } + 1 } ?: 0
    LaunchedEffect(selectedIndex) {
        val visible = chipState.layoutInfo.visibleItemsInfo
        val fullyVisible = visible.any {
            it.index == selectedIndex && it.offset >= 0 &&
                it.offset + it.size <= chipState.layoutInfo.viewportEndOffset
        }
        if (!fullyVisible) chipState.animateScrollToItem((selectedIndex - 1).coerceAtLeast(0))
    }
    Column(
        modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(vertical = SaltboardSpacing.xs),
    ) {
        LazyRow(
            modifier = Modifier.edgeSpring(edge, edgeHaptics),
            state = chipState,
            contentPadding = PaddingValues(horizontal = SaltboardSpacing.gutter),
            horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
            overscrollEffect = null,
        ) {
            item(key = "whole") {
                FilterChip(
                    selected = selected == null,
                    onClick = { onSelect(null) },
                    label = { Text(words.wholeChip) },
                    modifier = Modifier.semantics { contentDescription = words.wholeName },
                )
            }
            items(scopes.entries, key = { it.number }) { entry ->
                val cd = if (entry.isLongest) {
                    stringResource(
                        R.string.act_scope_entry_starred,
                        words.nounTitle,
                        entry.number,
                        words.star.lowercase(),
                    )
                } else {
                    stringResource(R.string.act_scope_entry, words.nounTitle, entry.number)
                }
                FilterChip(
                    selected = selected == entry.number,
                    onClick = { onSelect(entry.number) },
                    label = {
                        Text(
                            Format.integer(entry.number),
                            style = MaterialTheme.typography.labelLarge.tabularNumbers(),
                        )
                    },
                    leadingIcon = if (entry.isLongest) {
                        {
                            Icon(
                                Icons.Filled.Star,
                                contentDescription = null,
                                modifier = Modifier.size(FilterChipDefaults.IconSize),
                            )
                        }
                    } else {
                        null
                    },
                    modifier = Modifier.semantics { contentDescription = cd },
                )
            }
        }
    }
}

/** "‹ Lap 3 of 9 ›" in the floating toolbar: steps through the whole activity and its entries. */
@Composable
private fun RunStepper(scopes: ScopeSet, selected: Int?, onSelect: (Int?) -> Unit) {
    val count = scopes.count
    val numbers = scopes.entries.map { it.number }
    val words = scopeWords(scopes)
    val motion = MaterialTheme.motionScheme
    val position = selected?.let { numbers.indexOf(it) } ?: -1
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(
            onClick = { onSelect(if (position <= 0) null else numbers[position - 1]) },
            shapes = saltboardIconButtonShapes(),
            enabled = selected != null,
        ) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = stringResource(R.string.act_scope_previous, words.noun),
            )
        }
        val current = scopes.scope(selected)
        val is24Hour = is24HourClock()
        val wholeLabel = "${words.wholeName} · ${words.count}"
        val announcement = if (current == null) {
            stringResource(R.string.act_scope_announce_whole, words.wholeName, words.count)
        } else {
            stringResource(
                R.string.act_scope_announce_entry,
                words.nounTitle,
                position + 1,
                count,
                if (current.isLongest) ", " + words.star.lowercase() else "",
                words.noun,
            )
        }
        val entryLabel = current?.let { entry ->
            listOfNotNull(
                stringResource(R.string.act_scope_entry_of, words.nounTitle, position + 1, count),
                if (entry.isLongest) words.star else null,
                entry.clockText(is24Hour),
            ).joinToString(" · ")
        }
        AnimatedContent(
            targetState = selected,
            transitionSpec = {
                val direction = if ((targetState ?: 0) >= (initialState ?: 0)) 1 else -1
                (
                    slideInHorizontally(motion.fastSpatialSpec()) { w -> direction * w / 3 } +
                        fadeIn(motion.defaultEffectsSpec())
                    ) togetherWith
                    (
                        slideOutHorizontally(motion.fastSpatialSpec()) { w -> -direction * w / 3 } +
                            fadeOut(motion.defaultEffectsSpec())
                        )
            },
            contentAlignment = Alignment.Center,
            label = "scope-label",
            modifier = Modifier
                .widthIn(min = 120.dp, max = 220.dp)
                .semantics {
                    heading()
                    liveRegion = LiveRegionMode.Polite
                    contentDescription = announcement
                },
        ) { sel ->
            Text(
                if (sel == null) wholeLabel else entryLabel ?: wholeLabel,
                style = MaterialTheme.typography.titleSmall.tabularNumbers(),
                textAlign = TextAlign.Center,
                maxLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        IconButton(
            onClick = { onSelect(if (position < 0) numbers.first() else numbers[position + 1]) },
            shapes = saltboardIconButtonShapes(),
            enabled = numbers.isNotEmpty() && position < numbers.lastIndex,
        ) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = stringResource(R.string.act_scope_next, words.noun),
            )
        }
    }
}

/** Runs (waves) inside the activity: summary tiles and a selectable list; the selected run is highlighted on the map. */
@Composable
private fun RunsCard(
    runs: RunsUi,
    color: Color,
    selected: Int?,
    hasMap: Boolean,
    onSelect: (Int) -> Unit,
) {
    SaltboardCard {
        Column(
            Modifier.padding(vertical = SaltboardSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
        ) {
            Column(Modifier.padding(horizontal = SaltboardSpacing.cardPadding)) {
                Text(
                    stringResource(R.string.act_runs_title),
                    style = MaterialTheme.typography.titleMedium,
                )
                if (hasMap) {
                    Text(
                        stringResource(R.string.act_runs_hint),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            val columns = if (LocalDensity.current.fontScale > 1.3f) 2 else 3
            // In run scope the stats grid already shows that run: the card is just the list.
            if (selected ==
                null
            ) {
                Column(
                    Modifier.padding(horizontal = SaltboardSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
                ) {
                    runs.summary.chunked(columns).forEach { row ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
                        ) {
                            row.forEach { StatTile(it, Modifier.weight(1f)) }
                            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            Column {
                runs.rows.forEach { row ->
                    RunRowItem(
                        row,
                        color,
                        selected == row.number,
                        clickable = true,
                        onSelect = onSelect,
                    )
                }
            }
        }
    }
}

@Composable
private fun RunRowItem(
    row: RunRow,
    color: Color,
    isSelected: Boolean,
    clickable: Boolean,
    onSelect: (Int) -> Unit,
) {
    val markerColor = if (row.isLongest) LONGEST_RUN_ACCENT else color
    val selectedLabel = stringResource(R.string.act_run_selected)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (isSelected) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent,
            )
            .then(
                if (clickable) {
                    Modifier.clickable(role = Role.Button) {
                        onSelect(row.number)
                    }
                } else {
                    Modifier
                },
            )
            .padding(horizontal = SaltboardSpacing.cardPadding, vertical = SaltboardSpacing.xs)
            .semantics(mergeDescendants = true) {
                if (isSelected) stateDescription = selectedLabel
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
    ) {
        Box(
            Modifier.size(28.dp).clip(SaltboardCorners.Circle).background(markerColor),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                Format.integer(row.number),
                style = MaterialTheme.typography.labelLarge.tabularNumbers(),
                color = if (markerColor.luminance() > 0.45f) Color.Black else Color.White,
            )
        }
        Column(Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
            ) {
                val main = listOfNotNull(
                    row.distance?.let { "${it.number} ${it.unit}" },
                    row.duration,
                ).joinToString(" · ")
                Text(
                    main.ifEmpty { stringResource(R.string.act_run_number, row.number) },
                    style = MaterialTheme.typography.titleSmall.tabularNumbers(),
                )
                if (row.isLongest) {
                    Text(
                        stringResource(R.string.act_run_longest),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            val speeds = listOfNotNull(
                row.avgSpeed?.let {
                    stringResource(R.string.act_run_avg, "${it.number} ${it.unit}")
                },
                row.maxSpeed?.let {
                    stringResource(R.string.act_run_max, "${it.number} ${it.unit}")
                },
            ).joinToString(" · ")
            if (speeds.isNotEmpty()) {
                Text(
                    speeds,
                    style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private val TOP_BAR_HEIGHT = 64.dp
