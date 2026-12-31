// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.testing

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onRoot
import io.github.saltboard.core.ui.art.ArtPaint
import io.github.saltboard.core.ui.art.BeachScene
import io.github.saltboard.core.ui.art.StepsBeachScenes

/** Far more than a chance match, and less than the water of half a beach at xhdpi. */
private const val WATER_PIXELS = 200

/** The screen as it is drawn now, to read pixels from. */
fun ComposeTestRule.pixels(): Bitmap =
    onRoot().captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)

/** How many pixels between the columns [from] and [to] have exactly the colour of [paint]. */
internal fun Bitmap.count(paint: ArtPaint, from: Int = 0, to: Int = width): Int {
    val colour = (paint as ArtPaint.Solid).argb.toInt()
    val columns = to - from
    val pixels = IntArray(columns * height)
        .also { getPixels(it, 0, columns, from, 0, columns, height) }
    return pixels.count { it == colour }
}

/**
 * The scenes of the steps card's beach, in the light theme, whose water nearest to the sand, a
 * plain area, is between the columns [from] and [to].
 */
internal fun Bitmap.beachScenes(from: Int = 0, to: Int = width): List<BeachScene> =
    BeachScene.entries.filter { scene ->
        count(StepsBeachScenes.getValue(scene).light.sea.last(), from, to) > WATER_PIXELS
    }
