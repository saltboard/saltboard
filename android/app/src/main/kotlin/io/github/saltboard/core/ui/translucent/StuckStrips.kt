// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.translucent

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.withSaveLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp

/*
 * What sticks under the top bar (the chips of an activity, the header of a month) is one bar with
 * it (docs/translucent-bars.md §4). A strip stays in the page, with its touches, its focus and its
 * place for TalkBack. Only its drawing moves: while it is stuck it leaves the page, so the bar does
 * not blur it, and the bar draws it sharp on its band, which then reaches down behind it.
 *
 * Page and bar read the same [StuckZone] while they draw, so a strip is in exactly one of the two,
 * and nothing is composed again while the page scrolls.
 */

/**
 * The part of the screen under the top bar that belongs to the bar.
 *
 * @property height how far (px) it reaches below the bar. Known before anything is stuck: the blur
 *   takes in what lies there from the start, so the bar does not change when it grows.
 * @property progress how much of it is there: 0 while the strip scrolls with the page, 1 once it is
 *   stuck for good ([StuckZone.progress]).
 * @property push how far (px) the next strip has pushed the stuck one out at the top.
 */
@Immutable
data class StuckZone(val height: Int = 0, val progress: Float = 0f, val push: Int = 0) {
    /** The strip is a part of the bar, if only a faint one. */
    val isStuck: Boolean get() = progress > 0f

    companion object {
        /**
         * The scrolling in which the bar grows: over before the card that follows is behind more
         * than the empty edge of a strip.
         */
        private val GROWTH = 8.dp

        /** The progress when the page has scrolled on for [past] px since the strip arrived. */
        fun progress(past: Int, density: Density): Float =
            (past / with(density) { GROWTH.toPx() }).coerceIn(0f, 1f)
    }
}

/** What is stuck on one screen; it belongs to the screen's [TranslucentSource]. */
@Stable
internal class StuckStrips {
    private var shown by mutableStateOf<State<StuckZone>?>(null)
    private val strips = mutableStateListOf<LiftedStrip>()

    val zone: StuckZone get() = shown?.value ?: NOTHING

    /** The strips that the bar draws now, from the lowest to the topmost. */
    fun lifted(): List<LiftedStrip> = strips.filter { it.isLifted }.sortedBy { it.onTop }

    fun show(zone: State<StuckZone>) {
        shown = zone
    }

    fun hide(zone: State<StuckZone>) {
        if (shown === zone) shown = null
    }

    fun add(strip: LiftedStrip) {
        strips += strip
    }

    fun remove(strip: LiftedStrip) {
        strips -= strip
    }

    private companion object {
        val NOTHING = StuckZone()
    }
}

/** One strip: [layer] holds its drawing while it [isLifted]. */
@Stable
internal class LiftedStrip(val layer: GraphicsLayer, val onTop: Boolean, lifted: () -> Boolean) {
    val isLifted by derivedStateOf(lifted)

    /** Read only while drawing; a strip moves in the bar only with its [StuckZone]. */
    var coordinates: LayoutCoordinates? = null

    /** Draws the strip where it stands in the page, for a bar at [place]. */
    fun drawInto(scope: DrawScope, place: BarPlace) {
        val own = coordinates?.takeIf { it.isAttached } ?: return
        val bar = place.coordinates?.takeIf { it.isAttached } ?: return
        val start = bar.localPositionOf(own, Offset.Zero)
        with(scope) { translate(start.x, start.y) { drawLayer(layer) } }
    }
}

/** Null where no top bar can take a strip: with the standard bars. */
internal val LocalStuckStrips = staticCompositionLocalOf<StuckStrips?> { null }

/** Tells the top bar of this screen what is stuck under it, for as long as this is composed. */
@Composable
fun StuckUnderTopBar(zone: State<StuckZone>) {
    val strips = LocalStuckStrips.current ?: return
    DisposableEffect(strips, zone) {
        strips.show(zone)
        onDispose { strips.hide(zone) }
    }
}

