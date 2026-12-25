// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.components.SaltboardPeriodPager
import io.github.saltboard.core.ui.theme.SaltboardTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A [ConnectedChoiceRow] on a page of the metric detail's day pager (docs/ux-metric-detail.md,
 * "Gestures on one page"): a group that scrolls keeps its drag, also when pulled past its end and
 * with "Remove animations", so the day stays; a group that shares the row lets the drag page the
 * day.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "w400dp-h800dp-mdpi",
)
class ConnectedChoiceRowPagingTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var page by mutableIntStateOf(0)
    private val settled = mutableListOf<Int>()

    private fun setPager() {
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                SaltboardPeriodPager(
                    page = page,
                    pageCount = PAGES,
                    onSettle = {
                        settled += it
                        // As the screens do: the period they show is the reported one.
                        page = it
                    },
                    modifier = Modifier.size(400.dp, 300.dp),
                ) { index ->
                    Column(Modifier.fillMaxSize()) {
                        Column(Modifier.fillMaxWidth().testTag("$SCROLLING-$index")) {
                            ConnectedChoiceRow(LONG, LONG.first(), { it }, {})
                        }
                        Column(Modifier.fillMaxWidth().testTag("$SHARED-$index")) {
                            ConnectedChoiceRow(SHORT, SHORT.first(), { it }, {})
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        // The long group scrolls: its last button ends past the end of the 400 dp row (mdpi).
        val lastEnd = compose.onAllNodesWithText(LONG.last(), useUnmergedTree = true)
            .fetchSemanticsNodes()
            .maxOf { it.positionInRoot.x + it.size.width }
        assertTrue("the long group scrolls: its end is at $lastEnd px", lastEnd > 400f)
    }

    /** Swipes right (towards the older day) across the group tagged [tag] on the shown page. */
    private fun swipeAcross(tag: String) {
        compose.onNodeWithTag("$tag-0").performTouchInput { swipeRight() }
        compose.waitForIdle()
    }

    @Test
    fun aDragPastTheStartOfAScrollingGroupKeepsTheDay() {
        setPager()
        swipeAcross(SCROLLING)
        assertEquals(listOf(0), settled)
    }

    @Test
    fun aDragPastTheStartOfAScrollingGroupKeepsTheDayWithoutAnimations() {
        val resolver = compose.activity.contentResolver
        Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        try {
            setPager()
            swipeAcross(SCROLLING)
            assertEquals(listOf(0), settled)
        } finally {
            Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        }
    }

    @Test
    fun aDragOnAGroupThatSharesTheRowPagesTheDay() {
        setPager()
        swipeAcross(SHARED)
        assertEquals(listOf(0, 1), settled)
    }

    private companion object {
        const val PAGES = 3
        const val SCROLLING = "scrolling"
        const val SHARED = "shared"

        /** Words too long for a quarter of the row: the group scrolls. */
        val LONG = listOf(
            "Nachtladungsbereich",
            "Tagesbereichsansicht",
            "Körperwasseranteil",
            "Muskelmasseanteil",
        )

        /** Short words: the group shares the row. */
        val SHORT = listOf("A", "B")
    }
}
