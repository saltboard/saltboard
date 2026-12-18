// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.saltboard.core.ui.UiState
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.data.error.GarminException
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** [ActivityDetailScreenContent] from a fixed state, without a ViewModel (#17). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class ActivityDetailScreenContentTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun aFirstLoadThatFailedOffersRetryAndBack() {
        var refreshes = 0
        var backs = 0
        compose.setContent {
            SaltboardTheme(dynamicColor = false) {
                ActivityDetailScreenContent(
                    state = UiState(error = GarminException.Network(IOException("offline"))),
                    revalidating = false,
                    surfMode = false,
                    onBack = { backs++ },
                    onShare = null,
                    onOpenInConnect = {},
                    onRefresh = { refreshes++ },
                    onRetryDetails = {},
                    onRetryFit = {},
                )
            }
        }

        compose.onNodeWithText("Retry").performClick()
        compose.onNodeWithContentDescription("Back").performClick()
        assertEquals(1, refreshes)
        assertEquals(1, backs)
    }
}
