// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.testing

import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import java.io.File
import java.util.Collections
import kotlin.concurrent.thread
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A test that draws the whole app has work on real threads, whose results reach the composition as
 * state. The screen may be composed and laid out only on the test's thread: a frame on the thread
 * that emits runs into the one the test draws ("performMeasureAndLayout called during measure
 * layout"). The v2 compose rule queues what an emission resumes until [settle] moves the clock; the
 * first one resumes it on the emitting thread.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class SettleTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun whatAnotherThreadEmitsIsDrawnOnTheTestsThread() {
        val values = MutableStateFlow(0)
        val composedOn = Collections.synchronizedSet(mutableSetOf<String>())
        val laidOutOn = Collections.synchronizedSet(mutableSetOf<String>())
        compose.mainClock.autoAdvance = false
        compose.setContent {
            val value by values.collectAsState()
            SideEffect { composedOn += Thread.currentThread().name }
            Text(
                "Value $value",
                Modifier.layout { measurable, constraints ->
                    laidOutOn += Thread.currentThread().name
                    val placeable = measurable.measure(constraints)
                    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
                },
            )
        }
        compose.settle(2)
        repeat(EMISSIONS) { i ->
            thread(name = "emitter") { values.value = i + 1 }.join()
            compose.settle(2)
        }
        val test = setOf(Thread.currentThread().name)
        assertEquals("composed", test, composedOn)
        assertEquals("laid out", test, laidOutOn)
        assertEquals("the last value is shown", true, compose.shows("Value $EMISSIONS"))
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
        const val EMISSIONS = 10
        const val FIRST_RULE = "import androidx.compose.ui.test.junit4.createAndroidComposeRule\n"
        val SETTLE = Regex("""import io\.github\.saltboard\.testing\.settle(Until)?\n""")
    }
}
