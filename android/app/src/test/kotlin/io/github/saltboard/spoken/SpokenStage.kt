// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.spoken

import android.accessibilityservice.AccessibilityServiceInfo
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityRecord
import androidx.activity.ComponentActivity
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import io.github.saltboard.R
import io.github.saltboard.navigation.SaltboardRoot
import io.github.saltboard.qa.QaCompositionChoice
import io.github.saltboard.qa.QaFullScreenMap
import io.github.saltboard.qa.QaLapSelector
import io.github.saltboard.qa.QaMaps
import io.github.saltboard.qa.QaRequest
import io.github.saltboard.qa.QaScreen
import io.github.saltboard.qa.QaSettingsQuestion
import io.github.saltboard.qa.QaState
import io.github.saltboard.qa.ScreenshotRenderTest
import io.github.saltboard.qa.SyntheticApp
import io.github.saltboard.qa.prepare
import io.github.saltboard.spoken.ReaderNode.Flag
import io.github.saltboard.testing.settle
import io.github.saltboard.testing.settleUntil
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.rules.ExternalResource
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/**
 * A phone whose screen reader is on, before the app starts: Compose computes the order of the stops
 * and sends its events only then.
 */
internal class ScreenReaderRule : ExternalResource() {
    override fun before() = with(shadowOf(accessibilityManager())) {
        val reader = AccessibilityServiceInfo().apply {
            feedbackType = AccessibilityServiceInfo.FEEDBACK_SPOKEN
        }
        setEnabledAccessibilityServiceList(listOf(reader))
        setEnabled(true)
        setTouchExplorationEnabled(true)
    }
}

private fun accessibilityManager(): AccessibilityManager =
    RuntimeEnvironment.getApplication().getSystemService(AccessibilityManager::class.java)

/**
 * Shows a screen of the app as the QA job does, with the same synthetic data, and works it as
 * TalkBack does: it reads the nodes that Android gets, and taps through them.
 */
internal class SpokenStage(
    private val compose: AndroidComposeTestRule<*, ComponentActivity>,
    private val language: String,
) {
    private lateinit var state: QaState
    private lateinit var app: SyntheticApp

    /** The one-off messages of the app while the screen of [show] opened. */
    lateinit var firstMessages: List<String>
        private set

    /** Shows [case] and returns what is read on it. */
    fun show(case: SpokenCase): SpokenScreen {
        val screen = QaScreen.parse(case.screen)
        state = case.state
        app = SyntheticApp(
            compose.activity,
            case.dataSet,
            case.state,
            phone = QaRequest.systemLocale(language),
            signedIn = screen.kind != QaScreen.Kind.Login,
        )
        app.applySettings(ScreenshotRenderTest.start(screen), case.settings)
        runBlocking { app.container.prepare(screen.kind, app.account, case.joined) }
        val route = ScreenshotRenderTest.launchRoute(screen, app.account)
        compose.mainClock.autoAdvance = false
        compose.setContent { QaMaps { SaltboardRoot(app.container, route) } }
        settle(LOAD_STEPS)
        screen.lap?.let { QaLapSelector(compose, ::settle).select(it) }
        screen.composition?.let {
            QaCompositionChoice(compose, compose.activity, ::settle).choose(it)
        }
        if (screen.kind == QaScreen.Kind.ActivityMap) {
            QaFullScreenMap(compose, compose.activity.getString(R.string.act_open_map), ::settle)
                .openTurned()
        }
        QaSettingsQuestion.SCREENS[screen.kind]?.let {
            QaSettingsQuestion(compose, ::settle).open(it)
        }
        return readWhenStill().also { firstMessages = messages(events()) }
    }

    /** Takes [step] on the [screen] and returns what is said. */
    fun take(step: SpokenStep, screen: SpokenScreen): SpokenChange = when (step) {
        is Tap -> tap(step, screen)

        ConnectionLost -> {
            val sent = events().size
            app.repository.loseConnection()
            change(step, null, screen, sent)
        }
    }

    /**
     * Puts TalkBack's focus on the stop of [step] on the [screen] and double taps it or runs its
     * action.
     */
    private fun tap(step: Tap, screen: SpokenScreen): SpokenChange {
        val stop = checkNotNull(step.find(screen.stops)) {
            "no stop with “${step.on}”:\n${screen.stops.joinToString("\n")}"
        }
        val provider = window().accessibilityNodeProvider
        provider.performAction(
            stop.node.id,
            AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS,
            null,
        )
        settle(1)
        val before = readWhenStill()
        val sent = events().size
        val action = if (step.action == null) {
            AccessibilityNodeInfo.ACTION_CLICK
        } else {
            stop.node.actions.entries.first { it.value == step.action }.key
        }
        assertTrue("$step", provider.performAction(stop.node.id, action, null))
        return change(step, before.focused ?: stop, before, sent)
    }

    /** What is said since the first [sent] events, and the screen once it is still. */
    private fun change(
        step: SpokenStep,
        stop: SpokenStop?,
        before: SpokenScreen,
        sent: Int,
    ): SpokenChange {
        val after = readWhenStill()
        val events = events().drop(sent)
        return SpokenChange(
            step = step,
            stop = stop,
            before = before,
            after = after,
            changed = events.filter { it.eventType in CHANGES }.map(::sourceId).toSet(),
            messages = messages(events),
        )
    }

    /** Lets the app work on for [steps] steps, and until nothing loads where the data is there. */
    private fun settle(steps: Int) {
        if (state in WITHOUT_DATA) return compose.settle(steps)
        val loading = compose.activity.getString(R.string.metric_loading_value)
        val loads = SemanticsMatcher("loads") { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
                .any { it.endsWith(loading) }
        }
        compose.settleUntil(steps, "the page, loaded") {
            compose.onAllNodes(loads, useUnmergedTree = true).fetchSemanticsNodes().isEmpty()
        }
    }

    /** The screen once it reads the same [STILL] times in a row. */
    private fun readWhenStill(): SpokenScreen {
        settle(CHANGE_STEPS)
        var last = read()
        var same = 1
        repeat(MOST_READS) {
            if (same == STILL) return last
            settle(STEPS_BETWEEN)
            val next = read()
            same = if (next.stops.map { "$it" } == last.stops.map { "$it" }) same + 1 else 1
            last = next
        }
        error("the screen does not come to rest:\n${last.stops.joinToString("\n")}")
    }

    private fun read(): SpokenScreen {
        val view = window()
        val tree = ReaderTree(view.accessibilityNodeProvider, view.width)
        return SpokenScreen(tree.root(), windows().size)
    }

    /** The window on top: of an open sheet, menu or dialog, TalkBack reads nothing behind it. */
    private fun window(): View = (windows().last().root as ViewRootForTest).view

    private fun windows(): List<SemanticsNode> = compose.onAllNodes(isRoot()).fetchSemanticsNodes()

    private fun events(): List<AccessibilityEvent> =
        shadowOf(accessibilityManager()).sentAccessibilityEvents

    private companion object {
        /** Steps of 50 ms for the page to load, and for a change to arrive. */
        const val LOAD_STEPS = 30
        const val CHANGE_STEPS = 12
        const val STEPS_BETWEEN = 3
        const val STILL = 3
        const val MOST_READS = 60

        /** The states in which cards load for ever, or have nothing to load. */
        val WITHOUT_DATA = setOf(QaState.Loading, QaState.Failed, QaState.RateLimited)

        val CHANGES = setOf(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED)

        @Suppress("DEPRECATION") // The type of the events `announcePolitely` sends.
        const val MESSAGE = AccessibilityEvent.TYPE_ANNOUNCEMENT

        /** `AccessibilityRecord.getSourceNodeId`, which apps cannot call. */
        private val SOURCE_ID = AccessibilityRecord::class.java.getMethod("getSourceNodeId")

        fun messages(events: List<AccessibilityEvent>): List<String> =
            events.filter { it.eventType == MESSAGE }.map { plain(it.text.joinToString()) }

        fun sourceId(event: AccessibilityEvent): Int =
            (SOURCE_ID.invoke(event) as Long shr Int.SIZE_BITS).toInt()
    }
}

