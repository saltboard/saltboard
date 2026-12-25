// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.saltboard.core.metric.SessionSport
import io.github.saltboard.core.ui.session.SessionMetric
import io.github.saltboard.core.ui.session.SessionMetricKind
import io.github.saltboard.core.ui.theme.SaltboardTheme
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** [ShareScreenContent] from a fixed state, without a ViewModel (#17). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class ShareScreenContentTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun anActivityThatFailedToLoadSaysSoAndCloses() {
        var closes = 0
        compose.setContent {
            SaltboardTheme(dynamicColor = false) {
                ShareScreenContent(
                    state = ShareUiState(failed = true),
                    onClose = { closes++ },
                    onOptions = {},
                    onSwapMetric = {},
                    onSurfMode = {},
                    onShowBrand = {},
                    onExport = { _, _ -> },
                    onExportHandled = {},
                )
            }
        }

        compose.onNodeWithText("Couldn't load this activity.").assertExists()
        compose.onNodeWithContentDescription("Close").performClick()
        assertEquals(1, closes)
    }

    /** The text that goes with the image names the sport; the activity's own name only on request. */
    @Test
    fun theTextWithTheImageNamesTheSport() {
        val content = ShareContent(
            name = "Evening with friends",
            typeKey = "running",
            sport = SessionSport.of("running"),
            date = LocalDate.of(2026, 12, 5),
            place = null,
            hero = SessionMetric(SessionMetricKind.Distance, "8.04", "km"),
            metrics = emptyList(),
            tracks = emptyList(),
            runStarts = emptyList(),
            deviceModel = null,
            notFromGarmin = false,
            sweatMl = null,
        )
        val texts = mutableListOf<String>()
        compose.setContent {
            texts += shareSummary(content, showName = false)
            texts += shareSummary(content, showName = true)
        }
        compose.waitForIdle()
        assertTrue("$texts", texts[0].startsWith("Running, 8.04 km"))
        assertTrue("$texts", texts[1].startsWith("Evening with friends, 8.04 km"))
    }
}
