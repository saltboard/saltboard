// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import android.content.ActivityNotFoundException
import android.graphics.Bitmap
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.saltboard.R
import io.github.saltboard.core.coroutines.suspendRunCatching
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.art.LocalSurfArt
import io.github.saltboard.core.ui.art.SceneSetting
import io.github.saltboard.core.ui.art.SurferFilledIcon
import io.github.saltboard.core.ui.art.SurferOutlinedIcon
import io.github.saltboard.core.ui.art.effectiveSceneSetting
import io.github.saltboard.core.ui.components.SaltboardContainedLoadingIndicator
import io.github.saltboard.core.ui.components.SaltboardHorizontalPager
import io.github.saltboard.core.ui.components.rememberPagerMotion
import io.github.saltboard.core.ui.components.saltboardButtonShapes
import io.github.saltboard.core.ui.components.saltboardConnectedButtonShapes
import io.github.saltboard.core.ui.components.saltboardIconButtonShapes
import io.github.saltboard.core.ui.components.springToPage
import io.github.saltboard.core.ui.map.LocalMapEngine
import io.github.saltboard.core.ui.map.MapEngine
import io.github.saltboard.core.ui.saltboardViewModel
import io.github.saltboard.core.ui.theme.SaltboardCorners
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.launch

/**
 * SHARE ACTIVITY (docs/ux-activity-extras.md 3): wires [ShareViewModel] to the stateless
 * [ShareScreenContent].
 */