/**
 * While something is stuck ([StuckUnderTopBar]) the top bar draws this element, sharp and at its
 * place; otherwise the page does. For what is stuck, and for what lies over it.
 *
 * @param solid the element's background where no bar can take it, with the standard bars; with the
 *   translucent ones it has none of its own.
 * @param onTop above the other strips.
 * @param pushedOut how much (px) of its top is out of sight.
 * @param lifted whether the bar draws it now; null for always while something is stuck. Like
 *   [pushedOut] it is read while drawing.
 */
@Composable
fun Modifier.liftedOntoBar(
    solid: Color = Color.Unspecified,
    onTop: Boolean = false,
    pushedOut: () -> Int = { 0 },
    lifted: (() -> Boolean)? = null,
): Modifier {
    val strips = LocalStuckStrips.current
        ?: return if (solid.isSpecified) background(solid) else this
    val layer = rememberGraphicsLayer()
    val isLifted by rememberUpdatedState(lifted)
    val hidden by rememberUpdatedState(pushedOut)
    val strip = remember(strips, layer, onTop) {
        LiftedStrip(layer, onTop) { isLifted?.invoke() ?: strips.zone.isStuck }
    }
    DisposableEffect(strips, strip) {
        strips.add(strip)
        onDispose { strips.remove(strip) }
    }
    return onPlaced { strip.coordinates = it }.drawWithContent {
        if (!strip.isLifted) {
            drawContent()
            return@drawWithContent
        }
        val top = hidden()
        layer.record {
            if (top > 0) {
                clipRect(top = top.toFloat()) { this@drawWithContent.drawContent() }
            } else {
                this@drawWithContent.drawContent()
            }
        }
    }
}

/**
 * The fill of an unselected chip in a strip: its thin outline alone can vanish over the content
 * that shines through the bar. Unspecified, the chip's own, with the standard bars.
 */
@Composable
fun chipColorOnBar(): Color = if (LocalStuckStrips.current == null) {
    Color.Unspecified
} else {
    MaterialTheme.colorScheme.surface
}

/**
 * The band of a top bar, and what is stuck under it on top: one material with one blur for both. It
 * reaches out of its bounds at the bottom, where it only draws: the page keeps the touches.
 */
@Composable
internal fun TopBarBand(modifier: Modifier = Modifier) {
    val material = rememberBarMaterial()
    Box(
        modifier
            // Drawn again while the bar grows or a month is pushed, without the page around it.
            .graphicsLayer()
            .onGloballyPositioned { material.place.coordinates = it }
            .drawBehind {
                val strips = material.sources.map { it.strips }.firstOrNull { it.zone.height > 0 }
                if (strips == null) drawMaterial(material) else drawWithStrips(material, strips)
            },
    )
}

private fun DrawScope.drawWithStrips(material: BarMaterial, strips: StuckStrips) {
    val zone = strips.zone
    val whole = size.height + zone.height
    if (!zone.isStuck) {
        clipRect { drawMaterial(material, whole) }
        return
    }
    val lifted = strips.lifted()
    if (zone.progress == 1f) {
        drawMaterial(material, whole)
    } else {
        fadeBelow(size.height, whole, zone.progress) {
            drawMaterial(material, whole) {
                // What has just left the page fades out of the blur instead of jumping out of it.
                faded(Rect(Offset.Zero, size), 1f - zone.progress) {
                    lifted.forEach { it.drawInto(this, material.place) }
                }
            }
        }
    }
    lifted.forEach { it.drawInto(this, material.place) }
}

/** [draw], in one piece, with only [alpha] of it below [top] and down to [bottom] (px). */
private fun DrawScope.fadeBelow(
    top: Float,
    bottom: Float,
    alpha: Float,
    draw: DrawScope.() -> Unit,
) = faded(Rect(0f, 0f, size.width, bottom), 1f) {
    draw()
    drawRect(
        Color.Black.copy(alpha = alpha),
        topLeft = Offset(0f, top),
        size = Size(size.width, bottom - top),
        blendMode = BlendMode.DstIn,
    )
}

private fun DrawScope.faded(bounds: Rect, alpha: Float, draw: DrawScope.() -> Unit) {
    drawContext.canvas.withSaveLayer(bounds, Paint().also { it.alpha = alpha }) { draw() }
}
