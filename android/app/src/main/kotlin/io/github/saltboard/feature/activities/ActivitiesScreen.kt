// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activities

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FilterAltOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.saltboard.R
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.ui.AutoRefreshEffect
import io.github.saltboard.core.ui.DateSkeleton
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalAppClock
import io.github.saltboard.core.ui.LocalUnitSystem
import io.github.saltboard.core.ui.activityTypeLabel
import io.github.saltboard.core.ui.art.CardDecorationStrategy
import io.github.saltboard.core.ui.art.LocalSurfArt
import io.github.saltboard.core.ui.art.SportMotif
import io.github.saltboard.core.ui.art.SurfScene
import io.github.saltboard.core.ui.art.SurfSceneVariant
import io.github.saltboard.core.ui.art.SurferOutlinedIcon
import io.github.saltboard.core.ui.art.cardDecoration
import io.github.saltboard.core.ui.components.ActivityGlyph
import io.github.saltboard.core.ui.components.GarminSourceLabel
import io.github.saltboard.core.ui.components.ListSkeleton
import io.github.saltboard.core.ui.components.SaltboardContainedLoadingIndicator
import io.github.saltboard.core.ui.components.SaltboardPullToRefreshBox
import io.github.saltboard.core.ui.components.SaltboardRefreshBar
import io.github.saltboard.core.ui.components.SaltboardStateView
import io.github.saltboard.core.ui.components.SaltboardTopAppBar
import io.github.saltboard.core.ui.components.activityContainerKey
import io.github.saltboard.core.ui.components.saltboardSharedContainer
import io.github.saltboard.core.ui.components.stateIcon
import io.github.saltboard.core.ui.fullScreenMessageRes
import io.github.saltboard.core.ui.is24HourClock
import io.github.saltboard.core.ui.messageRes
import io.github.saltboard.core.ui.spokenPacePerMeters
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.activityTypeIcon
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.core.ui.translucent.LocalTranslucentChrome
import io.github.saltboard.core.ui.translucent.SaltboardScreenContent
import io.github.saltboard.core.ui.translucent.saltboardScaffoldInsets
import io.github.saltboard.core.ui.translucent.withTranslucentChrome
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.di.saltboardViewModel
import java.time.YearMonth

