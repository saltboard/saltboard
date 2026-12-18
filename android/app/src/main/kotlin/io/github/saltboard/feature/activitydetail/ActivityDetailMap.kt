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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.ui.components.saltboardIconButtonShapes
import io.github.saltboard.core.ui.map.TrackMap
import io.github.saltboard.core.ui.map.TrackMapDefaults
import io.github.saltboard.core.ui.map.TrackRun
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import kotlin.coroutines.cancellation.CancellationException

/**
 * The map header's surface while the details load, or after they failed ([failure]: its icon,
 * centred below the top bar ([iconTopPadding]); the hint card below says why). Decorative: the
 * window above it carries the TalkBack label.
 */
@Composable
internal fun MapPlaceholder(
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
 * Interactive full-screen route (pan, zoom, rotate). Back or the close button returns to the detail.
 * While the back gesture is dragged the map shrinks to 90% and rounds its corners to `extraLarge`
 * (predictive-back preview for an in-screen overlay).
 */
@Composable
internal fun FullScreenMap(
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
