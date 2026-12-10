// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.vibe

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.progressSemantics
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.isActive

/*
 * The app's loading animation (design.md "Surf vibe"): a small board riding a wavy line. The wave travels steadily;
 * the board surfs back and forth along it on the motion scheme's slow spatial spring, tilting with the wave's slope.
 * Used only through the wrappers in SaltboardExpressive.kt (SaltboardLoadingIndicator, SaltboardContainedLoadingIndicator, SaltboardRefreshBar,
 * the pull-to-refresh indicator). With "Remove animations" (animator duration scale 0) it shows a still frame.
 */

/** Shape of the animation: [Bar] spans a full width (background refresh), [Compact] fits a square slot. */
enum class SurfWaveStyle { Bar, Compact }

private const val WAVE_PERIOD_MS = 1_400L
private const val TWO_PI = (2 * PI).toFloat()

/** The system animator duration scale ("Remove animations" = 0). */
@Composable
fun rememberAnimatorDurationScale(): Float {
    val context = LocalContext.current
    return remember(context) {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        )
    }
}

/**
 * Board riding a wave.
 *
 * @param color the board and (for [SurfWaveStyle.Bar]) the stretch of wave behind it.
 * @param trackColor the rest of the wave line.
 * @param progress null = indeterminate (animated, indeterminate progress semantics); otherwise a pull fraction
 *   (0..1 raises the wave and the board, above 1 the wave starts to roll). The caller sets semantics then.
 */
@Composable
fun SurfWave(
    modifier: Modifier = Modifier,
    style: SurfWaveStyle = SurfWaveStyle.Compact,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = color,
    progress: (() -> Float)? = null,
) {
    val animatorScale = rememberAnimatorDurationScale()
    val animate = progress == null && animatorScale > 0f
    val phase = remember { mutableFloatStateOf(0f) }
    val boardX = remember { Animatable(0.5f) }
    val spatial = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    if (animate) {
        LaunchedEffect(animatorScale) {
            val period = (WAVE_PERIOD_MS * 1_000_000L * animatorScale).toLong().coerceAtLeast(1L)
            val start = withFrameNanos { it }
            while (isActive) {
                val now = withFrameNanos { it }
                phase.floatValue = ((now - start) % period).toFloat() / period * TWO_PI
            }
        }
        LaunchedEffect(spatial, style) {
            val lo = if (style == SurfWaveStyle.Bar) 0.2f else 0.4f
            val hi = 1f - lo
            var target = hi
            while (isActive) {
                boardX.animateTo(target, spatial)
                target = if (target == hi) lo else hi
            }
        }
    }
    Canvas(if (progress == null) modifier.progressSemantics() else modifier) {
        val p = progress?.invoke()
        val amount = p?.coerceIn(0f, 1f) ?: 1f
        val ph = if (p == null) phase.floatValue else (p - 1f).coerceAtLeast(0f) * PI.toFloat()
        val bx = if (p == null) boardX.value else 0.5f
        drawSurfWave(style, ph, bx, amount, color, trackColor)
    }
}

/** Draws one frame. [phase] in radians, [boardX] 0..1 of the width, [amount] 0..1 of the full wave height. */
fun DrawScope.drawSurfWave(
    style: SurfWaveStyle,
    phase: Float,
    boardX: Float,
    amount: Float,
    color: Color,
    trackColor: Color,
) {
    val w = size.width
    val h = size.height
    val bar = style == SurfWaveStyle.Bar
    val s = min(w, h)
    val stroke = if (bar) 3.dp.toPx() else s * 0.075f
    val amp = (if (bar) 2.5.dp.toPx() else s * 0.07f) * amount
    val lambda = if (bar) 40.dp.toPx() else s * 0.9f
    val cy = if (bar) h - 2.5.dp.toPx() - stroke / 2 - 1.dp.toPx() else h * 0.64f
    val boardLen = if (bar) 18.dp.toPx() else s * 0.36f
    val boardThick = if (bar) 4.5.dp.toPx() else s * 0.13f
    val gap = if (bar) 1.dp.toPx() else s * 0.035f
    val x0 = if (bar) 0f else w * 0.14f
    val x1 = if (bar) w else w * 0.86f
    fun waveY(x: Float) = cy - amp * sin(TWO_PI * x / lambda - phase)

    fun wavePath(from: Float, to: Float): Path {
        val path = Path()
        val step = 2.dp.toPx().coerceAtLeast(1f)
        var x = from
        path.moveTo(x, waveY(x))
        while (x < to) {
            x = (x + step).coerceAtMost(to)
            path.lineTo(x, waveY(x))
        }
        return path
    }

    val line = Stroke(width = stroke, cap = StrokeCap.Round)
    val bxPx = x0 + (x1 - x0) * boardX
    if (bar) {
        drawPath(wavePath(x0, x1), trackColor, style = line)
        val from = (bxPx - w * 0.22f).coerceAtLeast(x0)
        val to = (bxPx + boardLen * 0.3f).coerceAtMost(x1)
        if (to > from) drawPath(wavePath(from, to), color, style = line)
    } else {
        drawPath(wavePath(x0, x1), trackColor, style = line)
    }

    // The board: a rounded tail, a pointed nose, tilted with the wave under it.
    val dx = 1.dp.toPx()
    val angle = atan2(waveY(bxPx + dx) - waveY(bxPx - dx), 2 * dx)
    // Rest the board on the wave: the lowest centre height at which no point of its underside touches the line.
    val clearance = stroke / 2 + gap + boardThick / 2
    var by = Float.MAX_VALUE
    for (i in -4..4) {
        val u = boardLen / 2 * i / 4f
        by = min(by, waveY(bxPx + u * cos(angle)) - clearance - u * sin(angle))
    }
    val bx = bxPx
    val l = boardLen
    val t = boardThick
    val board = Path().apply {
        moveTo(-l / 2 + t / 2, -t / 2)
        lineTo(l * 0.16f, -t / 2)
        cubicTo(l * 0.36f, -t / 2, l * 0.5f, -t * 0.22f, l * 0.5f, 0f)
        cubicTo(l * 0.5f, t * 0.22f, l * 0.36f, t / 2, l * 0.16f, t / 2)
        lineTo(-l / 2 + t / 2, t / 2)
        cubicTo(-l / 2 - t * 0.16f, t / 2, -l / 2 - t * 0.16f, -t / 2, -l / 2 + t / 2, -t / 2)
        close()
    }
    withTransform({
        translate(bx, by)
        rotate(Math.toDegrees(angle.toDouble()).toFloat(), pivot = Offset.Zero)
    }) {
        drawPath(board, color)
    }
}
