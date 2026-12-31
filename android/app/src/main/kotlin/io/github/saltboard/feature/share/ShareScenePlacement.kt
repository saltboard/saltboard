// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import io.github.saltboard.core.ui.art.SCENE_HEIGHT
import io.github.saltboard.core.ui.art.SceneBox
import io.github.saltboard.core.ui.art.SceneCore
import io.github.saltboard.core.ui.art.ScenePart
import io.github.saltboard.core.ui.art.ScenePartKind
import io.github.saltboard.core.ui.art.ScenePartPlace
import io.github.saltboard.core.ui.art.ScenePlacement
import kotlin.math.abs

/*
 * Where the sport scene stands in the share image (docs/ux-activity-extras.md 3.2). The core (the
 * figure and its gear) is always whole, large and in the middle; the sun, the moon, palms, trees
 * and the like move to where they are whole too, or are left out. No Android dependencies:
 * unit-tested on the JVM.
 */

/** Gap (px) between the core and the text panel, the pill and the top and bottom of its rows. */
const val SHARE_CORE_MARGIN_PX = 16f

/** Gap (px) between the core and the image's left and right edges. */
const val SHARE_CORE_SIDE_MARGIN_PX = 36f

/** Gap (px) between the sun or a prop and the image's edges, the panel and the pill. */
const val SHARE_PART_MARGIN_PX = 28f

/** Rows at the bottom of the story the core keeps clear of (Instagram's reply bar). */
const val SHARE_STORY_CORE_BOTTOM_RESERVE_PX = 160f

/**
 * The free height that goes under the core, at most [CORE_LIFT_MAX_PX]; the rest is sky above it.
 */
private const val CORE_LIFT = 0.25f
private const val CORE_LIFT_MAX_PX = 64f

/** A landmark (summit flag, glass wall) may cost the core this share of its size, not more. */
private const val LANDMARK_MIN_SHARE = 0.8f

/**
 * The core leaves the strip under the pill for the space beside it when that makes it this much
 * larger.
 */
private const val BESIDE_MIN_GAIN = 1.1f

/** Gap (viewport units) between a part and the core or another part. */
private const val PART_GAP = 3f

/**
 * The largest share of its width that a prop may lie before or behind another one: the crowns of
 * two palms that cover more of each other look like one.
 */
private const val PROP_OVERLAP = 1 / 3f

/** How far (viewport units) a lamp may leave its place: lamps in a row stay apart. */
private const val LAMP_REACH = 26f

/** Step (viewport units) of the search for a free place. */
private const val SEARCH_STEP = 1f

/** Step of the sizes that a prop is tried in, from its full size down to its smallest. */
private const val SCALE_STEP = 0.1f

/** The text panel and the pill as laid out, in pixels of the image. */
data class ShareCovers(val panel: SceneBox, val pill: SceneBox)

/**
 * The largest scale (px per viewport unit) of the scene: a standing person is 44 units tall, so
 * about 15 % of a post without a map. Beside a map the free strip is low, and a figure as tall as
 * the strip would leave no ground and no sky.
 */
fun shareSceneScale(mapShown: Boolean): Float = if (mapShown) 3.8f else 4.6f

/**
 * The free rectangles (px) where the core may stand, the usual one first. Without a map or route it
 * is the space above the panel, from the format's safe top down. With one it is the strip under the
 * pill (in the story down to the app's reply bar), or the space beside the pill, which is higher
 * and suits a kite or a sail.
 */
fun shareCoreSpaces(format: ShareFormat, mapShown: Boolean, covers: ShareCovers): List<SceneBox> {
    val left = SHARE_CORE_SIDE_MARGIN_PX
    val right = format.widthPx - SHARE_CORE_SIDE_MARGIN_PX
    if (!mapShown) {
        val bottom = covers.panel.top - SHARE_CORE_MARGIN_PX
        return listOf(SceneBox(left, format.safeTopPx + SHARE_CORE_MARGIN_PX, right, bottom))
    }
    val reserve =
        if (format == ShareFormat.Story) SHARE_STORY_CORE_BOTTOM_RESERVE_PX else 0f
    val bottom = format.heightPx - reserve - SHARE_CORE_MARGIN_PX
    val under = SceneBox(left, covers.pill.bottom + SHARE_CORE_MARGIN_PX, right, bottom)
    val top = covers.panel.bottom + SHARE_CORE_MARGIN_PX
    // The pill stands at the start: on the left, or on the right in a right-to-left language.
    val beside = if (covers.pill.centerX < format.widthPx / 2f) {
        SceneBox(covers.pill.right + SHARE_CORE_MARGIN_PX, top, right, bottom)
    } else {
        SceneBox(left, top, covers.pill.left - SHARE_CORE_MARGIN_PX, bottom)
    }
    return listOf(under, beside)
}