@Composable
fun ShareScreen(activityId: Long, onClose: () -> Unit) {
    val viewModel = saltboardViewModel(key = "share-$activityId") {
        // Same FIT cache as the activity detail.
        ShareViewModel(
            activityId,
            it.repository,
            it.activityRuns,
            it.shareOptions,
            it.shareExporter,
            unitSystem = it.preferences.unitSystem,
            surfMode = it.preferences.surfMode,
            saveSurfMode = it.preferences::setSurfMode,
            showBrand = it.preferences.shareShowBrand,
            saveShowBrand = it.preferences::setShareShowBrand,
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    ShareScreenContent(
        state = state,
        onClose = onClose,
        onOptions = viewModel::update,
        onSwapMetric = viewModel::swapMetric,
        onSurfMode = viewModel::setSurfMode,
        onShowBrand = viewModel::setShowBrand,
        onExport = viewModel::export,
        onExportHandled = viewModel::exportHandled,
    )
}

/**
 * The share screen from [state], without a ViewModel (previews and Compose tests): a live preview
 * of the image, format, style, map and privacy choices, and "Save image" / "Share…". The image is
 * rendered on the phone from the same composable as the preview and handed to the Android share
 * sheet as a file ([onExport]); nothing is uploaded. The only network use is the map snapshot from
 * the tile host the app already uses. "Surf art" comes from [LocalSurfArt].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareScreenContent(
    state: ShareUiState,
    onClose: () -> Unit,
    onOptions: ((ShareOptions) -> ShareOptions) -> Unit,
    onSwapMetric: (Int) -> Unit,
    onSurfMode: (Boolean) -> Unit,
    onShowBrand: (Boolean) -> Unit,
    onExport: (Bitmap, ShareTarget) -> Unit,
    onExportHandled: () -> Unit,
) {
    val surfArt = LocalSurfArt.current
    val snackbar = remember { SnackbarHostState() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.share_title)) },
                navigationIcon = {
                    IconButton(onClick = onClose, shapes = saltboardIconButtonShapes()) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = stringResource(R.string.share_close),
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val content = state.content
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                content != null -> ShareBody(
                    content = content,
                    state = state,
                    surfArt = surfArt,
                    surfMode = state.surfMode,
                    onSurfMode = onSurfMode,
                    showBrand = state.showBrand,
                    onShowBrand = onShowBrand,
                    snackbar = snackbar,
                    onOptions = onOptions,
                    onSwapMetric = onSwapMetric,
                    onExport = onExport,
                    onExportHandled = onExportHandled,
                )

                state.failed -> Text(
                    stringResource(R.string.share_failed_to_load),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.align(Alignment.Center).padding(SaltboardSpacing.l),
                )

                else -> SaltboardContainedLoadingIndicator(Modifier.align(Alignment.Center))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShareBody(
    content: ShareContent,
    state: ShareUiState,
    surfArt: Boolean,
    surfMode: Boolean,
    onSurfMode: (Boolean) -> Unit,
    showBrand: Boolean,
    onShowBrand: (Boolean) -> Unit,
    snackbar: SnackbarHostState,
    onOptions: ((ShareOptions) -> ShareOptions) -> Unit,
    onSwapMetric: (Int) -> Unit,
    onExport: (Bitmap, ShareTarget) -> Unit,
    onExportHandled: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val options = state.options
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val style = options.style.resolve(dark)
    val palette = SharePalette.of(style)
    val route =
        remember(content.track, options.hideEnds) { trimTrack(content.track, options.hideEnds) }
    val markers =
        remember(content, options.hideEnds) {
            markersOutsideTrim(content.runStarts, content.track, options.hideEnds)
        }

    // Map snapshot: the same tile host as the in-app map; offline -> "Route only" with a note.
    var mapImage by remember { mutableStateOf<ShareMapImage?>(null) }
    var mapFailed by remember { mutableStateOf(false) }
    val story = options.format == ShareFormat.Story
    val mapWidth = options.format.widthPx - 2 * (if (story) 66 else 48)
    val mapHeight = if (story) 500 else 520
    val mapEngine = LocalMapEngine.current
    val standInArgb = MaterialTheme.colorScheme.surfaceContainerHigh.toArgb()
    LaunchedEffect(options.mapMode, route, palette.darkMap, options.format) {
        mapImage = null
        mapFailed = false
        if (options.mapMode == ShareMapMode.Map && route.size >= 2) {
            val image = when (mapEngine) {
                MapEngine.MapLibre ->
                    snapshotMap(context, route, mapWidth, mapHeight, palette.darkMap)

                MapEngine.StandIn -> standInMapImage(route, mapWidth, mapHeight, standInArgb)
            }
            if (image == null) mapFailed = true
            mapImage = image
        }
    }

    val secondary = state.metricOrder.mapNotNull { content.metrics.getOrNull(it) }
    val model = ShareCardModel(
        content = content,
        format = options.format,
        palette = palette,
        mapMode = if (mapFailed &&
            options.mapMode == ShareMapMode.Map
        ) {
            ShareMapMode.RouteOnly
        } else {
            options.mapMode
        },
        route = route,
        runMarkers = markers,
        mapImage = mapImage,
        showPlace = options.showPlace,
        secondary = secondary,
        showSweat = surfArt,
        scene = shareScene(content.typeKey, surfArt),
        sceneTint = shareSceneTint(options.style, dark),
        sceneSetting = effectiveSceneSetting(content.sceneSetting, surfMode),
        showBrand = showBrand,
    )
    val layer = rememberGraphicsLayer()
    val summary = shareSummary(content)
    val chooserTitle = stringResource(R.string.share_chooser_title)
    val savedText = stringResource(R.string.share_saved)
    val failedText = stringResource(R.string.share_failed)

    suspend fun render(): Bitmap? = suspendRunCatching {
        val image = layer.toImageBitmap().asAndroidBitmap()
        val f = options.format
        // Software copy at the exact pixel size (layers can be hardware bitmaps and off by a pixel after rounding).
        val soft = image.copy(Bitmap.Config.ARGB_8888, false)
        if (soft.width == f.widthPx &&
            soft.height == f.heightPx
        ) {
            soft
        } else {
            Bitmap.createScaledBitmap(soft, f.widthPx, f.heightPx, true)
        }
    }.getOrNull()

    // The export's result, reported once: a snackbar or the share sheet.
    val exportHandled by rememberUpdatedState(onExportHandled)
    LaunchedEffect(state.export) {
        val text = when (val export = state.export) {
            ShareExport.Saved -> savedText

            ShareExport.Failed -> failedText

            is ShareExport.Ready -> try {
                context.startActivity(export.chooser)
                null
            } catch (e: ActivityNotFoundException) {
                failedText
            }

            ShareExport.Idle, ShareExport.Running -> return@LaunchedEffect
        }
        exportHandled()
        // Outside this effect, which the state change above restarts.
        text?.let { scope.launch { snackbar.showSnackbar(it) } }
    }

    // The image is drawn from the preview's layer, then handed over; a tap while the image is
    // drawn or written is ignored.
    var rendering by remember { mutableStateOf(false) }
    fun export(target: ShareTarget) {
        if (rendering || state.export == ShareExport.Running) return
        rendering = true
        scope.launch {
            val bitmap = render()
            rendering = false
            if (bitmap == null) snackbar.showSnackbar(failedText) else onExport(bitmap, target)
        }
    }

    val formatLabels = listOf(
        stringResource(R.string.share_format_story, ratio(9, 16)),
        stringResource(R.string.share_format_post, ratio(4, 5)),
    )

    Column(Modifier.fillMaxSize()) {
        // The preview stays visible while the options scroll (3.1): full size at rest, it
        // shrinks as the options scroll up, then stays pinned; scrolling back to the top or a
        // tap on the small preview expands it.
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val fontScale = LocalDensity.current.fontScale
            val heights = remember(maxHeight, fontScale) {
                sharePreviewHeights(maxHeight.value, fontScale)
            }
            val collapse = rememberPreviewCollapse(heights)
            val expandSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
            Column(Modifier.fillMaxSize()) {
                PreviewStage(
                    model = model,
                    layer = layer,
                    summary = summary,
                    height = heights.at(collapse.value).dp,
                    collapsed = collapse.value > 0.5f,
                    onExpand = { scope.launch { collapse.expand(expandSpec) } },
                    modifier = Modifier.padding(horizontal = SaltboardSpacing.gutter),
                    formatLabels = formatLabels,
                    onSwapMetric = onSwapMetric,
                    onFormat = { format -> onOptions { it.copy(format = format) } },
                )
                Column(
                    Modifier
                        .weight(1f)
                        .nestedScroll(collapse.connection)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = SaltboardSpacing.gutter)
                        .padding(top = SaltboardSpacing.s),
                    verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
                ) {
                    ConnectedChoice(
                        labels = formatLabels,
                        selected = ShareFormat.entries.indexOf(options.format),
                        onSelect = { i -> onOptions { it.copy(format = ShareFormat.entries[i]) } },
                    )
                    SectionLabel(stringResource(R.string.share_style))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs)) {
                        ShareStyle.entries.forEach { s ->
                            FilterChip(
                                selected = options.style == s,
                                onClick = { onOptions { it.copy(style = s) } },
                                label = { Text(styleLabel(s)) },
                            )
                        }
                    }
                    // The Garmin line always stays (attribution rule); only icon and name go.
                    SwitchRow(
                        title = stringResource(R.string.share_show_brand),
                        subtitle = stringResource(R.string.share_show_brand_hint),
                        checked = showBrand,
                        onChange = onShowBrand,
                    )
                    // Local scenes (docs/ux-art.md §4): only for a non-surf scene.
                    if (showSurfModeSwitch(model.scene, content.sceneSetting)) {
                        SwitchRow(
                            title = stringResource(R.string.surf_mode),
                            subtitle = if (surfMode) {
                                stringResource(R.string.share_surf_mode_hint_on)
                            } else {
                                stringResource(
                                    R.string.share_surf_mode_hint_off,
                                    stringResource(sceneSettingLabel(content.sceneSetting)),
                                )
                            },
                            checked = surfMode,
                            onChange = onSurfMode,
                            icon = if (surfMode) SurferFilledIcon else SurferOutlinedIcon,
                        )
                    }
                    if (content.hasTrack) {
                        SectionLabel(stringResource(R.string.share_map))
                        ConnectedChoice(
                            labels = listOf(
                                stringResource(R.string.share_map_map),
                                stringResource(R.string.share_map_route),
                                stringResource(R.string.share_map_none),
                            ),
                            selected = ShareMapMode.entries.indexOf(options.mapMode),
                            onSelect = { i ->
                                onOptions { it.copy(mapMode = ShareMapMode.entries[i]) }
                            },
                        )
                        if (mapFailed && options.mapMode == ShareMapMode.Map) {
                            Text(
                                stringResource(R.string.share_map_offline),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        SwitchRow(
                            title = stringResource(R.string.share_hide_ends),
                            subtitle = stringResource(
                                R.string.share_hide_ends_hint,
                                Format.integer(200),
                            ),
                            checked = options.hideEnds,
                            onChange = { v -> onOptions { it.copy(hideEnds = v) } },
                        )
                    }
                    content.place?.let { place ->
                        SwitchRow(
                            title = stringResource(R.string.share_show_place),
                            subtitle = stringResource(R.string.share_show_place_hint, place),
                            checked = options.showPlace,
                            onChange = { v -> onOptions { it.copy(showPlace = v) } },
                        )
                    }
                    Text(
                        stringResource(R.string.share_privacy_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = SaltboardSpacing.m),
                    )
                }
            }
        }
        // Pinned bottom bar.
        Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
            Row(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(SaltboardSpacing.m),
                horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
            ) {
                OutlinedButton(
                    onClick = { export(ShareTarget.Pictures) },
                    shapes = saltboardButtonShapes(),
                    modifier = Modifier.weight(1f),
                ) { Text(stringResource(R.string.share_save)) }
                Button(
                    onClick = { export(ShareTarget.Sheet(summary, chooserTitle)) },
                    shapes = saltboardButtonShapes(),
                    modifier = Modifier.weight(1.4f),
                ) { Text(stringResource(R.string.share_share)) }
            }
        }
    }
}

/**
 * The preview stage: the full-size image composed off-screen size and scaled to fit, recorded into [layer] so the
 * exported PNG is exactly what is shown. The formats are the pages of a
 * [SaltboardHorizontalPager]: a swipe springs to the other format and calls [onFormat] once it
 * settles; choosing a format elsewhere springs the pager there. Only the page of the chosen format
 * records into [layer]. The page dots below announce the format ([formatLabels], one per
 * [ShareFormat]) to TalkBack when it changes.
 */
@Composable
private fun PreviewStage(
    model: ShareCardModel,
    layer: androidx.compose.ui.graphics.layer.GraphicsLayer,
    summary: String,
    height: Dp,
    collapsed: Boolean,
    onExpand: () -> Unit,
    formatLabels: List<String>,
    onSwapMetric: (Int) -> Unit,
    onFormat: (ShareFormat) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val f = model.format
    val expandLabel = stringResource(R.string.share_preview_expand)
    val formats = ShareFormat.entries
    val pagerState = rememberPagerState(initialPage = formats.indexOf(f)) { formats.size }
    val pagerMotion = rememberPagerMotion()
    val currentOnFormat by rememberUpdatedState(onFormat)
    val currentFormat by rememberUpdatedState(f)
    // Swipe -> format.
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            if (formats[page] != currentFormat) currentOnFormat(formats[page])
        }
    }
    // Format chosen in the options -> page, on the same spring as a swipe.
    LaunchedEffect(f) {
        val target = formats.indexOf(f)
        if (pagerState.currentPage != target && !pagerState.isScrollInProgress) {
            pagerState.springToPage(target, pagerMotion)
        }
    }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .height(height)
                .clip(MaterialTheme.shapes.extraLarge)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .then(
                    if (collapsed) {
                        Modifier.clickable(onClickLabel = expandLabel, onClick = onExpand)
                    } else {
                        Modifier
                    },
                )
                .semantics { contentDescription = summary },
            contentAlignment = Alignment.Center,
        ) {
            val availableW = with(density) { (maxWidth - 32.dp).toPx() }
            val availableH = with(density) { (maxHeight - 32.dp).toPx() }
            SaltboardHorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                val format = formats[page]
                val chosen = format == f
                val scale = minOf(availableW / format.widthPx, availableH / format.heightPx)
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier
                            .requiredSize(
                                with(density) { format.widthPx.toDp() },
                                with(density) { format.heightPx.toDp() },
                            )
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                            }
                            .drawWithContent {
                                if (chosen) {
                                    layer.record { this@drawWithContent.drawContent() }
                                    drawLayer(layer)
                                } else {
                                    drawContent()
                                }
                            },
                    ) {
                        ShareCard(model.inFormat(format), onSwapMetric = onSwapMetric)
                    }
                }
            }
        }
        val formatLabel = formatLabels[formats.indexOf(f)]
        Row(
            Modifier
                .padding(top = SaltboardSpacing.xs)
                .semantics {
                    contentDescription = formatLabel
                    liveRegion = LiveRegionMode.Polite
                },
            horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
        ) {
            ShareFormat.entries.forEach { entry ->
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(SaltboardCorners.Circle)
                        .background(
                            if (entry ==
                                f
                            ) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            },
                        ),
                )
            }
        }
    }
}

