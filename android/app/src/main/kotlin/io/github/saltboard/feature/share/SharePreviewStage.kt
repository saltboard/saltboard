// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.ui.components.SaltboardHorizontalPager
import io.github.saltboard.core.ui.theme.SaltboardCorners
import io.github.saltboard.core.ui.theme.SaltboardSpacing

/**
 * The preview stage: the full-size image composed off-screen size and scaled to fit, recorded into
 * [layer] so the exported PNG is exactly what is shown. The formats are the pages of a
 * [SaltboardHorizontalPager]: a swipe springs to the other format and calls [onFormat] once it
 * settles; choosing a format elsewhere springs the pager there. Only the page of the chosen format
 * records into [layer]. The page dots below announce the format ([formatLabels], one per
 * [ShareFormat]) to TalkBack when it changes. Each page has the map of its own format ([maps]).
 * With a map the other page is laid out before a swipe, too: [onMapHeight] reports each format's
 * map height ([ShareCard]), at which its map is taken.
 */
@Composable
internal fun PreviewStage(
    model: ShareCardModel,
    maps: Map<ShareFormat, ShareMap>,
    layer: androidx.compose.ui.graphics.layer.GraphicsLayer,
    summary: String,
    height: Dp,
    collapsed: Boolean,
    onExpand: () -> Unit,
    formatLabels: List<String>,
    onSwapMetric: (Int) -> Unit,
    onMapHeight: (ShareFormat, Int) -> Unit,
    onFormat: (ShareFormat) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val f = model.format
    val expandLabel = stringResource(R.string.share_preview_expand)
    val formats = ShareFormat.entries
    val pagerState = rememberPagerState(initialPage = formats.indexOf(f)) { formats.size }
    val currentOnFormat by rememberUpdatedState(onFormat)
    val currentFormat by rememberUpdatedState(f)
    // Swipe -> format; a format chosen in the options -> page is the pager's part.
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            if (formats[page] != currentFormat) currentOnFormat(formats[page])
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
                page = formats.indexOf(f),
                beyond = if (model.mapWanted) 1 else 0,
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
                        ShareCard(
                            model.inFormat(format, maps.getValue(format)),
                            onSwapMetric = onSwapMetric,
                            onMapHeight = { onMapHeight(format, it) },
                        )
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
                        .clip(SaltboardCorners.Full)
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
internal class PreviewCollapse(private val density: Density) {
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
internal fun rememberPreviewCollapse(heights: SharePreviewHeights): PreviewCollapse {
    val density = LocalDensity.current
    val state = remember(density) { PreviewCollapse(density) }
    SideEffect {
        state.heights = heights
        state.value = state.value.coerceIn(0f, heights.range)
    }
    return state
}
