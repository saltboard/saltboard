// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import io.github.saltboard.core.ui.art.SkyCloud

/*
 * Pure layout rules of the share image's attribution and of the Share screen's pinned preview
 * (docs/ux-activity-extras.md 3.1, 3.2). No Android dependencies: unit-tested on the JVM.
 */

/** Height (px) that each further row of parts under the strip adds to the text panel. */
private const val PART_ROW_PX = 90

/** Height (px) that the strip and the first row of parts add to the text panel. */
private const val PARTS_PX = 90

/**
 * Height (px) of the map or route card for [parts] joined sessions (0 for one activity). Their
 * strip and values make the text panel taller, so the map gives up that height, down to
 * [MIN_MAP_PX]. How high it really is follows from the panel's height ([shareTopHeight]).
 */
fun shareMapHeight(format: ShareFormat, parts: Int = 0): Int {
    val single = if (format == ShareFormat.Story) 440 else 400
    val given = if (parts == 0) 0 else PARTS_PX + moreRows(parts) * PART_ROW_PX
    return (single - given).coerceAtLeast(MIN_MAP_PX)
}

/**
 * Height (px) of the empty slot above the text panel without a map or route, where the scene shows:
 * in the post more than half of the image is the scene. A taller panel (joined sessions, Arabic
 * letters, a title on two lines) takes its height from the slot ([shareTopHeight]).
 */
fun shareSlotHeight(format: ShareFormat): Int = if (format == ShareFormat.Story) 534 else 646

/** The lowest map card: the tracks of joined sessions with their numbers above the map's credit. */
private const val MIN_MAP_PX = 280

/**
 * Height (px) of what stands above the text panel, the map or route card or the empty slot, when
 * the panel and the pill leave it [room] px (without the story's bottom zone). The scene under the
 * pill keeps its space ([shareBottomMargin]) as long as the card is at least [MIN_MAP_PX] high;
 * below that the scene gives way first and the card last. The panel and the pill never do.
 */
fun shareTopHeight(format: ShareFormat, mapShown: Boolean, parts: Int, room: Int): Int {
    val free = room - shareBottomMargin(format, mapShown)
    if (!mapShown) return minOf(shareSlotHeight(format), free).coerceAtLeast(0)
    val edge = room - shareBottomMargin(format, mapShown = false)
    return minOf(shareMapHeight(format, parts), maxOf(free, MIN_MAP_PX), edge).coerceAtLeast(0)
}

/** Rows (px) at the bottom of the map card that its credit of two lines takes. */
private const val MAP_CREDIT_PX = 90

/**
 * Space (px) around the tracks on the map card: a part's number (26 px) and the card's rim (9 px).
 */
const val TRACK_MARGIN_PX = 40

/** The lowest rows (px) for tracks between their margins; with less they would be a dot. */
private const val MIN_TRACK_PX = 40

/**
 * Height (px) of the upper part of a [mapHeight] px high map card that the tracks are fitted into:
 * all of it above the credit. In a card too low for that it is the whole card, and the tracks stand
 * beside the credit ([shareTrackLeft]).
 */
fun shareTrackHeight(mapHeight: Int): Int {
    val above = mapHeight - MAP_CREDIT_PX
    return if (above >= 2 * TRACK_MARGIN_PX + MIN_TRACK_PX) above else mapHeight
}

/**
 * Columns (px) from the left edge of the map card that its credit takes, with room for a wider font
 * of the phone. The credit is Latin text at the bottom left in every language.
 */
const val MAP_CREDIT_WIDTH_PX = 600

/**
 * Columns (px) at the left of a [mapHeight] px high map card that the tracks leave free: none where
 * they stand above the credit, those of the credit in a card too low for that.
 */
fun shareTrackLeft(mapHeight: Int): Int =
    if (shareTrackHeight(mapHeight) < mapHeight) 0 else MAP_CREDIT_WIDTH_PX

/**
 * Free space (px) between the attribution pill and the bottom of the image, above the story's own
 * bottom zone. With a map or route it is where the scene shows.
 */
fun shareBottomMargin(format: ShareFormat, mapShown: Boolean): Int = when {
    !mapShown -> if (format == ShareFormat.Story) 40 else 48
    format == ShareFormat.Story -> 70
    else -> 270
}

/**
 * Where the horizon of the generic backdrop is, as a share of the image's height: high enough that
 * the whole sun stands above the text panel, or, with a map or route, low enough that it stands
 * under it.
 */
fun shareHorizon(format: ShareFormat, mapShown: Boolean): Float = when (format) {
    ShareFormat.Story -> if (mapShown) 0.78f else 0.34f
    ShareFormat.Post -> if (mapShown) 0.81f else 0.42f
}

/**
 * The clouds of the day where no scene has its own, off the middle: two small ones in the band
 * above the map of a story, or a few beside the sun of the generic backdrop. A post has no sky
 * above its map.
 */
fun shareSkyClouds(format: ShareFormat, mapShown: Boolean): List<SkyCloud> {
    val horizon = shareHorizon(format, mapShown) * format.heightPx
    return when {
        !mapShown -> listOf(
            SkyCloud(x = 230f, foot = 0.34f * horizon, width = 240f),
            SkyCloud(x = 480f, foot = 0.60f * horizon, width = 170f),
            SkyCloud(x = 900f, foot = 0.21f * horizon, width = 150f),
        )

        format == ShareFormat.Story -> listOf(
            SkyCloud(x = 290f, foot = 214f, width = 230f),
            SkyCloud(x = 720f, foot = 264f, width = 150f),
        )

        else -> emptyList()
    }
}

