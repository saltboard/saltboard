// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.testing

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import java.util.concurrent.TimeUnit
import org.robolectric.shadows.ShadowLooper

/** What one step moves the test's clock and the main looper on. */
private const val STEP_MILLIS = 50L

/** What one step gives the work on real threads. */
private const val REAL_STEP_MILLIS = 10L

/** How long [settleUntil] waits in real time: far beyond what a busy CI runner needs. */
private const val TIMEOUT_SECONDS = 60L

/**
 * Lets the whole app under test work for [steps] steps: the UI moves on the test's clock, 50 ms a
 * step, which only moves here (`mainClock.autoAdvance` is off), so endless animations (skeletons,
 * the refresh bar) never keep the test busy. Work on real threads (DataStore, the ViewModels'
 * models) gets a moment of real time a step, which promises nothing: a test that needs its result
 * waits for it with [settleUntil].
 */
fun ComposeTestRule.settle(steps: Int) = repeat(steps) {
    Thread.sleep(REAL_STEP_MILLIS)
    ShadowLooper.idleMainLooper(STEP_MILLIS, TimeUnit.MILLISECONDS)
    mainClock.advanceTimeBy(STEP_MILLIS)
    waitForIdle()
}

/**
 * [settle]s for [steps] steps, then on until [condition] holds, however long the real threads
 * take. Fails with [expected], what the screen should show, when it does not within a minute.
 */
fun ComposeTestRule.settleUntil(steps: Int, expected: String, condition: () -> Boolean) {
    settle(steps)
    val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(TIMEOUT_SECONDS)
    val began = System.nanoTime()
    var extra = 0
    while (!condition()) {
        extra++
        if (System.nanoTime() > deadline) {
            throw AssertionError("Not within $TIMEOUT_SECONDS s: $expected")
        }
        settle(1)
    }
    java.io.File("/tmp/diag.txt").appendText(
        "DIAG steps=$steps extra=$extra ms=${(System.nanoTime() - began) / 1_000_000} $expected\n",
    )
}

/** Whether a node has [text], or holds it with [substring]; on the screen or scrolled off it. */
fun ComposeTestRule.shows(text: String, substring: Boolean = false): Boolean =
    onAllNodes(hasText(text, substring = substring), useUnmergedTree = true)
        .fetchSemanticsNodes()
        .isNotEmpty()

/**
 * Whether a card or value still loads, by what TalkBack reads for it in English: "Loading sleep"
 * (`Modifier.loadingCard`) or "Sleep, loading" (a metric detail's hero).
 */
fun ComposeTestRule.showsLoading(): Boolean = onAllNodes(
    SemanticsMatcher("loads") { node ->
        node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
            .any { it.startsWith("Loading ") || it.endsWith(", loading") }
    },
    useUnmergedTree = true,
).fetchSemanticsNodes().isNotEmpty()
