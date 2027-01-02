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
import io.github.saltboard.qa.refreshShownPage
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

    /** Shows [case] and returns what is read on it. */
    fun show(case: SpokenCase): SpokenScreen {
        val screen = QaScreen.parse(case.screen)
        state = case.state
        val app = SyntheticApp(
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
        if (state.refreshes) refreshShownPage(compose)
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
        return readWhenStill()
    }

    /**
     * Puts TalkBack's focus on the stop of [step] on the [screen], double taps it or runs its
     * action, and returns what is said.
     */
    fun take(step: SpokenStep, screen: SpokenScreen): SpokenChange {
        val stop = checkNotNull(screen.stops.firstOrNull { step.on in it.spoken }) {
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
            checkNotNull(stop.node.actions.entries.firstOrNull { it.value == step.action }?.key) {
                "no action “${step.action}” at $stop"
            }
        }
        assertTrue("$step", provider.performAction(stop.node.id, action, null))
        val after = readWhenStill()
        val events = events().drop(sent)
        return SpokenChange(
            step = step,
            stop = before.focused ?: stop,
            before = before,
            after = after,
            changed = events.filter { it.eventType in CHANGES }.map(::sourceId).toSet(),
            messages = events.filter { it.eventType == MESSAGE }.map { it.text.joinToString() },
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

    private fun read() = SpokenScreen(ReaderTree(window().accessibilityNodeProvider).root())

    /** The window on top: of an open sheet, menu or dialog, TalkBack reads nothing behind it. */
    private fun window(): View {
        val root = compose.onAllNodes(isRoot()).fetchSemanticsNodes().last().root
        return (root as ViewRootForTest).view
    }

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

        fun sourceId(event: AccessibilityEvent): Int =
            (SOURCE_ID.invoke(event) as Long shr Int.SIZE_BITS).toInt()
    }
}

/**
 * What TalkBack says after [step], and what is then on the screen.
 *
 * @param stop the stop that was focused and tapped.
 * @param changed the ids of the nodes whose change the app reported to Android.
 * @param messages the one-off messages of the app.
 */
internal class SpokenChange(
    private val step: SpokenStep,
    private val stop: SpokenStop,
    private val before: SpokenScreen,
    val after: SpokenScreen,
    private val changed: Set<Int>,
    private val messages: List<String>,
) {
    private val sameWindow = before.root.id == after.root.id &&
        after.stops.any { now -> before.stops.any { it.node.id == now.node.id } }

    private val focusedNow = after.stops.firstOrNull { it.node.id == stop.node.id }

    /** The name that the focused stop has now, when the step changed it. */
    val newName: String? = focusedNow?.words
        ?.takeIf { it != stop.words && focusedNow.isReported() }

    /** What is said, in order: the focused stop first, as a phone did (#541). */
    val said: List<String> = listOfNotNull(
        newName?.let { "$it (the focused stop)" },
        focusedNow?.node?.state
            ?.takeIf { it != stop.node.state && focusedNow.isReported() }
            ?.let { "$it (the state of the focused stop)" },
    ) + after.stops.filter { Flag.Live in it.node && it !== focusedNow && it.isNews() }
        .map { it.spoken } + messages.map { "$it (a message)" }

    private fun SpokenStop.isReported() = node.all().any { it.id in changed }

    private fun SpokenStop.isNews() = isReported() &&
        before.stops.none { it.node.id == node.id && it.spoken == spoken }

    /** The part of a transcript about this step. */
    override fun toString(): String {
        val old = before.stops.map { "$it" }
        val new = after.stops.map { "$it" }
        val lines = if (sameWindow) {
            (old - new.toSet()).map { it.marked("- ") } +
                (new - old.toSet()).map { it.marked("+ ") }
        } else {
            listOf("A new window, with its stops:") + new
        }
        val focus = when {
            !sameWindow -> null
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

    private fun String.marked(mark: String) = mark + replace("\n", "\n" + " ".repeat(mark.length))
}