/**
 * Collapse of the pinned preview in dp (0 = full size, up to [SharePreviewHeights.range]). Its
 * [connection] collapses the preview before the options list scrolls up, and expands it once the
 * list is back at its top and the finger keeps pulling down ([SharePreviewHeights.collapseBy]).
 */
@Stable
private class PreviewCollapse(private val density: Density) {
    var heights by mutableStateOf(SharePreviewHeights(0f, 0f))
    var value by mutableFloatStateOf(0f)

    val connection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (available.y >= 0f) return Offset.Zero
            return Offset(0f, apply(available.y))
        }

        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource,
        ): Offset {
            if (available.y <= 0f) return Offset.Zero
            return Offset(0f, apply(available.y))
        }
    }

    /** Applies a scroll of [deltaPx] (negative = content moving up) and returns what it used. */
    private fun apply(deltaPx: Float): Float {
        val before = value
        value = heights.collapseBy(before, deltaPx / density.density)
        return (before - value) * density.density
    }

    /** Back to full size with the M3E [spec]; instant with "Remove animations". */
    suspend fun expand(spec: AnimationSpec<Float>) {
        animate(value, 0f, animationSpec = spec) { v, _ -> value = v }
    }
}

@Composable
private fun rememberPreviewCollapse(heights: SharePreviewHeights): PreviewCollapse {
    val density = LocalDensity.current
    val state = remember(density) { PreviewCollapse(density) }
    SideEffect {
        state.heights = heights
        state.value = state.value.coerceIn(0f, heights.range)
    }
    return state
}

