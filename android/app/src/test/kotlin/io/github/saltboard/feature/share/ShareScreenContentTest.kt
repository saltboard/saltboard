// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import io.github.saltboard.core.metric.SessionSport
import io.github.saltboard.core.ui.art.ScenePlace
import io.github.saltboard.core.ui.art.SceneSetting
import io.github.saltboard.core.ui.session.SessionMetric
import io.github.saltboard.core.ui.session.SessionMetricKind
import io.github.saltboard.core.ui.theme.SaltboardTheme
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** [ShareScreenContent] from a fixed state, without a ViewModel (#17). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class ShareScreenContentTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun anActivityThatFailedToLoadSaysSoAndCloses() {
        var closes = 0
        compose.setContent {
            SaltboardTheme(dynamicColor = false) {
                ShareScreenContent(
                    state = ShareUiState(failed = true),
                    actions = ShareActions(),
                    onClose = { closes++ },
                )
            }
        }

        compose.onNodeWithText("Couldn't load this activity.").assertExists()
        compose.onNodeWithContentDescription("Close").performClick()
        assertEquals(1, closes)
    }

    /**
     * The row offers what the sport has, and "Surf mode" stands beside the automatic place only.
     */
    @Test
    fun aRunChoosesItsPlaceAndTennisItsOwn() {
        var state by mutableStateOf(shareState("running"))
        var place by mutableStateOf<ScenePlace?>(null)
        compose.setContent {
            SaltboardTheme(dynamicColor = false) {
                ShareScreenContent(
                    state = state,
                    actions = ShareActions(onPlace = { place = it }),
                    onClose = {},
                    place = place,
                )
            }
        }
        fun chip(name: String) = compose.onNodeWithTag(PLACE_CHIP_TAG + name)
        chip("").assertIsSelected()
        compose.onNodeWithText("Surf mode").assertExists()
        chip("City").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(ScenePlace.City, place)
        chip("City").assertIsSelected()
        chip("").assertIsNotSelected()
        compose.onNodeWithText("Surf mode").assertDoesNotExist()
        chip("").performSemanticsAction(SemanticsActions.OnClick)
        assertNull(place)
        compose.onNodeWithText("Surf mode").assertExists()

        state = shareState("tennis")
        chip("Park").assertExists()
        chip("Forest").assertDoesNotExist()
        // A choice that the sport or its season does not have leaves the automatic place selected.
        place = ScenePlace.Forest
        chip("").assertIsSelected()
        compose.onNodeWithText("Surf mode").assertExists()
        state = shareState("inline_skating")
        chip("Forest").assertIsSelected()
        state = shareState("inline_skating", SceneSetting.Winter)
        chip("Forest").assertDoesNotExist()
        chip("").assertIsSelected()
        state = shareState("yoga")
        chip("").assertDoesNotExist()
        compose.onNodeWithText("Scene").assertDoesNotExist()
    }

    @Test
    fun aSavedImageIsReportedOnce() = assertReportedOnce(ShareExport.Saved, "Saved to Photos")

    @Test
    fun aFailedImageIsReportedOnce() =
        assertReportedOnce(ShareExport.Failed, "Couldn't create the image")

    /** [export] shows [message] once, and the screen says once that it has reported it. */
    private fun assertReportedOnce(export: ShareExport, message: String) {
        var state by mutableStateOf(shareState("running").copy(export = export))
        var handled = 0
        compose.setContent {
            SaltboardTheme(dynamicColor = false) {
                ShareScreenContent(
                    state = state,
                    // As the ViewModel does.
                    actions = ShareActions(
                        onExportHandled = {
                            handled++
                            state = state.copy(export = ShareExport.Idle)
                        },
                    ),
                    onClose = {},
                )
            }
        }
        compose.onNodeWithText(message).assertExists()
        // The message is gone, and a second one would be there now.
        compose.mainClock.advanceTimeBy(SNACKBAR_AND_A_HALF_MILLIS)
        compose.onNodeWithText(message).assertDoesNotExist()
        assertEquals(1, handled)
    }

    @Test
    fun theChosenPlaceOutlivesTheProcessButNotTheActivity() {
        var activityId by mutableStateOf(1L)
        var place by mutableStateOf<ScenePlace?>(null)
        var choose: (ScenePlace?) -> Unit = {}
        val tester = StateRestorationTester(compose)
        tester.setContent {
            val chosen = rememberSharePlace(activityId)
            choose = { chosen.value = it }
            place = chosen.value
        }
        compose.runOnIdle { choose(ScenePlace.Forest) }
        tester.emulateSavedInstanceStateRestore()
        compose.runOnIdle { assertEquals(ScenePlace.Forest, place) }
        activityId = 2L
        compose.runOnIdle { assertNull(place) }
    }

    /** A synthetic activity of [typeKey] in [setting], by day and without a track. */
    private fun shareState(typeKey: String, setting: SceneSetting = SceneSetting.Countryside) =
        ShareUiState(
            content = ShareContent(
                name = null,
                typeKey = typeKey,
                sport = SessionSport.of(typeKey),
                date = LocalDate.of(2026, 7, 5),
                place = null,
                hero = SessionMetric(SessionMetricKind.Distance, "8.04", "km"),
                metrics = emptyList(),
                tracks = emptyList(),
                runStarts = emptyList(),
                deviceModel = null,
                notFromGarmin = false,
                sweatMl = null,
                sceneSetting = setting,
            ),
        )

    /**
     * The text that goes with the image names the sport; the activity's own name only on request.
     */
    @Test
    fun theTextWithTheImageNamesTheSport() {
        val content = ShareContent(
            name = "Evening with friends",
            typeKey = "running",
            sport = SessionSport.of("running"),
            date = LocalDate.of(2026, 12, 5),
            place = null,
            hero = SessionMetric(SessionMetricKind.Distance, "8.04", "km"),
            metrics = emptyList(),
            tracks = emptyList(),
            runStarts = emptyList(),
            deviceModel = null,
            notFromGarmin = false,
            sweatMl = null,
        )
        val texts = mutableListOf<String>()
        compose.setContent {
            texts += shareSummary(content, showName = false)
            texts += shareSummary(content, showName = true)
            texts += shareSummary(content.copy(name = "Max"), showName = true)
        }
        compose.waitForIdle()
        assertTrue("$texts", texts[0].startsWith("Run, 8.04 km"))
        assertTrue("$texts", texts[1].startsWith("Evening with friends, 8.04 km"))
        // A name is no short label.
        assertTrue("$texts", texts[2].startsWith("Max, 8.04 km"))
    }

    private companion object {
        /** A short snackbar stays for 4 s. */
        const val SNACKBAR_AND_A_HALF_MILLIS = 6_000L
    }
}
