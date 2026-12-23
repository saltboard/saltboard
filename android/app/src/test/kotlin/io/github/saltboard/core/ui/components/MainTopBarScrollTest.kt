// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.SaltboardTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The top bar and a scrolled list: at 200 % font on a phone the bar leaves with the content and is
 * back at the top; at 100 % and in a wide window it stays.
 */
@OptIn(ExperimentalMaterial3Api::class)
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "en-w360dp-h800dp-mdpi",
)
class MainTopBarScrollTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var scroll: TopAppBarScrollBehavior? = null

    private fun show() {
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                val behavior = rememberTopBarScroll()
                scroll = behavior
                Scaffold(
                    modifier = Modifier.scrollsTopBar(behavior),
                    topBar = {
                        SaltboardMainTopBar(
                            "Activities",
                            "Newest first",
                            Modifier.testTag(BAR),
                            onSettings = {},
                            scroll = behavior,
                        )
                    },
                ) { padding ->
                    LazyColumn(Modifier.fillMaxSize().padding(padding).testTag(LIST)) {
                        items(ROWS) { Text("$it", Modifier.fillMaxWidth().height(100.dp)) }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun barHeight() = compose.onNodeWithTag(BAR).fetchSemanticsNode().size.height

    @Test
    @Config(fontScale = 2f)
    fun largeTextLeavesWithTheContentAndComesBackAtTheTop() {
        show()
        val whole = barHeight()
        assertTrue("$whole dp", whole > 100)
        compose.onNodeWithTag(LIST).performTouchInput { swipeUp() }
        compose.waitForIdle()
        assertEquals(0, barHeight())
        repeat(3) { compose.onNodeWithTag(LIST).performTouchInput { swipeDown() } }
        compose.waitForIdle()
        assertEquals(whole, barHeight())
    }

    @Test
    @Config(fontScale = 2f)
    fun aJumpToTheTopShowsTheBar() {
        show()
        val whole = barHeight()
        compose.onNodeWithTag(LIST).performTouchInput { swipeUp() }
        compose.waitForIdle()
        compose.runOnIdle { checkNotNull(scroll).showBar() }
        compose.waitForIdle()
        assertEquals(whole, barHeight())
    }

    @Test
    fun regularTextStays() = assertStays()

    @Test
    @Config(fontScale = 2f, qualifiers = "en-w800dp-h360dp-land-mdpi")
    fun largeTextInAWideWindowStays() = assertStays()

    private fun assertStays() {
        show()
        val whole = barHeight()
        compose.onNodeWithTag(LIST).performTouchInput { swipeUp() }
        compose.waitForIdle()
        assertEquals(whole, barHeight())
    }

    private companion object {
        const val BAR = "bar"
        const val LIST = "list"
        const val ROWS = 40
    }
}
