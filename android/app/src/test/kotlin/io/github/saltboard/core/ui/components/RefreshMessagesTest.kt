// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import android.content.Context
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.saltboard.R
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.data.error.GarminException
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** A refresh that failed is said in one place, and heard once where no snackbar says it. */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "en-w360dp-h800dp-mdpi",
)
class RefreshMessagesTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val snackbar = SnackbarHostState()
    private var error by mutableStateOf<GarminException?>(null)
    private var offline by mutableStateOf(false)
    private var explained by mutableStateOf(false)
    private var retries = 0

    /** Whether the screen is the one shown; false while another page covers it. */
    private var onTop by mutableStateOf(true)
    private var joined by mutableStateOf(false)

    private val accessibility
        get() = shadowOf(
            compose.activity.getSystemService(Context.ACCESSIBILITY_SERVICE)
                as AccessibilityManager,
        )

    @Before
    fun turnTalkBackOn() {
        accessibility.setEnabled(true)
        accessibility.setTouchExplorationEnabled(true)
    }

    private fun show() {
        compose.runOnUiThread {
            compose.activity.setContent {
                SaltboardTheme(darkTheme = false, dynamicColor = false) {
                    if (onTop) {
                        if (joined) JoinedNotice()
                        RefreshMessages(error, offline, explained, snackbar, { retries++ })
                        SnackbarHost(snackbar)
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    /** Another message of the page, shown until it is dismissed. */
    @Composable
    private fun JoinedNotice() = LaunchedEffect(Unit) {
        snackbar.showSnackbar(JOINED, duration = SnackbarDuration.Indefinite)
        joined = false
    }

    /** A new activity over the same state, as a rotation makes it. */
    private fun rotate() {
        compose.activityRule.scenario.recreate()
        turnTalkBackOn()
        show()
    }

    private fun openAnotherPageAndReturn() {
        change { onTop = false }
        change { onTop = true }
    }

    private fun change(block: () -> Unit) {
        compose.runOnIdle(block)
        compose.waitForIdle()
    }

    private fun string(id: Int) = compose.activity.getString(id)

    private fun shown(): String? = snackbar.currentSnackbarData?.visuals?.message

    /** Every one-off announcement so far. */
    @Suppress("DEPRECATION") // The type of the events `announcePolitely` sends.
    private fun announced(): List<String> = accessibility.sentAccessibilityEvents
        .filter { it.eventType == AccessibilityEvent.TYPE_ANNOUNCEMENT }
        .map { it.text.joinToString() }

    @Test
    fun aServerErrorOverSavedDataIsASnackbarWithRetry() {
        show()
        change { error = GarminException.Http(500, "/x") }
        assertEquals(string(R.string.error_refresh_failed), shown())
        assertEquals(emptyList<String>(), announced())
        compose.onNodeWithText(string(R.string.action_retry)).performClick()
        compose.waitForIdle()
        assertEquals(1, retries)
    }

    @Test
    fun tooManyRequestsIsASnackbar() {
        show()
        change { error = GarminException.RateLimited(60) }
        assertEquals(string(R.string.error_rate_limited), shown())
    }

    @Test
    fun behindAHintCardAFailureIsOnlyHeard() {
        explained = true
        show()
        change { error = GarminException.Http(500, "/x") }
        assertNull(shown())
        assertEquals(listOf(string(R.string.error_refresh_failed)), announced())
    }

    @Test
    fun theConnectionLostAndBackIsHeardOnceEach() {
        show()
        change {
            offline = true
            error = GarminException.Network(IOException("offline"))
        }
        // The attribution line shows it for as long as it lasts.
        assertNull(shown())
        assertEquals(listOf(string(R.string.error_offline)), announced())
        change {
            offline = false
            error = null
        }
        val both = listOf(R.string.error_offline, R.string.freshness_online).map(::string)
        assertEquals(both, announced())
    }

    @Test
    fun aFailureIsNotSaidAgainWhenTheConnectionGoesAndComesBack() {
        show()
        change { error = GarminException.RateLimited(60) }
        change { snackbar.currentSnackbarData?.dismiss() }
        assertNull(shown())
        change { offline = true }
        assertNull(shown())
        change { offline = false }
        assertNull(shown())
    }

    @Test
    fun theConnectionBackIsNoFailedRefresh() {
        show()
        change {
            offline = true
            error = GarminException.Network(IOException("offline"))
        }
        // Another screen's request reached Garmin; this one's last refresh is still the lost one.
        change { offline = false }
        assertNull(shown())
    }

    @Test
    fun aScreenOpenedWithoutAConnectionAnnouncesNothing() {
        offline = true
        show()
        assertEquals(emptyList<String>(), announced())
    }

    @Test
    fun aLostRequestWithTheConnectionBackIsAFailedRefresh() {
        show()
        change { error = GarminException.Network(IOException("reset")) }
        assertEquals(string(R.string.error_refresh_failed), shown())
    }

    @Test
    fun aRotationDoesNotRepeatAFailure() {
        show()
        change { error = GarminException.Http(500, "/x") }
        assertEquals(string(R.string.error_refresh_failed), shown())
        rotate()
        assertNull(shown())
    }

    @Test
    fun aReturnDoesNotRepeatAFailure() {
        show()
        change { error = GarminException.Http(500, "/x") }
        assertEquals(string(R.string.error_refresh_failed), shown())
        openAnotherPageAndReturn()
        assertNull(shown())
    }

    @Test
    fun aReturnDoesNotRepeatWhatWasOnlyHeard() {
        explained = true
        show()
        change { error = GarminException.Http(500, "/x") }
        val once = listOf(string(R.string.error_refresh_failed))
        assertEquals(once, announced())
        openAnotherPageAndReturn()
        assertEquals(once, announced())
        // Nor does it become a snackbar once the card has gone.
        change { onTop = false }
        change {
            explained = false
            onTop = true
        }
        assertNull(shown())
    }

    /** The line said "Offline" when it happened; back online nothing new has failed. */
    @Test
    fun aReturnWithTheConnectionBackIsNoFailedRefresh() {
        show()
        change {
            offline = true
            error = GarminException.Network(IOException("offline"))
        }
        change { onTop = false }
        change {
            offline = false
            onTop = true
        }
        assertNull(shown())
    }

    @Test
    fun aNewFailureIsReportedAfterARotationAndAReturn() {
        show()
        change { error = GarminException.Http(500, "/x") }
        rotate()
        openAnotherPageAndReturn()
        assertNull(shown())
        // The next pull fails in the same way.
        change { error = null }
        change { error = GarminException.Http(500, "/x") }
        assertEquals(string(R.string.error_refresh_failed), shown())
    }

    /** A pull that is still running when the person leaves fails behind the other page. */
    @Test
    fun aFailureWhileAnotherPageIsOpenIsReportedOnReturn() {
        show()
        change { onTop = false }
        change { error = GarminException.Http(500, "/x") }
        assertNull(shown())
        change { onTop = true }
        assertEquals(string(R.string.error_refresh_failed), shown())
    }

    /** The snackbar waits its turn behind another one, so nobody has read it yet. */
    @Test
    fun aFailureThatWaitsBehindAnotherMessageIsReportedAfterARotation() {
        joined = true
        show()
        change { error = GarminException.Http(500, "/x") }
        assertEquals(JOINED, shown())
        rotate()
        assertEquals(JOINED, shown())
        change { snackbar.currentSnackbarData?.dismiss() }
        assertEquals(string(R.string.error_refresh_failed), shown())
        rotate()
        assertNull(shown())
    }

    /** Once its turn has come it was said, however short it was on the screen. */
    @Test
    fun aFailureThatHadItsTurnIsNotRepeated() {
        joined = true
        show()
        change { error = GarminException.Http(500, "/x") }
        change { snackbar.currentSnackbarData?.dismiss() }
        assertEquals(string(R.string.error_refresh_failed), shown())
        openAnotherPageAndReturn()
        assertNull(shown())
    }

    private companion object {
        const val JOINED = "Joined"
    }
}
