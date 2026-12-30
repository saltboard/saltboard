// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.map

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.saltboard.R
import io.github.saltboard.core.ui.theme.SaltboardTheme

/** Test tag of [MapCredit] (its translucent surface). */
const val MAP_CREDIT_TAG = "map-credit"

/**
 * Where the map credit and MapLibre's attribution button sit, measured from the map's bottom
 * corners (#109): the credit at the bottom end, the button at the bottom start, both [bottom]
 * above the map's bottom edge and [side] from its side edge. A larger credit grows upwards and
 * towards the start, never away from the corner. At these margins the credit's rounded surface
 * stays inside the map card's 28 dp rounded corner.
 */
object MapCreditDefaults {
    /** Space between the map's bottom edge and the credit (and the attribution button). */
    val bottom = 8.dp

    /** Space between the map's end edge and the credit, and its start edge and the button. */
    val side = 16.dp

    /**
     * Room at the start kept for the attribution button (16 dp margin, about 24 dp button, a
     * 16 dp gap), so the credit never covers it.
     */
    val buttonRoom = 56.dp

    /**
     * Room between the credit and the lowest place the camera fits: the radius of the largest
     * marker (a number, 11 dp) and 1 dp of air.
     */
    val markerRoom = 12.dp

    /**
     * Largest font scale the credit follows. It is legal attribution, not reading content: at
     * 130 % it takes at most three lines on the narrowest map the app draws (the card in a 320 dp
     * window) and two on wider ones, which leaves most of the map to the track ([CreditedMap]),
     * and it is still larger than at the default size.
     */
    const val MAX_FONT_SCALE = 1.3f
}

/**
 * The map data credit ([R.string.share_map_credit]), as ODbL (OpenStreetMap) and CC BY 4.0
 * (OpenMapTiles) require where the map is shown: small, on a translucent surface so it stays
 * readable over any tile, with [MapCreditDefaults]'s margins around it for the map's bottom end,
 * where [CreditedMap] places it. The text is laid out left to right in every language, since it
 * is a list of Latin names whose "©" signs the bidi algorithm would move in a right-to-left
 * paragraph; its place follows the layout direction (bottom left in Arabic). It follows the font
 * scale up to [MapCreditDefaults.MAX_FONT_SCALE]. On the [interactive] full-screen map it also
 * keeps clear of the navigation bar and display cutouts. A QA render, whose map
 * holds no map data, has a text of its own there ([StandInCredit]).
 */
@Composable
fun MapCredit(interactive: Boolean) {
    val density = LocalDensity.current
    val capped = if (density.fontScale <= MapCreditDefaults.MAX_FONT_SCALE) {
        density
    } else {
        Density(density.density, MapCreditDefaults.MAX_FONT_SCALE)
    }
    val insets = if (interactive) {
        WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
    } else {
        WindowInsets(0)
    }
    CompositionLocalProvider(LocalDensity provides capped) {
        Text(
            text = standInCredit()?.onMap ?: stringResource(R.string.share_map_credit),
            // No letter spacing: the names are short and wide, and every dp saves a line.
            style = MaterialTheme.typography.labelSmall.copy(
                textDirection = TextDirection.Ltr,
                letterSpacing = 0.sp,
            ),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .windowInsetsPadding(insets)
                .padding(
                    start = MapCreditDefaults.buttonRoom,
                    end = MapCreditDefaults.side,
                    bottom = MapCreditDefaults.bottom,
                )
                .testTag(MAP_CREDIT_TAG)
                .background(
                    MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
                    SaltboardTheme.corners.shape(8.dp),
                )
                .padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

/** The two things [CreditedMap] measures, the credit first. */
private enum class CreditedMapSlot { Credit, Map }

/**
 * A [map] under its [MapCredit]. The credit is measured first, so the map gets the inset its camera
 * keeps ([fitInset]) before it is first composed: [cameraPadding], or at the bottom the height of
 * the credit with its margins (and on the [interactive] map the navigation bar) and
 * [MapCreditDefaults.markerRoom], whichever is larger. When the credit's height changes (font size,
 * width), the map gets a new inset. Fills its parent, whose size has to be bounded.
 */
@Composable
internal fun CreditedMap(
    interactive: Boolean,
    cameraPadding: PaddingValues,
    map: @Composable (MapInset) -> Unit,
) {
    SubcomposeLayout(Modifier.fillMaxSize()) { constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val credit = subcompose(CreditedMapSlot.Credit) { MapCredit(interactive) }.single()
            .measure(Constraints(maxWidth = width, maxHeight = height))
        val padding = MapInset(
            left = cameraPadding.calculateLeftPadding(layoutDirection).toPx(),
            top = cameraPadding.calculateTopPadding().toPx(),
            right = cameraPadding.calculateRightPadding(layoutDirection).toPx(),
            bottom = cameraPadding.calculateBottomPadding().toPx(),
        )
        val creditRoom = credit.height + MapCreditDefaults.markerRoom.toPx()
        val inset = fitInset(padding, creditRoom, width.toFloat(), height.toFloat())
        val drawn = subcompose(CreditedMapSlot.Map) { map(inset) }.single()
            .measure(Constraints.fixed(width, height))
        layout(width, height) {
            drawn.place(0, 0)
            credit.placeRelative(width - credit.width, height - credit.height)
        }
    }
}

/**
 * Margins (left, top, right, bottom px) of MapLibre's attribution button at the bottom start: the
 * credit's margins ([MapCreditDefaults]) on both sides, so the button mirrors in right to left,
 * and on the [interactive] full-screen map clear of the navigation bar and display cutouts.
 */
@Composable
internal fun attributionMargins(interactive: Boolean): IntArray {
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val insets = WindowInsets.safeDrawing.takeIf { interactive }
    val side = with(density) { MapCreditDefaults.side.roundToPx() }
    return intArrayOf(
        side + (insets?.getLeft(density, layoutDirection) ?: 0),
        0,
        side + (insets?.getRight(density, layoutDirection) ?: 0),
        with(density) { MapCreditDefaults.bottom.roundToPx() } + (insets?.getBottom(density) ?: 0),
    )
}
