// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import io.github.saltboard.core.ui.theme.SaltboardTheme
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * What TalkBack announces when the period changes: the title on Today, Week and Month, and the
 * subtitle on a metric detail, whose title is the metric and stays
 * ([PeriodBarState.announcesSubtitle]).
 */
@OptIn(ExperimentalMaterial3Api::class)
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "w411dp-h891dp-mdpi",
)
class PeriodTopBarAnnouncementTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun setBar(announcesSubtitle: Boolean) {
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                SaltboardPeriodTopBar(
                    state = PeriodBarState(
                        title = TITLE,
                        subtitle = SUBTITLE,
                        order = 1L,
                        isCurrent = false,
                        canGoBack = true,
                        canGoForward = true,
                        announcesSubtitle = announcesSubtitle,
                    ),
                    labels = PeriodBarLabels("Pick a day", "Previous day", "Next day", "Today"),
                    onOpenPicker = {},
                    onPrevious = {},
                    onNext = {},
                    onGoToCurrent = {},
                )
            }
        }
        compose.waitForIdle()
    }

    private fun liveRegionOf(text: String) = compose.onNodeWithText(text).fetchSemanticsNode()
        .config.getOrNull(SemanticsProperties.LiveRegion)

    @Test
    fun aPeriodScreenAnnouncesTheTitle() {
        setBar(announcesSubtitle = false)
        assertNotNull(liveRegionOf(TITLE))
        assertNull(liveRegionOf(SUBTITLE))
    }

    @Test
    fun aMetricDetailAnnouncesTheSubtitle() {
        setBar(announcesSubtitle = true)
        assertNull(liveRegionOf(TITLE))
        assertNotNull(liveRegionOf(SUBTITLE))
    }

    private companion object {
        const val TITLE = "Stress"
        const val SUBTITLE = "Yesterday · 16 Dec"
    }
}
