// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.session

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivityType
import io.github.saltboard.feature.activities.ActivityRow
import io.github.saltboard.feature.activities.BADGE_MIDDLE
import io.github.saltboard.testing.FakeAppLanguage
import io.github.saltboard.testing.talkBackText
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The offer to join sessions and the row of joined ones, as seen and as TalkBack reads them. */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [35],
    qualifiers = "en-rUS-w360dp-h800dp-mdpi",
    application = android.app.Application::class,
)
class SessionOfferTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val taps = mutableListOf<String>()

    @Before
    fun setUp() {
        AppLocale.load(FakeAppLanguage(system = listOf("en-US")))
    }

    @After
    fun tearDown() {
        AppLocale.unload()
    }

    private fun session(id: Long) = ActivityListItem(
        activityId = id,
        activityType = ActivityType(typeKey = "wakesurfing"),
        startTimeLocal = "2031-03-05 08:00:00",
        duration = 2_400.0,
        distance = 6_000.0,
    )

    private fun show(
        fontScale: Float = 1f,
        count: Int = 2,
        breakSeconds: Double? = 1_790.0,
        parts: Int = 1,
    ) = compose.setContent {
        val density = Density(LocalDensity.current.density, fontScale)
        CompositionLocalProvider(LocalDensity provides density) {
            SaltboardTheme(dynamicColor = false) {
                Column {
                    ActivityRow(session(2), onClick = {}, parts = parts)
                    ConnectedSessionOffer(
                        "wakesurfing",
                        count,
                        breakSeconds,
                        onJoin = { taps += "join" },
                        onKeepApart = { taps += "apart" },
                        lineStart = BADGE_MIDDLE,
                    )
                    ActivityRow(session(1), onClick = {})
                }
            }
        }
    }

    @Test
    fun theOfferIsReadBetweenItsRowsWithAStopForEachButton() {
        show()
        val read = compose.onRoot(useUnmergedTree = true).fetchSemanticsNode().talkBackText()
        val order = listOf(
            "40 minutes",
            "2 wakesurf sessions, 30 minutes apart",
            "Keep separate",
            "Join",
        ).map { read.indexOf(it) }
        assertTrue("$order in $read", order.all { it >= 0 } && order == order.sorted())
        assertTrue(read, read.lastIndexOf("40 minutes") > order.last())
        compose.onNodeWithText("Join").performClick()
        compose.onNodeWithText("Keep separate").performClick()
        assertEquals(listOf("join", "apart"), taps)
    }

    @Test
    fun threeSessionsAreInARow() {
        show(count = 3, breakSeconds = null)
        compose.onNodeWithContentDescription("3 wakesurf sessions in a row").assertExists()
    }

    @Test
    fun atALargeFontTheButtonsTakeALineEach() {
        show(fontScale = 2f)
        val apart = compose.onNodeWithText("Keep separate").getUnclippedBoundsInRoot()
        val join = compose.onNodeWithText("Join").getUnclippedBoundsInRoot()
        assertTrue("$join under $apart", join.top >= apart.bottom)
    }

    @Test
    fun aJoinedRowSaysHowManyPartsItHas() {
        show(parts = 2)
        val read = compose.onRoot(useUnmergedTree = true).fetchSemanticsNode().talkBackText()
        assertEquals(read, 1, Regex("2 parts").findAll(read).count())
    }

    @Test
    fun aBreakIsRoundedUpToWholeMinutes() {
        assertEquals(listOf(1, 1, 2, 30), listOf(0.0, 60.0, 61.0, 1_790.0).map(::breakMinutes))
    }
}
