// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import io.github.saltboard.R
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.FormatSymbols
import io.github.saltboard.navigation.SaltboardRoot
import java.nio.file.Files
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/**
 * On the four main screens every state of the data is said once, and nothing repeats it: the age
 * and "Offline" next to the source, a refresh in flight by the wavy bar, a failed one by the
 * snackbar, a screen without any data by its hint card or full-screen state. The whole app is drawn
 * as the QA job draws it; the pages next to the shown one do not count.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "en-rUS-w411dp-h914dp-mdpi",
)
class OneMessagePerStateTest(private val screen: String, private val state: String) {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun string(id: Int) = compose.activity.getString(id)

    @Test
    fun theStateIsSaidOnce() {
        val once = expected().associateWith { 1 }
        open()
        // The background work runs on real threads: a slow machine gets more time to load.
        repeat(MORE_ROUNDS) { if (said() != once) settle() }
        settle()
        val texts = shownNodes().map { node ->
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
                node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
                listOfNotNull(node.config.getOrNull(SemanticsProperties.ProgressBarRangeInfo))
        }.filter { it.isNotEmpty() }
        assertEquals("$screen in $state, on screen: $texts", once, said())
    }

    /** How often the page on screen says each message; those it does not say are left out. */
    private fun said(): Map<Message, Int> {
        val nodes = shownNodes()
        return Message.entries.associateWith { message -> nodes.count { says(it, message) } }
            .filterValues { it > 0 }
    }

    /** What the screens can say about the state of the data. */
    private enum class Message { Age, Offline, Refreshing, Failed, Busy, NoData, NoDataBusy }

    private fun expected(): List<Message> {
        // The list has no hint card: its full-screen state uses the snackbar's words.
        val list = screen == "activities"
        return when (QaState.parse(state)) {
            QaState.Loaded -> emptyList()

            QaState.Old -> listOf(Message.Age)

            // The list refreshes only when the app comes back to it.
            QaState.ColdStart -> listOfNotNull(Message.Age, Message.Refreshing.takeUnless { list })

            QaState.Offline -> listOf(Message.Offline)

            QaState.RefreshFailed -> listOf(Message.Age, Message.Failed)

            QaState.RefreshRateLimited -> listOf(Message.Age, Message.Busy)

            QaState.Failed -> listOf(if (list) Message.Failed else Message.NoData)

            QaState.RateLimited -> listOf(if (list) Message.Busy else Message.NoDataBusy)

            QaState.Loading -> error("nothing to say")
        }
    }

    private fun says(node: SemanticsNode, message: Message): Boolean {
        val texts = node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
            node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
        fun words(id: Int) = texts.any { string(id) in it }
        return when (message) {
            Message.Age -> texts.any { AGE.matches(it) }

            Message.Offline -> texts.any { it.contains("offline", ignoreCase = true) }

            Message.Refreshing ->
                node.config.getOrNull(SemanticsProperties.ProgressBarRangeInfo) ==
                    ProgressBarRangeInfo.Indeterminate

            Message.Failed -> words(R.string.error_refresh_failed)

            Message.Busy -> words(R.string.error_rate_limited)

            Message.NoData -> words(R.string.hint_failed_title)

            Message.NoDataBusy -> words(R.string.hint_rate_limited_title)
        }
    }

    /** The stops on the page on screen, each with everything it merges. */
    private fun shownNodes(): List<SemanticsNode> {
        val window = compose.onRoot().fetchSemanticsNode().boundsInRoot
        return compose.onAllNodes(SemanticsMatcher("any node") { true }).fetchSemanticsNodes()
            .filter { !it.boundsInRoot.intersect(window).isEmpty }
    }

    private fun open() {
        val qaScreen = QaScreen.parse(screen)
        val qaState = QaState.parse(state)
        val account =
            SyntheticAccount(QaDataSet.TypicalDay, LocalDateTime.now(), ZoneId.systemDefault())
        val container = QaContainer(
            compose.activity,
            SyntheticGarminRepository(account, qaState),
            Locale.US,
            signedIn = true,
            dir = Files.createTempDirectory("qa-prefs").toFile(),
        )
        runBlocking {
            container.applySettings(
                QaAppSettings.parse(""),
                ScreenshotRenderTest.startTab(qaScreen),
            )
        }
        AppLocale.load(container.appLanguage)
        FormatSymbols.load(compose.activity.resources)
        compose.mainClock.autoAdvance = false
        compose.setContent { SaltboardRoot(container, null) }
        repeat(2) { settle() }
        if (qaState.refreshes) refreshShownPage(compose)
    }

    /** As [ScreenshotRenderTest]: background work on real threads, the UI on the test's clock. */
    private fun settle() {
        repeat(SETTLE_STEPS) {
            Thread.sleep(STEP_MILLIS)
            ShadowLooper.idleMainLooper(STEP_MILLIS, TimeUnit.MILLISECONDS)
            compose.mainClock.advanceTimeBy(STEP_MILLIS)
            compose.waitForIdle()
        }
    }

    companion object {
        private const val SETTLE_STEPS = 20
        private const val MORE_ROUNDS = 8
        private const val STEP_MILLIS = 50L

        /** "as of 06:40", "as of Dec 21, 6:40 AM"; a card's "as of Nov 26" has no time. */
        private val AGE = Regex("as of .*\\d:\\d\\d.*")

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}_{1}")
        fun cases(): List<Array<Any>> =
            listOf("today", "week", "month", "activities").flatMap { screen ->
                (QaState.entries - QaState.Loading).map { arrayOf<Any>(screen, it.key) }
            }
    }
}
