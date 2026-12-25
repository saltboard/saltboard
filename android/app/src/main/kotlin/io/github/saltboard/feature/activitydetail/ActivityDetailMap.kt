// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import io.github.saltboard.R
import io.github.saltboard.core.ui.components.saltboardIconButtonShapes
import io.github.saltboard.core.ui.haptics.opening
import io.github.saltboard.core.ui.map.TrackMap
import io.github.saltboard.core.ui.map.TrackMapCard
import io.github.saltboard.core.ui.map.TrackMapDefaults
import io.github.saltboard.core.ui.map.TrackRun
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import kotlin.coroutines.cancellation.CancellationException

/**
 * The track among the cards, with the entry of [scope] shown on it; while the details load, or after
 * they failed ([DetailsLayout], [failure]), the same place without it, so nothing moves when it comes.
 */
@Composable
internal fun DetailMap(
    ui: ActivityDetailUi,
    look: DetailMapLook,
    scopes: ScopeSet?,
    scope: RunScope?,
    failure: DetailsNotice?,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val noun = scopes?.noun ?: ScopeNoun.Wave
    // "Map of the whole walk", or the selected entry's; one without GPS says so, as the map draws no
    // route for it (#274).
    val label = when {
        ui.hasTrack -> scope?.let { stringResource(noun.mapLabel(it), it.number) }
            ?: stringResource(ui.whole.mapOf)

        // One TalkBack node for the loading map; the hint card says why one did not load.
        failure == null -> stringResource(R.string.act_loading_map)

        else -> null
    }
    val map = @Composable { size: Modifier ->
        TrackMap(
            track = ui.track,
            lineColor = look.color,
            modifier = size,
            runs = look.runs,
            selectedRun = scope?.number,
            accentColor = SaltboardTheme.colors.longest,
            transitColor = look.transitColor,
            runsAreLaps = look.runsAreLaps,
        )
    }
    TrackMapCard(
        label = label,
        modifier = modifier,
        onOpen = onOpen.takeIf { ui.hasTrack },
        placeholder = failure?.reason?.noticeIcon(),
        map = map.takeIf { ui.hasTrack },
    )
}

/** How the activity's track is drawn, among the cards and in full screen. */
internal class DetailMapLook(
    val color: Color,
    val transitColor: Color,
    val runs: List<TrackRun>,
    val runsAreLaps: Boolean,
)

/**
 * Interactive full-screen route (pan, zoom, rotate). Back or the close button returns to the detail.
 * While the back gesture is dragged the map shrinks to 90% and rounds its corners to `extraLarge`
 * (predictive-back preview for an in-screen overlay).
 */
@Composable
internal fun FullScreenMap(
    ui: ActivityDetailUi,
    look: DetailMapLook,
    selectedRun: Int?,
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
            lineColor = look.color,
            modifier = Modifier.fillMaxSize(),
            interactive = true,
            cameraPadding = TrackMapDefaults.cameraPadding(
                extraTop =
                    statusTop + SaltboardSpacing.xxl,
            ),
            runs = look.runs,
            selectedRun = selectedRun,
            accentColor = SaltboardTheme.colors.longest,
            transitColor = look.transitColor,
            runsAreLaps = look.runsAreLaps,
        )
        FilledTonalIconButton(
            onClick = opening(onClose),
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