private fun moreRows(parts: Int): Int = (parts - 1) / SHARE_PARTS_PER_ROW

/** Vertical padding (px at image scale) of the attribution pill around its 72 px app icon. */
const val PILL_VERTICAL_PX = 18f

/** Size of the app icon in the pill (px at image scale). */
const val PILL_ICON_PX = 72f

/** Corner radius of the app icon's rounded square (px). */
const val PILL_ICON_CORNER_PX = 20f

/**
 * Horizontal padding of the attribution-only label (no icon): its text sits on a fully round pill.
 */
const val PILL_TEXT_ONLY_HORIZONTAL_PX = 40f

/**
 * Start padding that keeps the icon's rounded corner as far from the pill's round end as the
 * icon's top is from the pill's top. The pill is fully round (radius = [vertical] + [icon] / 2);
 * the icon's corner arc then sits on a circle concentric with the pill's end when the start
 * padding is `vertical + icon / 2 - corner`, so the gap is [vertical] all the way round the
 * corner (18 → 34 px for the 72 px icon with 20 px corners; it was 18 px, cramped at the corner).
 */
fun pillIconStartPadding(
    vertical: Float = PILL_VERTICAL_PX,
    icon: Float = PILL_ICON_PX,
    corner: Float = PILL_ICON_CORNER_PX,
): Float = vertical + icon / 2f - corner

/** Where the shared data comes from, for the "Data from …" line (attribution rule, AGENTS.md). */
sealed interface ShareSource {
    /** A Garmin watch whose model is known: "Data from Garmin fenix 8 Solar". */
    data class GarminDevice(val model: String) : ShareSource

    /** A Garmin device with an unknown model: "Data from Garmin". */
    data object Garmin : ShareSource

    /** A device of another maker, synced through Garmin Connect: "Data via Garmin Connect". */
    data object GarminConnect : ShareSource

    companion object {
        fun of(notFromGarmin: Boolean, deviceModel: String?): ShareSource = when {
            notFromGarmin -> GarminConnect
            !deviceModel.isNullOrBlank() -> GarminDevice(deviceModel.trim())
            else -> Garmin
        }
    }
}

/**
 * What the attribution pill of the image shows. "Show Saltboard" only adds or removes the app
 * icon and name: the Garmin [source] line is required on every shared image (Garmin brand
 * guidelines, AGENTS.md) and cannot be turned off.
 */
data class ShareAttribution(val showBrand: Boolean, val source: ShareSource)

/**
 * Preview heights (dp) of the Share screen: full size at rest, and collapsed while options scroll.
 */
data class SharePreviewHeights(val expanded: Float, val collapsed: Float) {
    /** How far (dp) the options must scroll to collapse the preview. */
    val range: Float get() = expanded - collapsed

    /** The preview height (dp) after [collapse] dp of collapse, clamped to the range. */
    fun at(collapse: Float): Float = expanded - collapse.coerceIn(0f, range)

    /**
     * The collapse after the options scroll by [deltaDp] (negative = the content moves up, which
     * shrinks the preview; positive = pulled down at the list top, which grows it back).
     */
    fun collapseBy(collapse: Float, deltaDp: Float): Float =
        (collapse - deltaDp).coerceIn(0f, range)
}

/** The preview at rest: its full height. */
const val SHARE_PREVIEW_MAX_DP = 420f

/** Never smaller than this, so the image stays recognisable. */
const val SHARE_PREVIEW_MIN_DP = 160f

/** Viewport height (dp, at font scale 1) from which the sessions' lines fit above the preview. */
private const val SESSIONS_ABOVE_MIN_DP = 400f

/**
 * Whether the lines about the sessions (the offer, "Undo", a missing part) stand above the pinned
 * preview. In a low viewport (landscape) or with a large [fontScale] they would leave no height to
 * scroll the options in, so there they are the first thing in the options instead.
 */
fun shareSessionsAbovePreview(viewportDp: Float, fontScale: Float = 1f): Boolean =
    viewportDp >= SESSIONS_ABOVE_MIN_DP * fontScale.coerceAtLeast(1f)

/**
 * Preview heights for a [viewportDp]-tall area between the top bar and the action bar. At rest
 * the preview takes up to 62 % of it (at most [SHARE_PREVIEW_MAX_DP]); while the options scroll
 * it shrinks to 42 % (at least [SHARE_PREVIEW_MIN_DP]) and stays pinned, so the change being
 * made is always visible. With a large [fontScale] (≥ 1.5) the options need more room: 52 % and
 * 36 %. In landscape the viewport is short, so the same fractions give a smaller pinned preview.
 */
fun sharePreviewHeights(viewportDp: Float, fontScale: Float = 1f): SharePreviewHeights {
    val large = fontScale >= 1.5f
    val expanded = (viewportDp * (if (large) 0.52f else 0.62f))
        .coerceAtMost(SHARE_PREVIEW_MAX_DP)
        .coerceAtLeast(SHARE_PREVIEW_MIN_DP)
    val collapsed = (viewportDp * (if (large) 0.36f else 0.42f))
        .coerceAtLeast(SHARE_PREVIEW_MIN_DP)
        .coerceAtMost(expanded)
    return SharePreviewHeights(expanded, collapsed)
}