/** M3E connected single-select group (design.md §12). */
@Composable
private fun ConnectedChoice(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val haptics = LocalHapticFeedback.current
    Row(
        Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        labels.forEachIndexed { i, label ->
            val isChecked = i == selected
            ToggleButton(
                checked = isChecked,
                onCheckedChange = {
                    if (!isChecked) {
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onSelect(i)
                    }
                },
                shapes = saltboardConnectedButtonShapes(i, labels.size),
                modifier = Modifier.weight(1f).semantics {
                    role = Role.RadioButton
                    this.selected = isChecked
                },
            ) {
                // Two lines before it ellipsizes (German, Russian; docs/ux-i18n.md 2.1).
                Text(
                    label,
                    style = LocalTextStyle.current.copy(hyphens = Hyphens.Auto),
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(top = SaltboardSpacing.xs),
    )
}

/** A whole-row switch: TalkBack reads title, subtitle and state as one toggle. */
@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    icon: ImageVector? = null,
) {
    val haptics = LocalHapticFeedback.current
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        leadingContent = icon?.let { { Icon(it, contentDescription = null) } },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
        colors = androidx.compose.material3.ListItemDefaults.colors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
        modifier = Modifier
            .clip(MaterialTheme.shapes.large)
            .toggleableRow(checked) {
                haptics.performHapticFeedback(
                    if (!checked) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff,
                )
                onChange(!checked)
            },
    )
}

private fun Modifier.toggleableRow(checked: Boolean, onToggle: () -> Unit): Modifier =
    this.toggleable(value = checked, role = Role.Switch, onValueChange = { onToggle() })

/** Where a scene is set, as a phrase for the Surf mode hint ("snow", "the mountains"). */
private fun sceneSettingLabel(setting: SceneSetting): Int = when (setting) {
    SceneSetting.Tropical -> R.string.scene_setting_tropical
    SceneSetting.Coast -> R.string.scene_setting_coast
    SceneSetting.Countryside -> R.string.scene_setting_countryside
    SceneSetting.Winter -> R.string.scene_setting_winter
    SceneSetting.Mountains -> R.string.scene_setting_mountains
    SceneSetting.Desert -> R.string.scene_setting_desert
}

@Composable
private fun styleLabel(style: ShareStyle): String = stringResource(
    when (style) {
        ShareStyle.Sunset -> R.string.share_style_sunset
        ShareStyle.Night -> R.string.share_style_night
        ShareStyle.Lagoon -> R.string.share_style_lagoon
        ShareStyle.MatchTheme -> R.string.share_style_match
    },
)

/** "Morning run, 8.04 km, 1:07:33, Sunday 22 November": alt text for apps that use the ClipData label. */
@Composable
private fun shareSummary(content: ShareContent): String {
    val date = content.date?.format(
        DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(Format.locale()),
    )
    val hero = content.hero?.let { "${it.number} ${metricUnit(it)}".trim() }
    val duration = content.metrics.firstOrNull { it.kind == ShareMetricKind.Duration }?.number
        ?.takeIf { content.hero?.kind != ShareMetricKind.Duration }
    return listOfNotNull(content.title, hero, duration, date).joinToString(", ")
}

/** An aspect ratio, `9:16`, in the locale's digits (`٩:١٦`). */
private fun ratio(width: Int, height: Int): String =
    Format.digits(width.toLong()) + ":" + Format.digits(height.toLong())
