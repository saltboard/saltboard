// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import io.github.saltboard.core.ui.art.ScenePlace
import io.github.saltboard.core.ui.art.SceneSetting
import io.github.saltboard.core.ui.art.SportMotif
import io.github.saltboard.core.ui.art.effectiveSceneSetting
import io.github.saltboard.core.ui.session.SessionMetric

/** Everything the card draws, resolved by [shareCardModel]. */
data class ShareCardModel(
    val content: ShareContent,
    val format: ShareFormat,
    val palette: SharePalette,
    val mapMode: ShareMapMode,
    /** What of the tracks of [content] may be seen. */
    val tracks: ShownTracks,
    /** The basemap, once its snapshot is there ([withMap]). */
    val mapImage: ShareMapImage?,
    val showPlace: Boolean,
    val secondary: List<SessionMetric>,
    /** The sweat line ("1,085 ml sweat" with the coconut icon), shown with "Surf art" on. */
    val showSweat: Boolean,
    /** The sport scene of the backdrop ([shareScene]); null draws the generic surf backdrop. */
    val scene: SportMotif?,
    /** Where [scene] is set (docs/ux-art.md §7); tropical in "Surf mode". */
    val sceneSetting: SceneSetting,
    /** "Show Saltboard": the app icon and name in the pill; the Garmin line always stays. */
    val showBrand: Boolean,
    /** "Show activity name": the activity's own name instead of its sport. */
    val showName: Boolean,
) {
    private val hasRoute: Boolean get() = tracks.routes.any { it.size >= 2 }

    /** Whether a map or route card stands above the text panel. */
    val mapShown: Boolean get() = shareMapShown(mapMode, mapImage != null, hasRoute)

    /** Whether the card shows a map, there or not: "Map" is chosen and there is a route for it. */
    val mapWanted: Boolean get() = mapMode == ShareMapMode.Map && hasRoute

    /**
     * Whether the map is still to come: its frame stands there without it, and the image cannot be
     * handed over yet.
     */
    val mapWaiting: Boolean get() = mapWanted && mapImage == null

    /** This card in [format] with the [map] of that format, for the pages of the preview. */
    fun inFormat(format: ShareFormat, map: ShareMap): ShareCardModel =
        copy(format = format).withMap(map)

    /** This card with the snapshot of its [map]; where that failed the route stands alone. */
    fun withMap(map: ShareMap): ShareCardModel = copy(
        mapImage = map.image,
        mapMode = if (map.failed && mapMode == ShareMapMode.Map) {
            ShareMapMode.RouteOnly
        } else {
            mapMode
        },
    )
}

/**
 * The card of [content] with the choices of [state], still without its map
 * ([ShareCardModel.withMap]): the one place that turns options into what is drawn, for the app, the
 * previews and the QA renders. [tracks] come from [shownTracks], which a caller keeps, as it goes
 * through every point. [place] is the chosen one of the scene, null for the automatic one.
 */
fun shareCardModel(
    content: ShareContent,
    state: ShareUiState,
    tracks: ShownTracks,
    darkTheme: Boolean,
    surfArt: Boolean,
    place: ScenePlace? = null,
): ShareCardModel {
    val options = state.options
    val scene = shareScene(content.typeKey, surfArt)
    return ShareCardModel(
        content = content,
        format = options.format,
        palette = SharePalette.of(options.style.light(darkTheme, content.timeOfDay)),
        mapMode = options.mapMode,
        tracks = tracks,
        mapImage = null,
        showPlace = options.showPlace,
        secondary = state.metricOrder.mapNotNull { content.metrics.getOrNull(it) },
        showSweat = surfArt,
        scene = scene,
        sceneSetting = effectiveSceneSetting(scene, content.sceneSetting, state.surfMode, place),
        showBrand = state.showBrand,
        showName = options.showName,
    )
}
