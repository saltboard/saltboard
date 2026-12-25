// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.testing

import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import java.io.File
import java.util.Collections
import kotlin.concurrent.thread
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A test that draws the whole app has work on real threads, whose results reach the composition as
 * state. What an emission resumes in the composition may run only on the test's thread. The first
 * compose rule resumes it on the emitting thread: the recomposer then asks for its frame there, and
 * when the test moves the clock past that frame before the coroutine is suspended, the emitting
 * thread draws the frame itself, into the one the test draws ("performMeasureAndLayout called during
 * measure layout"). The v2 rule queues it until [settle] moves the clock.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class SettleTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun whatAnotherThreadEmitsReachesTheCompositionOnTheTestsThread() {
        val values = MutableStateFlow(0)
        val collectedOn = Collections.synchronizedSet(mutableSetOf<Thread>())
        compose.mainClock.autoAdvance = false
        compose.setContent {
            val value by values.collectAsState()
            LaunchedEffect(Unit) { values.collect { collectedOn += Thread.currentThread() } }
            Text("Value $value")
        }
        compose.settle(2)
        thread { values.value = 1 }.join()
        compose.settle(2)
        assertEquals(setOf(Thread.currentThread()), collectedOn)
        assertTrue("the new value is shown", compose.shows("Value 1"))
    }

    @Test
    fun everyTestThatSettlesUsesTheRuleThatQueues() {
        val sources = listOf(File("src/test/kotlin"), File("app/src/test/kotlin"))
            .first { it.isDirectory }
        val wrong = sources.walkTopDown().filter { it.extension == "kt" }.filter { file ->
            val text = file.readText()
            FIRST_RULE in text && SETTLE.containsMatchIn(text)
        }
        assertEquals(emptyList<String>(), wrong.map { it.name }.toList())
    }

    private companion object {
        const val FIRST_RULE = "import androidx.compose.ui.test.junit4.createAndroidComposeRule\n"
        val SETTLE = Regex("""import io\.github\.saltboard\.testing\.settle(Until)?\n""")
    }
}