/**
 * Places a scene with [core] and [parts]: the core as large as [shareSceneScale] and its space
 * allow, near the bottom of the space and in its middle; a landmark counts as core while it costs
 * little size, and it takes the space beside the pill when it has room only there.
 * Then the sun or the moon, the lamps and the props take the free places around it ([PartPlacer]).
 */
fun shareScenePlacement(
    format: ShareFormat,
    mapShown: Boolean,
    core: SceneCore,
    parts: List<ScenePart>,
    covers: ShareCovers,
): ScenePlacement {
    val max = shareSceneScale(mapShown)
    fun fit(box: SceneBox, space: SceneBox) =
        minOf(max, space.height / box.height, space.width / box.width)
    val spaces = shareCoreSpaces(format, mapShown, covers)
    val largest = spaces.last().takeIf { beside ->
        fit(core.reach, beside) >= fit(core.reach, spaces.first()) * BESIDE_MIN_GAIN
    } ?: spaces.first()
    val withLandmarks = parts.filter { it.kind == ScenePartKind.Landmark }
        .fold(core.reach) { box, part -> box.union(part.box) }
    // The space that has room for the landmark too, when only one has.
    val roomy = (listOf(largest) + spaces).firstOrNull {
        fit(withLandmarks, it) >= fit(core.reach, largest) * LANDMARK_MIN_SHARE
    }
    val space = roomy ?: largest
    val shown = if (roomy != null) withLandmarks else core.reach
    val scale = fit(shown, space)
    val free = space.height - shown.height * scale
    val foot = space.bottom - minOf(free * CORE_LIFT, CORE_LIFT_MAX_PX)
    val top = foot - shown.bottom * scale
    val centerX = shown.centerX + (format.widthPx / 2f - space.centerX) / scale
    val scene = ScenePlacement(top, top + SCENE_HEIGHT * scale, centerX, emptyList())
    return scene.copy(parts = PartPlacer(scene, format, mapShown, core, covers).places(parts))
}

/**
 * Finds the places of a scene's parts, in viewport units: the light in the sky first, then the
 * lamps and the props in their order, and the clouds in the sky that is left.
 */