/**
 * ACTIVITIES (product.md "Activities", design.md 4): newest first, sticky month headers, rows with a
 * type glyph container, name, date/time, duration, distance and one key metric; infinite paging and
 * pull-to-refresh.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivitiesScreen(
    onOpenActivity: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    filter: ActivityFilter? = null,
    onBack: (() -> Unit)? = null,
) {
    // A filtered list (from Week/Month "Activities by type") is pushed with a back arrow and its own ViewModel;
    // the tab (filter == null) starts with the last filter of the session, seeded from the stored
    // one (docs/ux-period-navigation.md 6).
    val viewModel = saltboardViewModel(key = filter?.let { "activities-$it" }) {
        ActivitiesViewModel(
            it.repository,
            it.activityIndex,
            filter,
            storeFilter = { f ->
                it.preferences.setActivitiesFilter(ActivityFilterPersistence.encode(f))
            },
            clock = it.clock,
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Back in the foreground / tab shown: new activities once the list is stale (cache policy).
    AutoRefreshEffect(onRefreshIfStale = viewModel::refreshIfStale)
    var openSheet by rememberSaveable { mutableStateOf<FilterSheet?>(null) }
    var customRange by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val errorText = state.error?.let { stringResource(it.messageRes()) }
    val retry = stringResource(R.string.action_retry)
    LaunchedEffect(state.error) {
        if (state.items.isNotEmpty() && errorText != null) {
            if (snackbar.showSnackbar(errorText, actionLabel = retry) ==
                SnackbarResult.ActionPerformed
            ) {
                viewModel.refresh()
            }
        }
    }
    val listState = rememberLazyListState()
    val sections = remember(state.items) { groupByMonth(state.items) }

    // Load the next page when the last visible row is within 5 of the end.
    val nearEnd by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 5
        }
    }
    LaunchedEffect(nearEnd, state.items.size) { if (nearEnd) viewModel.loadMore() }

    // The top bar collapses from medium-flexible to small on scroll.
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = saltboardScaffoldInsets(),
        topBar = {
            SaltboardTopAppBar(
                title = stringResource(R.string.nav_activities),
                onBack = onBack,
                onSettings = if (onBack == null) onOpenSettings else null,
                scrollBehavior = scrollBehavior,
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        SaltboardScreenContent(padding) {
            // Translucent bars: the filter row stays below the top bar; only the list runs under
            // the tab bar.
            val chrome = LocalTranslucentChrome.current
            Column(Modifier.fillMaxSize().padding(top = chrome.top)) {
                CompositionLocalProvider(LocalTranslucentChrome provides chrome.copy(top = 0.dp)) {
                    // Data-source attribution right under the title, outside the list: the same
                    // place whether the list loads, failed, is empty or shows its totals line
                    // (Garmin API Brand Guidelines, #191).
                    // Tight above the chips (they keep their own touch margin): about 20 dp in all.
                    GarminSourceLabel(
                        Modifier.padding(
                            start = SaltboardSpacing.gutter,
                            end = SaltboardSpacing.gutter,
                            top = SaltboardSpacing.xxs,
                        ),
                    )
                    ActivityFilterBar(
                        filter = state.filter,
                        facets = state.facets,
                        onOpen = { openSheet = it },
                        onClearAll = viewModel::clearAll,
                    )
                    // A user pull shows the pull-to-refresh indicator only; an automatic refresh shows the wavy bar.
                    var userPull by remember { mutableStateOf(false) }
                    LaunchedEffect(state.isRefreshing, userPull) {
                        if (!state.isRefreshing) {
                            userPull =
                                false
                        }
                    }
                    SaltboardPullToRefreshBox(
                        isRefreshing = state.isRefreshing && userPull,
                        onRefresh = {
                            userPull = true
                            viewModel.refresh()
                        },
                        modifier = Modifier.fillMaxWidth().weight(1f),
                    ) {
                        val listPadding = PaddingValues(0.dp).withTranslucentChrome()
                        val bottomPadding = listPadding.calculateBottomPadding()
                        // Short list: the end item grows to the bottom of the viewport, so the beach
                        // reaches the bottom edge instead of stopping mid-screen.
                        val endMinHeightPx by remember(listState) {
                            derivedStateOf {
                                val info = listState.layoutInfo
                                listEndMinHeightPx(
                                    viewportPx = info.viewportSize.height,
                                    beforePaddingPx = info.beforeContentPadding,
                                    afterPaddingPx = info.afterContentPadding,
                                    totalItems = info.totalItemsCount,
                                    firstVisibleIndex = listState.firstVisibleItemIndex,
                                    visible = info.visibleItemsInfo.map {
                                        (it.key == END_KEY) to
                                            it.size
                                    },
                                )
                            }
                        }
                        when {
                            state.isLoading && state.items.isEmpty() && state.error == null -> ListSkeleton()

                            state.items.isEmpty() && state.error != null -> ScrollableState {
                                val error = state.error
                                SaltboardStateView(
                                    icon = error.stateIcon(),
                                    text = stringResource(
                                        error?.fullScreenMessageRes()
                                            ?: R.string.error_refresh_failed,
                                    ),
                                    actionLabel = retry,
                                    onAction = viewModel::refresh,
                                )
                            }

                            state.items.isEmpty() -> ScrollableState {
                                if (state.filter.isEmpty) {
                                    SaltboardStateView(
                                        icon = SurferOutlinedIcon,
                                        text = stringResource(R.string.activities_empty),
                                        postcard = true,
                                    )
                                } else {
                                    SaltboardStateView(
                                        icon = Icons.Outlined.FilterAltOff,
                                        text = stringResource(R.string.activities_filter_empty),
                                        actionLabel = stringResource(
                                            R.string.act_filter_clear_filters,
                                        ),
                                        onAction = viewModel::clearAll,
                                        postcard = true,
                                    )
                                }
                            }

                            else -> LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = listPadding,
                            ) {
                                // Each month is one M3E segmented group: rows 2 dp apart, the first and last
                                // rounded more, no dividers.
                                sections.forEachIndexed { index, section ->
                                    stickyHeader(
                                        key = "month-${section.month ?: "none"}-$index",
                                        contentType = "header",
                                    ) { _ ->
                                        MonthHeader(section.month)
                                    }
                                    val count = section.items.size
                                    itemsIndexed(section.items, key = { _, it ->
                                        it.activityId
                                    }, contentType = { _, _ -> "row" }) { i, item ->
                                        ActivityRow(
                                            item = item,
                                            index = i,
                                            count = count,
                                            onClick = { onOpenActivity(item.activityId) },
                                            modifier = Modifier.padding(
                                                start = SaltboardSpacing.gutter,
                                                end = SaltboardSpacing.gutter,
                                                bottom = if (i ==
                                                    count - 1
                                                ) {
                                                    SaltboardSpacing.cardGap
                                                } else {
                                                    ListItemDefaults.SegmentedGap
                                                },
                                            ),
                                        )
                                    }
                                }
                                if (state.isLoadingMore) {
                                    item(key = "loading-more", contentType = "footer") {
                                        val label = stringResource(R.string.act_loading_more)
                                        Box(
                                            Modifier.fillMaxWidth().padding(
                                                SaltboardSpacing.m,
                                            ).semantics {
                                                this.contentDescription =
                                                    label
                                            },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            SaltboardContainedLoadingIndicator()
                                        }
                                    }
                                }
                                // After the last page: the end line and the tonal "end of the beach" (docs/ux-art.md §2).
                                if (state.endReached && !state.isLoadingMore) {
                                    item(key = END_KEY, contentType = "end") {
                                        ListEnd(
                                            oldest = sections.lastOrNull()?.month,
                                            filtered = !state.filter.isEmpty,
                                            minHeightPx = endMinHeightPx,
                                            bleedBottom = bottomPadding,
                                        )
                                    }
                                }
                            }
                        }
                        SaltboardRefreshBar(
                            visible = (state.isRefreshing && !userPull) || state.revalidating,
                            modifier = Modifier.align(Alignment.TopCenter),
                        )
                    }
                }
            }
        }
    }

    when (openSheet) {
        FilterSheet.Type -> TypeFilterSheet(
            filter = state.filter,
            facets = state.facets,
            onToggleGroup = viewModel::toggleGroup,
            onToggleType = viewModel::toggleType,
            onClear = viewModel::clearTypes,
            onDismiss = { openSheet = null },
        )

        FilterSheet.Period -> PeriodFilterSheet(
            filter = state.filter,
            facets = state.facets,
            onPick = viewModel::setPeriod,
            onCustom = { customRange = true },
            onDismiss = { openSheet = null },
        )

        null -> Unit
    }
    if (customRange) {
        CustomRangeDialog(
            current = (state.filter.period as? ActivityPeriod.Custom)?.dates,
            minYear = state.facets?.years?.minOfOrNull { it.year }
                ?: LocalAppClock.current.today().year,
            onPick = { range ->
                customRange = false
                viewModel.setPeriod(ActivityPeriod.Custom(range))
            },
            onDismiss = { customRange = false },
        )
    }
}

/** "March 2020" in the user's locale, capitalised. */
private fun monthLabel(month: YearMonth): String =
    Format.date(month, DateSkeleton.MONTH_YEAR).replaceFirstChar { it.titlecase(Format.locale()) }

