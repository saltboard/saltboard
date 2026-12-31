// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import android.content.ActivityNotFoundException
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.saltboard.R
import io.github.saltboard.core.coroutines.suspendRunCatching
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.art.LocalSurfArt
import io.github.saltboard.core.ui.art.ScenePlace
import io.github.saltboard.core.ui.art.choosablePlaces
import io.github.saltboard.core.ui.components.SaltboardContainedLoadingIndicator
import io.github.saltboard.core.ui.components.saltboardIconButtonShapes
import io.github.saltboard.core.ui.haptics.SaltboardHaptic
import io.github.saltboard.core.ui.haptics.opening
import io.github.saltboard.core.ui.haptics.perform
import io.github.saltboard.core.ui.listText
import io.github.saltboard.core.ui.session.SessionMetricKind
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.di.saltboardViewModel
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
            it.outings,
            unitSystem = it.preferences.unitSystem,
            surfMode = it.preferences.surfMode,
            saveSurfMode = it.preferences::setSurfMode,
            showBrand = it.preferences.shareShowBrand,
            saveShowBrand = it.preferences::setShareShowBrand,
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val place = rememberSharePlace(activityId)
    val actions = remember(viewModel, place) {
        ShareActions(
            onOptions = viewModel::update,
            onSwapMetric = viewModel::swapMetric,
            onPlace = { place.value = it },
            onSurfMode = viewModel::setSurfMode,
            onShowBrand = viewModel::setShowBrand,
            onExport = viewModel::export,
            onExportHandled = viewModel::exportHandled,
            sessions = ShareSessionActions(
                onJoin = viewModel::join,
                onUndo = viewModel::undo,
                onAdd = viewModel::addSession,
                onSeparate = viewModel::separate,
                onRetry = viewModel::retryParts,
            ),
        )
    }
    ShareScreenContent(state, actions, onClose, place.value)
}

/** What the user can do on the Share screen. */
class ShareActions(
    val onOptions: ((ShareOptions) -> ShareOptions) -> Unit = {},
    /** Puts the next metric into a slot of the text panel. */
    val onSwapMetric: (Int) -> Unit = {},
    /** Chooses the place of the scene, null for the automatic one. */
    val onPlace: (ScenePlace?) -> Unit = {},
    val onSurfMode: (Boolean) -> Unit = {},
    val onShowBrand: (Boolean) -> Unit = {},
    /** Hands the drawn image over. */
    val onExport: (Bitmap, ShareTarget) -> Unit = { _, _ -> },
    /** The result of the export has been reported. */
    val onExportHandled: () -> Unit = {},
    val sessions: ShareSessionActions = ShareSessionActions(),
)

/**
 * The place chosen for the image of [activityId], null for the automatic one. It outlives a
 * rotation and the end of the process, but it is never remembered with the options: the next
 * activity is somewhere else.
 */
@Composable
internal fun rememberSharePlace(activityId: Long): MutableState<ScenePlace?> =
    rememberSaveable(activityId) { mutableStateOf(null) }

