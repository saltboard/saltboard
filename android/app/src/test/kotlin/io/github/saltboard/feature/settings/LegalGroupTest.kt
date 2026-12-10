// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.saltboard.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Settings → Data and privacy on Robolectric: the "Full privacy policy" link sits right under the
 * Privacy text, is one action whose label and hint TalkBack reads together, and calls its own
 * callback; the text rows are not actions.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31], application = android.app.Application::class)
class LegalGroupTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var policy = 0
    private var connect = 0
    private var licenses = 0

    private fun string(id: Int): String = RuntimeEnvironment.getApplication().getString(id)

    private fun showGroup() {
        compose.setContent {
            MaterialTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    LegalGroup(
                        onOpenPrivacyPolicy = { policy++ },
                        onOpenConnect = { connect++ },
                        onOpenLicenses = { licenses++ },
                    )
                }
            }
        }
    }

    @Test
    fun privacyPolicyLinkIsOneActionWithLabelAndHint() {
        showGroup()
        val label = hasText(string(R.string.settings_privacy_policy))
        val hint = hasText(string(R.string.settings_privacy_policy_hint))
        compose.onNode(label and hint and hasClickAction()).assertExists()
    }

    @Test
    fun privacyPolicyLinkOpensOnlyThePolicy() {
        showGroup()
        compose.onNodeWithText(string(R.string.settings_privacy_policy))
            .performScrollTo()
            .assertHasClickAction()
            .performClick()
        assertEquals(1, policy)
        assertEquals(0, connect)
        assertEquals(0, licenses)
    }

    @Test
    fun privacyPolicyLinkSitsBetweenThePrivacyTextAndTheTrademarks() {
        showGroup()
        val privacy = compose.onNodeWithText(string(R.string.settings_privacy_text))
            .getBoundsInRoot()
        val link = compose.onNodeWithText(string(R.string.settings_privacy_policy))
            .getBoundsInRoot()
        val trademarks = compose.onNodeWithText(string(R.string.settings_trademarks_title))
            .getBoundsInRoot()
        assertTrue(privacy.bottom <= link.top)
        assertTrue(link.bottom <= trademarks.top)
    }

    @Test
    fun textRowsAreNotActions() {
        showGroup()
        compose.onNodeWithText(string(R.string.settings_privacy_text)).assertHasNoClickAction()
        compose.onNodeWithText(string(R.string.settings_unofficial_text)).assertHasNoClickAction()
    }

    @Test
    fun theOtherLinksKeepTheirOwnActions() {
        showGroup()
        compose.onNodeWithText(string(R.string.settings_open_connect))
            .performScrollTo()
            .performClick()
        compose.onNodeWithText(string(R.string.settings_licenses))
            .performScrollTo()
            .performClick()
        assertEquals(0, policy)
        assertEquals(1, connect)
        assertEquals(1, licenses)
    }

    @Test
    @Config(qualifiers = "ar")
    fun arabicShowsTheArabicLink() {
        showGroup()
        compose.onNodeWithText("سياسة الخصوصية الكاملة").assertHasClickAction()
        compose.onNodeWithText("التفاصيل وتاريخ آخر تغيير. يفتح GitHub.").assertExists()
    }
}
