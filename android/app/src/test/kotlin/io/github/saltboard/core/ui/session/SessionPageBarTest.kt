// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.session

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.ui.theme.SaltboardLook
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.testing.wholeBounds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The cards of a [SessionPage] and the bar under "Share": with translucent bars the page runs on
 * behind it, and in both looks the last card ends 16 dp above it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = "w360dp-h640dp-mdpi",
    application = android.app.Application::class,
)
class SessionPageBarTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var look by mutableStateOf(SaltboardLook.TranslucentBars)

    @Test
    fun theLastCardEndsAboveTheBar() = checkEnd()

    @Test
    @Config(fontScale = 2f)
    fun theLastCardEndsAboveTheBarWithLargeText() = checkEnd()

    @Test
    @Config(qualifiers = "w1280dp-h800dp-mdpi")
    fun theButtonIsAsWideAsThePageOnAWideWindow() {
        checkEnd()
        assertEquals(SESSION_PAGE_WIDTH.value, share().width, SLACK)
    }

    private fun checkEnd() {
        compose.setContent {
            SaltboardTheme(dynamicColor = false, look = look) {
                SessionPage(
                    bar = SessionPageBar("Run", subtitle = null, onBack = {}, menu = null),
                    load = SessionPageLoad(
                        isRefreshing = false,
                        revalidating = false,
                        onRefresh = {},
                    ),
                    onShare = {},
                    snackbar = remember { SnackbarHostState() },
                ) {
                    repeat(CARDS) {
                        Box(Modifier.testTag("card$it").fillMaxWidth().height(200.dp))
                    }
                }
            }
        }
        val window = compose.onRoot().fetchSemanticsNode().boundsInRoot
        for (shown in SaltboardLook.entries) {
            look = shown
            compose.waitForIdle()
            val barTop = share().top - MARGIN
            assertTrue("$shown: $barTop", barTop < window.bottom - MARGIN)
            val page = compose.onNode(PAGE).fetchSemanticsNode().wholeBounds
            val end = if (shown.isTranslucentBars) window.bottom else barTop
            assertEquals("$shown: the page", end, page.bottom, SLACK)
            compose.onNode(PAGE).performSemanticsAction(SemanticsActions.ScrollBy) {
                val _ = it(0f, FAR)
            }
            compose.waitForIdle()
            val last = compose.onNodeWithTag("card${CARDS - 1}").fetchSemanticsNode().wholeBounds
            assertEquals("$shown: the last card", barTop - MARGIN, last.bottom, SLACK)
        }
    }

    private fun share() = compose
        .onNode(hasText(compose.activity.getString(R.string.share_action)))
        .fetchSemanticsNode().wholeBounds

    private companion object {
        const val CARDS = 8
        const val MARGIN = 16f
        const val FAR = 10_000f
        const val SLACK = 1f
        val PAGE = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
    }
}