/**
 * What TalkBack says after [step], and what is then on the screen.
 *
 * @param stop the stop that was focused and tapped, if any.
 * @param changed the ids of the nodes whose change the app reported to Android.
 * @param messages the one-off messages of the app.
 */
internal class SpokenChange(
    private val step: SpokenStep,
    private val stop: SpokenStop?,
    private val before: SpokenScreen,
    private val after: SpokenScreen,
    private val changed: Set<Int>,
    private val messages: List<String>,
) {
    private val sameWindow = before.windows == after.windows

    private val focusedNow = after.stops.firstOrNull { it.node.id == stop?.node?.id }

    /** The screen to read on: null when a window closed and the one behind it is there again. */
    val shown: SpokenScreen? = after.takeIf { it.windows >= before.windows }

    /** The focused stop, when the step gave it a new name. */
    val renamed: SpokenStop? =
        focusedNow?.takeIf { it.words != stop?.words && it.isReported() }

    /** What is said, in order: the focused stop first, as a phone did (#541). */
    val said: List<String> = listOfNotNull(
        renamed?.let { "${it.words} (the focused stop)" },
        focusedNow?.node?.state
            ?.takeIf { it != stop?.node?.state && focusedNow.isReported() }
            ?.let { "$it (the state of the focused stop)" },
    ) + after.live.filter { (id, text) -> id != stop?.node?.id && before.live[id] != text }
        .filter { (id, _) -> after.root.all().first { it.id == id }.isReported() }
        .map { it.value } + messages.map { "$it (a message)" }

    private fun SpokenStop.isReported() = node.isReported()

    private fun ReaderNode.isReported() = all().any { it.id in changed }

    /** The part of a transcript about this step; "+" marks the stops that are new or changed. */
    override fun toString(): String {
        val new = after.stops.map { "$it" }
        val lines = when {
            sameWindow ->
                (new - before.stops.map { "$it" }.toSet()).map { "+ " + it.replace("\n", "\n  ") }

            after.windows < before.windows -> listOf("The window has closed.")

            else -> listOf("In a new window:") + new
        }
        val focus = when {
            // TalkBack chooses a stop of a new window by itself.
            stop == null || !sameWindow -> null

            focusedNow == null || Flag.Focused !in focusedNow.node -> "Focus: lost"

            else -> "Focus: stays on “${focusedNow.spoken}”"
        }
        return (
            listOfNotNull(
                "== $step ==",
                "Said: " + if (said.isEmpty()) "nothing" else said.joinToString("\n      "),
                focus,
            ) + lines
            ).joinToString("\n")
    }
}