/**
 * End of the list: "That's every activity since March 2020" ([oldest] = month of the last row)
 * and, with "Surf art" on, the tonal scene under it: at least 170 dp, and taller when the list is
 * short so the item fills [minHeightPx] (the rest of the viewport, px) and the water reaches the
 * bottom edge. The scene also draws [bleedBottom] further, into the list's bottom padding behind
 * the floating tab bar, without adding height (as the Settings footer does).
 */
@Composable
private fun ListEnd(oldest: YearMonth?, filtered: Boolean, minHeightPx: Int, bleedBottom: Dp) {
    val text = when {
        oldest == null -> stringResource(R.string.activities_end)
        filtered -> stringResource(R.string.activities_end_filtered_since, monthLabel(oldest))
        else -> stringResource(R.string.activities_end_since, monthLabel(oldest))
    }
    val surfArt = LocalSurfArt.current
    Layout(
        content = {
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(
                    horizontal = SaltboardSpacing.gutter,
                    vertical = SaltboardSpacing.m,
                ),
            )
            if (surfArt) {
                // Anchored to the bottom: the beach keeps its 170 dp composition at the bottom of
                // the box (above the bleed), and a taller box only adds empty tonal sky above it.
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val sceneHeight = maxHeight - bleedBottom
                    val water = LIST_END_ART_HEIGHT * (1f - SurfSceneVariant.ListEnd.horizon)
                    val horizon = if (maxHeight > 0.dp) (sceneHeight - water) / maxHeight else 0f
                    SurfScene(
                        SurfSceneVariant.ListEnd,
                        Modifier.fillMaxSize(),
                        horizon = horizon.coerceIn(0f, 1f),
                    )
                }
            }
        },
        modifier = Modifier.fillMaxWidth(),
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val label = measurables[0].measure(Constraints(maxWidth = width))
        // The scene: at least 170 dp, or the rest of [minHeightPx]; drawn [bleedBottom] taller
        // than it reports, into the list's bottom padding behind the tab bar.
        val artHeight = if (measurables.size > 1) {
            maxOf(LIST_END_ART_HEIGHT.roundToPx(), minHeightPx - label.height)
        } else {
            0
        }
        val art = measurables.getOrNull(1)
            ?.measure(Constraints.fixed(width, artHeight + bleedBottom.roundToPx()))
        layout(width, label.height + artHeight) {
            label.placeRelative((width - label.width) / 2, 0)
            art?.placeRelative(0, label.height)
        }
    }
}

