// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.map

import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import io.github.saltboard.R
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.data.model.GeoPoint
import io.github.saltboard.testing.turnMap
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The compass of the full-screen map: only on a turned map, clear of the status bar and a camera
 * cutout in line with the close button, mirrored in right to left, at least 48 dp to tap, and a tap
 * turns the map back to north.
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "en-rUS-w411dp-h914dp-xxhdpi",
)
class MapCompassTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var direction by mutableStateOf(LayoutDirection.Ltr)
    private lateinit var view: View

    /** What the phone covers at each edge (dp): the bars of the system and a camera cutout. */
    private data class Phone(val bars: Insets, val cutout: Insets) {
        val covered: Insets get() = Insets.max(bars, cutout)
    }

    @Test
    fun standsBelowTheStatusBarAndTheCutoutInPortrait() {
        showTurnedMap()
        checkPlaces(Phone(bars = Insets.of(0, 24, 0, 24), cutout = Insets.NONE))
        checkPlaces(Phone(bars = Insets.of(0, 24, 0, 48), cutout = Insets.of(0, 52, 0, 0)))
    }

    @Test
    @Config(qualifiers = "en-rUS-w914dp-h411dp-land-xxhdpi")
    fun standsBesideTheCutoutInLandscape() {
        showTurnedMap()
        checkPlaces(Phone(bars = Insets.of(0, 24, 48, 0), cutout = Insets.of(52, 0, 0, 0)))
        checkPlaces(Phone(bars = Insets.of(48, 24, 0, 0), cutout = Insets.of(0, 0, 52, 0)))
    }

    @Test
    fun isGoneAtNorthAndATapTurnsBackThere() {
        showMap()
        compose.onNodeWithContentDescription(north).assertDoesNotExist()
        compose.onNodeWithTag(TRACK_MAP_STAND_IN_TAG).turnMap(TURN)
        compose.onNodeWithContentDescription(north).performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription(north).assertDoesNotExist()
    }

    private val north get() = compose.activity.getString(R.string.act_map_to_north)

    private fun showTurnedMap() {
        showMap()
        compose.onNodeWithTag(TRACK_MAP_STAND_IN_TAG).turnMap(TURN)
        compose.waitForIdle()
    }

    /** The map with the close button as the activity detail shows it. */
    private fun showMap() {
        compose.setContent {
            view = LocalView.current
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                SaltboardTheme(darkTheme = false, dynamicColor = false) {
                    Box(Modifier.fillMaxSize()) {
                        TrackMap(TRACK, Color.Blue, Modifier.fillMaxSize(), interactive = true)
                        MapButton(onClick = {}, modifier = Modifier.align(Alignment.TopStart)) {
                            Icon(Icons.Filled.Close, contentDescription = CLOSE)
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    /** Checks the compass and the close button on [phone] in both directions. */
    private fun checkPlaces(phone: Phone) {
        val density = compose.activity.resources.displayMetrics.density
        fun px(dp: Insets) = Insets.of(
            (dp.left * density).toInt(),
            (dp.top * density).toInt(),
            (dp.right * density).toInt(),
            (dp.bottom * density).toInt(),
        )
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.systemBars(), px(phone.bars))
            .setInsets(WindowInsetsCompat.Type.displayCutout(), px(phone.cutout))
            .build()
        val free = px(phone.covered)
        for (side in LayoutDirection.entries) {
            direction = side
            compose.runOnIdle { ViewCompat.dispatchApplyWindowInsets(view, insets) }
            compose.waitForIdle()
            val what = "$phone, $side"
            val compass = bounds(north)
            val close = bounds(CLOSE)
            val margin = MARGIN_DP * density
            assertNear("$what: top", free.top + margin, compass.top)
            assertNear("$what: in line with the close button", close.top, compass.top)
            val ltr = side == LayoutDirection.Ltr
            val (left, right) = if (ltr) close to compass else compass to close
            assertNear("$what: left", free.left + margin, left.left)
            assertNear("$what: right", view.width - free.right - margin, right.right)
            val target = TARGET_DP * density - 1f
            assertTrue("$what: $compass", compass.width >= target && compass.height >= target)
        }
    }

    private fun bounds(description: String): Rect =
        compose.onNodeWithContentDescription(description).fetchSemanticsNode().touchBoundsInRoot

    private fun assertNear(what: String, expected: Float, actual: Float) =
        assertTrue("$what: $actual, expected $expected", abs(expected - actual) <= 1.5f)

    private companion object {
        const val CLOSE = "Close"
        const val TURN = 60

        /** Between the edge that is free and the 48 dp around a button. */
        const val MARGIN_DP = 8f
        const val TARGET_DP = 48f

        val TRACK = listOf(GeoPoint(-33.060, 68.250), GeoPoint(-33.050, 68.260))
    }
}
