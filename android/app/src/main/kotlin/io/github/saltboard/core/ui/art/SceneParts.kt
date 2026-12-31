// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

/*
 * What a sport scene is made of, for the share image (docs/ux-art.md 7.6): the core, which is
 * always whole, and the parts around it, which move, shrink or go. The generators in
 * design/sport-art/ mark both while they draw; everything else in a scene is background and may run
 * out of the picture.
 */

/**
 * The figure and its gear. [person] is the person alone (null for a scene without one), [boxes] one
 * box per group (the figure with what it holds or rides, the boat, the kite, the net …) and [lines]
 * small boxes along ropes and kite lines, which follow a slanted line closer than one box.
 */
data class SceneCore(val person: SceneBox?, val boxes: List<SceneBox>, val lines: List<SceneBox>) {
    /** Everything that has to be whole. */
    val reach: SceneBox = (boxes + lines).reduce(SceneBox::union)
}

/** How a part of a scene gives way in the share image. */
enum class ScenePartKind {
    /**
     * The sun and its reflection: moves along the horizon to where it is whole and free, or goes.
     */
    Sun,

    /** The sun of the day with its light in the air and on the water: like [Sun], higher up. */
    HighSun,

    /** The moon with its light in the air and on the water: has the places of the [HighSun]. */
    Moon,

    /**
     * A street lamp or a floodlight with its light: moves sideways to where it is whole, or goes.
     */
    Lamp,

    /**
     * A headlamp with its beam: stays, but only where the image has neither the moon nor a [Lamp].
     */
    Headlamp,

    /** A palm, tree, rock or buoy: moves sideways, shrinks to [ScenePart.minScale], or goes. */
    Prop,

    /** The summit flag, the glass wall: stays, and goes when the picture has no room for it. */
    Landmark,

    /** A small tree of a row: stays, and goes where something would cut it. */
    Scenery,

    /** A cloud: moves sideways to where it is whole and only the land is before it, or goes. */
    Cloud,

    /**
     * The windows of the hall: may run out of the picture, but go when the panel would hide a
     * piece.
     */
    Window,
    ;

    /** Whether it is what lights a scene from its sky. */
    val isSkyLight: Boolean get() = this == Sun || this == HighSun || this == Moon
}

/** The centres x (viewport units) from [from] to [to]. */
data class SceneSpan(val from: Float, val to: Float) {
    /** What this span and [other] have in common; null when they do not touch. */
    fun common(other: SceneSpan): SceneSpan? =
        SceneSpan(maxOf(from, other.from), minOf(to, other.to)).takeIf { it.from <= it.to }
}

/**
 * The [layers] (indexes) of a scene that are one part. [box] is what has to be whole and [painted]
 * all of it, which is more for a palm, whose fronds may run out of the picture. [spans] are the
 * places where no hill or peak hides the light of the sky or a cloud; null for the other parts,
 * which stand in front of the land.
 */
data class ScenePart(
    val kind: ScenePartKind,
    val layers: List<Int>,
    val box: SceneBox,
    val painted: SceneBox,
    val minScale: Float,
    val spans: List<SceneSpan>? = null,
) {
    /** Whether the land leaves it whole when it is moved by [dx]. */
    fun clearOfLand(dx: Float): Boolean = spans?.any { box.centerX + dx in it.from..it.to } ?: true
}

/** The sun, whose layers are the disc and its reflection. */
internal fun sunPart(layers: List<Int>, box: SceneBox, spans: List<SceneSpan>) =
    ScenePart(ScenePartKind.Sun, layers, box, box, minScale = 1f, spans)

/** The high sun, whose layers are its light in the air, the disc and its reflection. */
internal fun highSunPart(layers: List<Int>, box: SceneBox, spans: List<SceneSpan>) =
    ScenePart(ScenePartKind.HighSun, layers, box, box, minScale = 1f, spans)

/** A cloud, which is one layer. */
internal fun cloudPart(layer: Int, box: SceneBox, spans: List<SceneSpan>) =
    ScenePart(ScenePartKind.Cloud, listOf(layer), box, box, minScale = 1f, spans)

/** The moon, whose layers are its light in the air, the disc and its reflection. */
internal fun moonPart(layers: List<Int>, box: SceneBox, spans: List<SceneSpan>) =
    ScenePart(ScenePartKind.Moon, layers, box, box, minScale = 1f, spans)

/**
 * Where a part is drawn: moved by [dx] units and scaled by [scale] around the middle of its foot.
 */
data class ScenePartPlace(val dx: Float, val scale: Float) {
    /** The [box] of the part at this place. */
    fun of(box: SceneBox) = SceneBox(
        box.centerX + dx - box.width / 2f * scale,
        box.bottom - box.height * scale,
        box.centerX + dx + box.width / 2f * scale,
        box.bottom,
    )

    /**
     * All that is painted of [part] at this place, scaled around the middle of the foot of its box.
     */
    fun ofPainted(part: ScenePart): SceneBox {
        val x = part.box.centerX
        val foot = part.box.bottom
        return SceneBox(
            x + dx + (part.painted.left - x) * scale,
            foot + (part.painted.top - foot) * scale,
            x + dx + (part.painted.right - x) * scale,
            foot + (part.painted.bottom - foot) * scale,
        )
    }
}

/**
 * Where a scene is drawn in the share image: the whole viewport fills the rows [top]..[bottom]
 * (px), the scene x [centerX] (units) lies in the middle of the image, and [parts] holds the place
 * of each [ArtScene.parts], null for one that is left out.
 */
data class ScenePlacement(
    val top: Float,
    val bottom: Float,
    val centerX: Float,
    val parts: List<ScenePartPlace?>,
) {
    /** Pixels per viewport unit. */
    val scale: Float get() = (bottom - top) / SCENE_HEIGHT

    /** The [box] of the scene in pixels of an image [widthPx] wide. */
    fun toImage(box: SceneBox, widthPx: Float): SceneBox {
        val dx = widthPx / 2f - centerX * scale
        return SceneBox(
            dx + box.left * scale,
            top + box.top * scale,
            dx + box.right * scale,
            top + box.bottom * scale,
        )
    }

    /** The [box] of the image, [widthPx] wide, in viewport units. */
    fun toScene(box: SceneBox, widthPx: Float): SceneBox {
        val dx = widthPx / 2f - centerX * scale
        return SceneBox(
            (box.left - dx) / scale,
            (box.top - top) / scale,
            (box.right - dx) / scale,
            (box.bottom - top) / scale,
        )
    }
}

/** Height of the scene viewport in units. */
const val SCENE_HEIGHT = 216f

/** The environment or the foreground of a family scene: its layers and the parts among them. */
internal class SceneHalf(val layers: List<ArtLayer>, val parts: List<ScenePart>) {
    /** The scene of this environment with [foreground] in front of it. */
    fun with(foreground: SceneHalf) = ArtScene(
        SCENE_WIDTH,
        SCENE_HEIGHT,
        layers + foreground.layers,
        parts + foreground.parts.map { part ->
            part.copy(layers = part.layers.map { it + layers.size })
        },
    )
}

/** Width of the scene viewport in units. */
private const val SCENE_WIDTH = 600f