/**
 * The share screen from [state], without a ViewModel (previews and Compose tests): a live preview
 * of the image, format, style, map and privacy choices, and "Save image" / "Share…". The image is
 * rendered on the phone from the same composable as the preview and handed to the Android share
 * sheet as a file ([ShareActions.onExport]); nothing is uploaded. The only network use is the map
 * snapshot from the tile host the app already uses. "Surf art" comes from [LocalSurfArt]. [place]
 * is the one chosen for the scene, null for the automatic one.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareScreenContent(
    state: ShareUiState,
    actions: ShareActions,
    onClose: () -> Unit,
    place: ScenePlace? = null,
) {
    val snackbar = remember { SnackbarHostState() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.share_title)) },
                navigationIcon = {
                    IconButton(onClick = opening(onClose), shapes = saltboardIconButtonShapes()) {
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
                content != null -> ShareBody(content, state, actions, place, snackbar)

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

/** The page of a loaded activity: the image, its options and the buttons that hand it over. */
@Composable
private fun ShareBody(
    content: ShareContent,
    state: ShareUiState,
    actions: ShareActions,
    place: ScenePlace?,
    snackbar: SnackbarHostState,
) {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val options = state.options
    val tracks = remember(content, options.hideEnds) { shownTracks(content, options.hideEnds) }
    val card = shareCardModel(
        content,
        state,
        tracks,
        darkTheme = MaterialTheme.colorScheme.surface.luminance() < 0.5f,
        surfArt = LocalSurfArt.current,
        place = place,
    )
    // As the card of each format is laid out: the snapshot is taken at that height.
    val mapHeights = remember { mutableStateMapOf<ShareFormat, Int>() }
    val map = rememberShareMap(card, mapHeights[options.format])

    val places = choosablePlaces(card.scene, content.sceneSetting)
    val layer = rememberGraphicsLayer()
    val summary = shareSummary(content, options.showName)
    val chooserTitle = stringResource(R.string.share_chooser_title)
    val failedText = stringResource(R.string.share_failed)
    ExportReport(state.export, snackbar, actions.onExportHandled)

    // The image is drawn from the preview's layer, then handed over; a tap while the image is
    // drawn or written is ignored.
    var rendering by remember { mutableStateOf(false) }
    fun export(target: ShareTarget) {
        if (rendering || state.export == ShareExport.Running) return
        rendering = true
        scope.launch {
            val bitmap = layer.toShareBitmap(options.format)
            rendering = false
            if (bitmap == null) {
                snackbar.showSnackbar(failedText)
            } else {
                actions.onExport(bitmap, target)
            }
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
            val sessionsAbove = shareSessionsAbovePreview(maxHeight.value, fontScale)
            Column(Modifier.fillMaxSize()) {
                if (sessionsAbove) {
                    SessionsBand(
                        state.sessions,
                        parts = content.parts.size,
                        actions = actions.sessions,
                        modifier = Modifier.padding(horizontal = SaltboardSpacing.gutter),
                    )
                }
                PreviewStage(
                    model = card.withMap(map),
                    layer = layer,
                    summary = summary,
                    height = heights.at(collapse.value).dp,
                    collapsed = collapse.value > 0.5f,
                    onExpand = { scope.launch { collapse.expand(expandSpec) } },
                    modifier = Modifier.padding(horizontal = SaltboardSpacing.gutter),
                    formatLabels = formatLabels,
                    onMapHeight = { format, height -> mapHeights[format] = height },
                    onSwapMetric = { slot ->
                        // Without a metric to spare the tap changes nothing.
                        if (content.metrics.size > state.metricOrder.size) {
                            haptics.perform(SaltboardHaptic.Choice)
                        }
                        actions.onSwapMetric(slot)
                    },
                    onFormat = { format -> actions.onOptions { it.copy(format = format) } },
                )
                ShareOptionsList(
                    content = content,
                    state = state,
                    mapFailed = map.failed,
                    formatLabels = formatLabels,
                    sceneChanges = showSurfModeSwitch(card.scene, content.sceneSetting, place),
                    places = places,
                    // A part that loads later can bring snow, and with it fewer places.
                    place = place?.takeIf { it in places },
                    showSessionsBand = !sessionsAbove,
                    actions = actions,
                    modifier = Modifier.weight(1f).nestedScroll(collapse.connection),
                )
            }
        }
        // Pinned bottom bar.
        Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
            ExportButtons(
                // Never an image with a part silently left out.
                enabled = !state.sessions.waiting,
                onSave = { export(ShareTarget.Pictures) },
                onShare = { export(ShareTarget.Sheet(summary, chooserTitle)) },
                modifier = Modifier.navigationBarsPadding().padding(SaltboardSpacing.m),
            )
        }
    }
}

/** Reports the result of an export once ([onHandled]): on [snackbar], or by the share sheet. */
@Composable
private fun ExportReport(export: ShareExport, snackbar: SnackbarHostState, onHandled: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val savedText = stringResource(R.string.share_saved)
    val failedText = stringResource(R.string.share_failed)
    val handled by rememberUpdatedState(onHandled)
    LaunchedEffect(export) {
        val text = when (export) {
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
        handled()
        // Outside this effect, which the state change above restarts.
        text?.let { scope.launch { snackbar.showSnackbar(it) } }
    }
}

/**
 * The preview's layer as a software copy at the exact size of [format], as a layer can be a
 * hardware bitmap and off by a pixel after rounding; null when it cannot be drawn.
 */
private suspend fun GraphicsLayer.toShareBitmap(format: ShareFormat): Bitmap? = suspendRunCatching {
    val image = toImageBitmap().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
    if (image.width == format.widthPx && image.height == format.heightPx) {
        image
    } else {
        Bitmap.createScaledBitmap(image, format.widthPx, format.heightPx, true)
    }
}.getOrNull()

/**
 * "Running, 8.04 km, 1:07:33, Sunday 22 November": alt text for apps that use the ClipData label.
 * The activity's name is in it only when the image shows it ([shareTitle]).
 */
@Composable
internal fun shareSummary(content: ShareContent, showName: Boolean): String {
    val date = content.date?.format(
        DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(Format.locale()),
    )
    val hero = content.hero?.let { valueText(it) }
    val duration = content.metrics.firstOrNull { it.kind == SessionMetricKind.Duration }?.number
        ?.takeIf { content.hero?.kind != SessionMetricKind.Duration }
    return listText(listOfNotNull(shareTitle(content, showName), hero, duration, date))
}

/** An aspect ratio, `9:16`, in the locale's digits (`٩:١٦`). */
private fun ratio(width: Int, height: Int): String =
    Format.digits(width.toLong()) + ":" + Format.digits(height.toLong())
