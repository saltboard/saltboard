// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withTimeoutOrNull

/**
 * What a map image is taken for. It is shown only for an equal key, so never in another format,
 * size or map style, nor for another track: [route] is every point the card may show, after the
 * privacy trim ([shownTracks]), so a trimmed card never gets the map of the whole track.
 */
data class ShareMapKey(
    val format: ShareFormat,
    val heightPx: Int,
    /** The dark map style, else the light one. */
    val dark: Boolean,
    val route: List<LatLon>,
)

/**
 * How long a map may take, in all. A snapshot without an answer counts as failed then, so the image
 * can be handed over without it.
 */
internal val SHARE_MAP_TIMEOUT = 20.seconds

/**
 * The maps of the shown card: one per format and map style, so at most four, all of one route. What
 * is let go of is left to the garbage collector and never recycled, as the preview or an export may
 * still draw it.
 */
@Stable
internal class ShareMaps {
    private data class Slot(val format: ShareFormat, val dark: Boolean)

    private class Taken(val key: ShareMapKey, val map: ShareMap)

    private val taken = mutableStateMapOf<Slot, Taken>()

    private val ShareMapKey.slot get() = Slot(format, dark)

    /** The map taken for exactly [key]; null while there is none. */
    operator fun get(key: ShareMapKey): ShareMap? = taken[key.slot]?.takeIf { it.key == key }?.map

    /** Keeps [map] for [key], in place of the one of another height. */
    operator fun set(key: ShareMapKey, map: ShareMap) {
        taken[key.slot] = Taken(key, map)
    }

    /** Lets go of the maps of every other route than [route]. */
    fun keepOnly(route: List<LatLon>) {
        taken.values.removeAll { it.key.route != route }
    }

    /** Lets go of the failures, so that those maps are tried again. */
    fun forgetFailures() {
        taken.values.removeAll { it.map.failed }
    }
}

/**
 * The map of [card] in each format, with what there is of it: the image or the failure kept for
 * exactly this format, height, style and route, read while composing, so that no frame has another
 * one. [heights] are how high the map card of each format is laid out, so that the whole track
 * shows; until the first layout there is nothing to take.
 *
 * Missing ones are taken one at a time, that of the chosen format first. Each is taken once: a
 * failure stands until another route or height, or until the person chooses "Map" again.
 */
@Composable
internal fun rememberShareMaps(
    card: ShareCardModel,
    heights: Map<ShareFormat, Int>,
): Map<ShareFormat, ShareMap> {
    val maps = remember { ShareMaps() }
    val source by rememberUpdatedState(rememberShareMapSource())
    val route = remember(card.tracks) { card.tracks.routes.flatten() }
    val wanted = card.mapWanted
    val keys = if (wanted) {
        heights.mapValues { (format, height) ->
            ShareMapKey(format, height, card.palette.darkMap, route)
        }
    } else {
        emptyMap()
    }
    val inOrder by rememberUpdatedState(keys.values.sortedBy { it.format != card.format })
    LaunchedEffect(route) { maps.keepOnly(route) }
    LaunchedEffect(wanted) { if (!wanted) maps.forgetFailures() }
    LaunchedEffect(maps) {
        // A newer one ends the one before it first, so there is never more than one snapshotter.
        snapshotFlow { inOrder.firstOrNull { maps[it] == null } }.collectLatest { key ->
            if (key != null) {
                val image = withTimeoutOrNull(SHARE_MAP_TIMEOUT) { source.take(key) }
                maps[key] = ShareMap(image, failed = image == null)
            }
        }
    }
    return ShareFormat.entries.associateWith { format ->
        keys[format]?.let { maps[it] } ?: ShareMap()
    }
}