/** Key of the end-of-list item (its height is left out of [listEndMinHeightPx]'s sum). */
private const val END_KEY = "end"

/**
 * Minimum height (px) of the end-of-list item so that a short list fills its viewport: the
 * viewport minus the list paddings and every other item, when all items are laid out (the first
 * visible is item 0 and every item is visible). 0 for a list longer than the viewport, where the
 * item keeps its natural height and scrolls after the last row. [visible] holds (is the end item,
 * size px) for each visible item.
 */
internal fun listEndMinHeightPx(
    viewportPx: Int,
    beforePaddingPx: Int,
    afterPaddingPx: Int,
    totalItems: Int,
    firstVisibleIndex: Int,
    visible: List<Pair<Boolean, Int>>,
): Int {
    if (viewportPx <= 0 || firstVisibleIndex != 0 || visible.size != totalItems) return 0
    if (visible.none { it.first }) return 0
    val others = visible.filterNot { it.first }.sumOf { it.second }
    return (viewportPx - beforePaddingPx - afterPaddingPx - others).coerceAtLeast(0)
}

private val LIST_END_ART_HEIGHT = 170.dp

@Composable
private fun MonthHeader(month: YearMonth?) {
    val text = month?.let(::monthLabel) ?: ""
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = SaltboardSpacing.gutter, vertical = SaltboardSpacing.xs)
            .semantics { heading() },
    )
}

/**
 * One row of the list: [item]'s glyph, name, start, duration, distance ([rowDistance]) and key
 * metric ([keyMetric]), every number through [Format] in the app's locale. [index] and [count]
 * place the row in its month's segmented group.
 */
@Composable
internal fun ActivityRow(
    item: ActivityListItem,
    index: Int,
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val group = ActivityGroup.fromTypeKey(item.typeKey)
    val units = LocalUnitSystem.current
    val is24Hour = is24HourClock()
    // The glyph morphs to a circle while the row is pressed; the row grows into the detail.
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val motif = SportMotif.fromTypeKey(item.typeKey)
    val shapes = ListItemDefaults.segmentedShapes(index, count)
    // A faint wave along the bottom of a water sport's row (design.md 10).
    val decoration = CardDecorationStrategy.forActivityRow(motif, LocalSurfArt.current)
    // The type is read once, by its name: by the glyph, or by the headline of an unnamed activity.
    val typeLabel = activityTypeLabel(item.typeKey)
    SegmentedListItem(
        onClick = onClick,
        shapes = shapes,
        modifier = modifier
            .fillMaxWidth()
            .saltboardSharedContainer(activityContainerKey(item.activityId))
            .cardDecoration(
                decoration,
                shapes.shape,
                MaterialTheme.colorScheme.surfaceContainer,
                contentBottomPadding = 0.dp,
            ),
        interactionSource = interactions,
        leadingContent = {
            ActivityGlyph(
                group,
                pressed = pressed,
                contentDescription = typeLabel.takeIf { item.activityName != null },
                motif = motif,
                icon = activityTypeIcon(item.typeKey),
            )
        },
        supportingContent = {
            val time = item.startLocalDateTime?.let { Format.dateTime(it, is24Hour) }
            val facts =
                listOfNotNull(
                    item.duration?.takeIf {
                        it > 0
                    }?.let(Format::clock),
                    rowDistance(item, units),
                )
            if (time != null || facts.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    time?.let { Text(it) }
                    if (facts.isNotEmpty()) {
                        Text(
                            facts.joinToString(" · "),
                            style = LocalTextStyle.current.tabularNumbers(),
                        )
                    }
                }
            }
        },
        trailingContent = keyMetric(item, units)?.let { metric ->
            @Composable {
                // TalkBack reads "/500 m" as a slash and letters: a pace per meters is spoken in
                // words. The visible text is cleared from the semantics, so the row's merged node
                // holds only the spoken form, whichever of the two a screen reader picks (#268).
                val spoken = metersPace(item)?.let {
                    spokenPacePerMeters(paceClock(it.seconds), it.meters)
                }
                Text(
                    metric,
                    modifier = spoken?.let {
                        Modifier.clearAndSetSemantics { contentDescription = it }
                    } ?: Modifier,
                    style = MaterialTheme.typography.labelLarge.tabularNumbers(),
                    maxLines = 1,
                )
            }
        },
    ) {
        Text(
            item.activityName ?: typeLabel,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Centered state view inside a scrollable container, so pull-to-refresh still works. */
@Composable
private fun ScrollableState(content: @Composable () -> Unit) {
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Box(Modifier.fillParentMaxSize(), contentAlignment = Alignment.Center) { content() }
        }
    }
}
