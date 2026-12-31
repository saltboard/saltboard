// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.art.SceneBox
import io.github.saltboard.core.ui.art.SceneCover
import io.github.saltboard.core.ui.art.SportArtBackdrop
import io.github.saltboard.core.ui.art.sportCore
import io.github.saltboard.core.ui.art.sportSceneParts
import io.github.saltboard.core.ui.theme.SaltboardTheme

/*
 * The share image (docs/ux-activity-extras.md 3.2), laid out in image pixels: the content runs with
 * a density of 1, so 1 dp = 1 sp = 1 px of the 1080 px wide PNG on every phone. The same composable
 * is the live preview (scaled down by the screen) and the rendered file.
 */

/** Test tags of the text panel and the attribution pill (the share-image previews measure them). */
const val SHARE_PANEL_TAG = "share-panel"
const val SHARE_PILL_TAG = "share-pill"

/**
 * The whole image at its pixel size; [onSwapMetric] (preview only) swaps a secondary metric on tap.
 * [onMapHeight] reports how high (px) the map or route card is laid out, for the snapshot
 * [ShareCardModel.mapImage] to be taken at that height.
 */
@Composable
fun ShareCard(
    model: ShareCardModel,
    modifier: Modifier = Modifier,
    onSwapMetric: ((Int) -> Unit)? = null,
    onMapHeight: (Int) -> Unit = {},
) {
    CompositionLocalProvider(LocalDensity provides Density(1f, 1f)) {
        val f = model.format
        // Where the panel and the pill are (px, in the image), measured by the layout and read
        // while drawing: the scene keeps clear of them (shareScenePlacement).
        var cardCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
        var panelBox by remember { mutableStateOf<SceneBox?>(null) }
        var pillBox by remember { mutableStateOf<SceneBox?>(null) }
        fun boxOf(c: LayoutCoordinates) =
            cardCoords?.localBoundingBoxOf(c)?.run { SceneBox(left, top, right, bottom) }
        Box(
            modifier
                .size(f.widthPx.dp, f.heightPx.dp)
                // The scene is wider than the image; clip it so the preview shows exactly what
                // the exported PNG holds (no palm beside the card).
                .clipToBounds()
                .onGloballyPositioned { cardCoords = it },
        ) {
            val mapShown = model.mapShown
            CardBackdrop(model) {
                panelBox?.let { panel -> pillBox?.let { pill -> ShareCovers(panel, pill) } }
            }
            val parts = model.content.parts.size
            CardColumn(
                gapPx = f.frame.gapPx,
                topHeight = { room -> shareTopHeight(f, mapShown, parts, room) },
                Modifier
                    .fillMaxSize()
                    .padding(
                        start = f.frame.sidePx.dp,
                        end = f.frame.sidePx.dp,
                        top = (f.safeTopPx + f.frame.topPx).dp,
                        bottom = f.safeBottomPx.dp,
                    ),
            ) {
                val map = Modifier.onSizeChanged { onMapHeight(it.height) }
                when {
                    !mapShown -> Spacer(Modifier)

                    model.mapMode == ShareMapMode.Map && model.mapImage != null ->
                        MapCard(model, map)

                    else -> RouteOnly(model, map)
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .testTag(SHARE_PANEL_TAG)
                        .onGloballyPositioned { panelBox = boxOf(it) },
                ) { TextPanel(model, panelSize(model), onSwapMetric) }
                Box(
                    Modifier
                        .testTag(SHARE_PILL_TAG)
                        .onGloballyPositioned { pillBox = boxOf(it) },
                ) { AttributionPill(model) }
            }
        }
    }
}

/**
 * The map card or empty slot, the text panel and the pill, one below the other with [gapPx] between
 * them. The panel and the pill take the height they need: where their text is taller (Arabic
 * letters, a title on two lines) the first one gives way, never the attribution. [topHeight] is its
 * height for the room left.
 */
@Composable
private fun CardColumn(
    gapPx: Int,
    topHeight: (room: Int) -> Int,
    modifier: Modifier,
    content: @Composable () -> Unit,
) = Layout(content, modifier) { measurables, constraints ->
    val width = constraints.maxWidth
    val texts = measurables.drop(1).map { it.measure(Constraints(maxWidth = width)) }
    val room = constraints.maxHeight - texts.sumOf { it.height + gapPx }
    val top = measurables.first().measure(Constraints.fixed(width, topHeight(room)))
    layout(width, constraints.maxHeight) {
        var y = 0
        for (placeable in listOf(top) + texts) {
            placeable.placeRelative(0, y)
            y += placeable.height + gapPx
        }
    }
}

/**
 * What lies behind the panel and the pill: the sport's own scene, or the generic surf backdrop.
 * Both keep their light details out from under the text ([covers], null until the first layout).
 */
@Composable
private fun CardBackdrop(model: ShareCardModel, covers: () -> ShareCovers?) {
    val mapShown = model.mapShown
    val scene = model.scene
    if (scene == null) {
        ShareBackdrop(
            model.palette,
            horizon = shareHorizon(model.format, mapShown),
            covers = covers,
            clouds = shareSkyClouds(model.format, mapShown),
            modifier = Modifier.fillMaxSize(),
        )
        return
    }
    val setting = model.sceneSetting
    val light = model.palette.light
    val currentCovers by rememberUpdatedState(covers)
    val placement by remember(scene, setting, light, model.format, mapShown) {
        val core = sportCore(scene, setting)
        val parts = sportSceneParts(scene, setting, light)
        derivedStateOf {
            currentCovers()?.let {
                shareScenePlacement(model.format, mapShown, core, parts, it)
            }
        }
    }
    val panelShape = sharePanelShape()
    val pillShape = SaltboardTheme.corners.capsule
    SportArtBackdrop(
        motif = scene,
        light = light,
        placement = { placement },
        covers = {
            covers()?.let {
                listOf(SceneCover(it.panel, panelShape), SceneCover(it.pill, pillShape))
            }.orEmpty()
        },
        skyBehind = mapShown,
        modifier = Modifier.fillMaxSize(),
        clouds = if (mapShown) shareSkyClouds(model.format, mapShown = true) else emptyList(),
        setting = setting,
    )
}

/**
 * The text panel's size: the story of joined sessions has room for a larger one without a map, as
 * long as the parts fit one row; a second row would leave no room for the scene.
 */
private fun panelSize(model: ShareCardModel): SharePanelSize = when {
    model.format == ShareFormat.Post -> SharePanelSize.Compact
    !model.mapShown && model.content.parts.size in 1..SHARE_PARTS_PER_ROW -> SharePanelSize.Large
    else -> SharePanelSize.Regular
}
