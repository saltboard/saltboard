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
import androidx.compose.ui.graphics.Color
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
import io.github.saltboard.core.ui.art.SceneLight
import io.github.saltboard.core.ui.art.SceneSetting
import io.github.saltboard.core.ui.art.SportArtBackdrop
import io.github.saltboard.core.ui.art.SportMotif
import io.github.saltboard.core.ui.art.sportCore
import io.github.saltboard.core.ui.art.sportSceneParts
import io.github.saltboard.core.ui.session.SessionMetric
import io.github.saltboard.core.ui.theme.SaltboardTheme

/*
 * The share image (docs/ux-activity-extras.md 3.2), laid out in image pixels: the content runs with a density of 1,
 * so 1 dp = 1 sp = 1 px of the 1080 px wide PNG on every phone. The same composable is the live preview (scaled
 * down by the screen) and the rendered file.
 */

/** Everything the card draws, resolved by the screen. */
class ShareCardModel(
    val content: ShareContent,
    val format: ShareFormat,
    val palette: SharePalette,
    val mapMode: ShareMapMode,
    /**
     * The privacy-trimmed tracks (or the whole ones when "Hide start and end" is off): one for an
     * activity, one per part for joined sessions, empty for a part without GPS.
     */
    val routes: List<List<LatLon>>,
    /** Indexes into [ShareContent.runStarts] that may be drawn (outside the trimmed ends). */
    val runMarkers: List<Int>,
    val mapImage: ShareMapImage?,
    val showPlace: Boolean,
    val secondary: List<SessionMetric>,
    /** The sweat line ("1,085 ml sweat" with the coconut icon), shown with "Surf art" on. */
    val showSweat: Boolean,
    /** The sport scene of the backdrop ([shareScene]); null draws the generic surf backdrop. */
    val scene: SportMotif? = null,
    /** How [scene] is painted for the chosen style. */
    val sceneTint: ShareSceneTint = ShareSceneTint(SceneLight.LowSun, wash = null),
    /** Where [scene] is set (docs/ux-art.md §7); tropical in "Surf mode". */
    val sceneSetting: SceneSetting = SceneSetting.Tropical,
    /** "Show Saltboard": the app icon and name in the pill; the Garmin line always stays. */
    val showBrand: Boolean = true,
    /** "Show activity name": the activity's own name instead of its sport. */
    val showName: Boolean = false,
) {
    val hasRoute: Boolean get() = routes.any { it.size >= 2 }

    /**
     * This card in [format], for the preview's other page while swiping. The map image is drawn for
     * the chosen format only, so the other format shows the card without it, as it does right after
     * switching until its own image arrives.
     */
    fun inFormat(format: ShareFormat): ShareCardModel = if (format == this.format) {
        this
    } else {
        ShareCardModel(
            content = content,
            format = format,
            palette = palette,
            mapMode = mapMode,
            routes = routes,
            runMarkers = runMarkers,
            mapImage = null,
            showPlace = showPlace,
            secondary = secondary,
            showSweat = showSweat,
            scene = scene,
            sceneTint = sceneTint,
            sceneSetting = sceneSetting,
            showBrand = showBrand,
            showName = showName,
        )
    }
}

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
        val story = f == ShareFormat.Story
        val side = if (story) 66 else 48
        // Where the panel and the pill are (px, in the image), measured by the layout and read while
        // drawing: the scene keeps clear of them (shareScenePlacement).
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
            val mapShown = shareMapShown(model.mapMode, model.mapImage != null, model.hasRoute)
            CardBackdrop(model, mapShown) {
                panelBox?.let { panel -> pillBox?.let { pill -> ShareCovers(panel, pill) } }
            }
            val parts = model.content.parts.size
            CardColumn(
                gapPx = if (story) 30 else 26,
                topHeight = { room -> shareTopHeight(f, mapShown, parts, room) },
                Modifier
                    .fillMaxSize()
                    .padding(
                        start = side.dp,
                        end = side.dp,
                        top = (
                            f.safeTopPx +
                                if (story) 40 else 48
                            ).dp,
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
 * The map card or empty slot, the text panel and the pill, one below the other with [gapPx] between them.
 * The panel and the pill take the height they need: where their text is taller (Arabic letters, a title on
 * two lines) the first one gives way, never the attribution. [topHeight] is its height for the room left.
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
        (listOf(top) + texts).fold(0) { y, placeable ->
            placeable.placeRelative(0, y)
            y + placeable.height + gapPx
        }
    }
}

/**
 * What lies behind the panel and the pill: the sport's own scene, or the generic surf backdrop. Both
 * keep their light details out from under the text ([covers], null until the first layout).
 */
@Composable
private fun CardBackdrop(model: ShareCardModel, mapShown: Boolean, covers: () -> ShareCovers?) {
    val scene = model.scene
    if (scene == null) {
        ShareBackdrop(
            model.palette,
            horizon = shareHorizon(model.format, mapShown),
            covers = covers,
            modifier = Modifier.fillMaxSize(),
        )
        return
    }
    val setting = model.sceneSetting
    val light = model.sceneTint.light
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
        wash = model.sceneTint.wash?.let { Color(it) },
        setting = setting,
    )
}

/**
 * The text panel's size: the story of joined sessions has room for a larger one without a map, as long
 * as the parts fit one row; a second row would leave no room for the scene.
 */
private fun panelSize(model: ShareCardModel): SharePanelSize {
    val mapShown = shareMapShown(model.mapMode, model.mapImage != null, model.hasRoute)
    return when {
        model.format == ShareFormat.Post -> SharePanelSize.Compact
        !mapShown && model.content.parts.size in 1..SHARE_PARTS_PER_ROW -> SharePanelSize.Large
        else -> SharePanelSize.Regular
    }
}
