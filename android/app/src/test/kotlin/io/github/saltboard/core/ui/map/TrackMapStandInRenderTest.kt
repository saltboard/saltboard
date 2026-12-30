// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.map

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import io.github.saltboard.data.model.GeoPoint
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * [TrackMap] without the app's root (a test or a preview) draws [TrackMapStandIn] in exactly the
 * space the map gets, with no MapLibre call: MapLibre's native library does not load here, so a
 * call would crash the test (#234).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class TrackMapStandInRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun withoutTheAppRootTheMapIsTheStandInOfTheMapsSize() {
        compose.setContent {
            MaterialTheme {
                TrackMap(
                    track = listOf(
                        GeoPoint(lat = -33.060, lon = 68.250),
                        GeoPoint(lat = -33.050, lon = 68.260),
                    ),
                    lineColor = Color(0xFF00897B),
                    modifier = Modifier.size(width = 320.dp, height = 180.dp),
                )
            }
        }
        compose.onNodeWithTag(TRACK_MAP_STAND_IN_TAG)
            .assertWidthIsEqualTo(320.dp)
            .assertHeightIsEqualTo(180.dp)
    }
}