private class PartPlacer(
    scene: ScenePlacement,
    format: ShareFormat,
    mapShown: Boolean,
    private val core: SceneCore,
    covers: ShareCovers,
) {
    private val width = format.widthPx.toFloat()
    private val image = SceneBox(0f, 0f, width, format.heightPx.toFloat())
    private val view = scene.toScene(image.grown(-SHARE_PART_MARGIN_PX), width)

    /** The panel with everything on its other side from the scene, across the whole image. */
    private val panel = scene.toScene(
        if (mapShown) {
            image.copy(bottom = covers.panel.bottom + SHARE_PART_MARGIN_PX)
        } else {
            image.copy(top = covers.panel.top - SHARE_PART_MARGIN_PX)
        },
        width,
    )
    private val pill = scene.toScene(covers.pill.grown(SHARE_PART_MARGIN_PX), width)

    /**
     * Where the core may stand. A landmark that is fitted in with it needs no wider gap than it.
     */
    private val coreSpaces = shareCoreSpaces(format, mapShown, covers)
        .map { scene.toScene(it.grown(ROUNDING_PX), width) }

    /** The sun or the moon, once it has its place: nothing is painted over it. */
    private val suns = mutableListOf<SceneBox>()

    /** All that is painted of the props that have their place. */
    private val props = mutableListOf<SceneBox>()

    fun places(parts: List<ScenePart>): List<ScenePartPlace?> {
        val places = arrayOfNulls<ScenePartPlace>(parts.size)
        val taken = (core.boxes + core.lines).map { it.grown(PART_GAP) }.toMutableList()
        fun settle(kind: ScenePartKind, blocks: Boolean, find: (ScenePart) -> ScenePartPlace?) =
            parts.forEachIndexed { i, part ->
                if (part.kind != kind) return@forEachIndexed
                val place = find(part) ?: return@forEachIndexed
                places[i] = place
                if (kind == ScenePartKind.Prop) props += place.ofPainted(part)
                if (blocks) taken += place.of(part.box).grown(PART_GAP)
            }
        settle(ScenePartKind.Landmark, blocks = true) { part ->
            STAYS.takeIf { isWhole(part.box) || coreSpaces.any { it.holds(part.box) } }
        }
        // Beside the figure rather than right above its head, where there is room for that.
        val column = listOfNotNull(core.person?.copy(top = view.top))
        ScenePartKind.entries.filter { it.isSkyLight }.forEach { kind ->
            settle(kind, blocks = true) { part ->
                nearest(part, 1f, taken + column) ?: nearest(part, 1f, taken)
            }
        }
        parts.forEachIndexed { i, part ->
            if (part.kind.isSkyLight) places[i]?.let { suns += it.of(part.box).grown(part.clear) }
        }
        // Before the props: a palm may stand anywhere, a lamp lights the way.
        settle(ScenePartKind.Lamp, blocks = true) { part ->
            nearest(part, 1f, taken)?.takeIf { abs(it.dx) <= LAMP_REACH }
        }
        val dark = parts.withIndex().none { (i, part) ->
            places[i] != null && (part.kind.isSkyLight || part.kind == ScenePartKind.Lamp)
        }
        settle(ScenePartKind.Headlamp, blocks = false) { STAYS.takeIf { dark } }
        settle(ScenePartKind.Scenery, blocks = false) { part ->
            STAYS.takeIf { isWhole(part.box) && suns.none(part.box::overlaps) }
        }
        settle(ScenePartKind.Window, blocks = false) { part ->
            STAYS.takeIf { !part.box.overlaps(panel) }
        }
        settle(ScenePartKind.Prop, blocks = true) { part ->
            generateSequence(1f) { it - SCALE_STEP }
                .takeWhile { it >= part.minScale - SCALE_STEP / 2 }
                .firstNotNullOfOrNull { scale -> nearest(part, scale, taken) }
        }
        // Last: a cloud is never behind the leaves of a palm.
        taken += props + suns.map { it.grown(CLOUD_GAP - HIGH_SUN_CLEAR) }
        settle(ScenePartKind.Cloud, blocks = true) { part -> nearest(part, 1f, taken) }
        return places.asList()
    }

    /** Whether all of [box] can be seen: inside the image and not under the panel or the pill. */
    private fun isWhole(box: SceneBox): Boolean =
        view.holds(box) && !box.overlaps(panel) && !box.overlaps(pill)

    /**
     * The place closest to where [part] is drawn that is whole and clear of [taken]; null when none
     * is.
     */
    private fun nearest(part: ScenePart, scale: Float, taken: List<SceneBox>): ScenePartPlace? {
        val half = part.box.width / 2f * scale
        val from = view.left + half - part.box.centerX
        val steps = ((view.width - 2 * half) / SEARCH_STEP).toInt()
        return (0..steps).map { ScenePartPlace(from + it * SEARCH_STEP, scale) }
            .plus(ScenePartPlace(0f, scale))
            .filter { place ->
                val box = place.of(part.box)
                val painted = part.painted.moved(place.dx)
                isWhole(box) &&
                    core.boxes.none(box.grown(part.clear)::overlaps) &&
                    part.clearOfLand(place.dx) &&
                    taken.none(box::overlaps) &&
                    suns.none(painted::overlaps) &&
                    props.none { place.ofPainted(part).merges(it) }
            }
            .minByOrNull { abs(it.dx) }
    }

    /** The free sky (viewport units) that the light of the high sun needs around it. */
    private val ScenePart.clear: Float
        get() = if (kind == ScenePartKind.HighSun) HIGH_SUN_CLEAR else 0f

    private fun SceneBox.merges(other: SceneBox): Boolean =
        minOf(right, other.right) - maxOf(left, other.left) >
            PROP_OVERLAP * minOf(width, other.width)

    private companion object {
        /** Half the radius of the high sun. */
        const val HIGH_SUN_CLEAR = 5f

        /** Gap (viewport units) between a cloud and the sun, whose light fills it. */
        const val CLOUD_GAP = 12f

        val STAYS = ScenePartPlace(0f, 1f)

        /** What a box that fills its space exactly may stick out by rounding. */
        const val ROUNDING_PX = 0.5f
    }
}
