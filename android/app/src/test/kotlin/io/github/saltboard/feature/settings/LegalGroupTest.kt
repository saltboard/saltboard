// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import android.net.Uri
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
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.saltboard.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Settings → Data and privacy on Robolectric: the "Full privacy policy" link sits right under the
 * privacy rows, is one action whose label and hint TalkBack reads together, and opens
 * `PRIVACY.md` in the browser; each text row is one TalkBack node and not an action.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31], application = android.app.Application::class)
class LegalGroupTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var connect = 0
    private var licenses = 0

    private fun string(id: Int): String = RuntimeEnvironment.getApplication().getString(id)

    private fun showGroup() {
        compose.setContent {
            MaterialTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    LegalGroup(onOpenConnect = { connect++ }, onOpenLicenses = { licenses++ })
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
    fun privacyPolicyLinkOpensPrivacyMdInTheBrowser() {
        showGroup()
        compose.onNodeWithText(string(R.string.settings_privacy_policy))
            .performScrollTo()
            .assertHasClickAction()
            .performClick()
        compose.waitForIdle()
        val started = shadowOf(compose.activity).nextStartedActivity
        assertEquals(Uri.parse(AboutLinks.PRIVACY_POLICY_URL), started.data)
        assertNull(shadowOf(compose.activity).nextStartedActivity)
        assertEquals(0, connect)
        assertEquals(0, licenses)
    }

    @Test
    fun privacyPolicyLinkSitsBetweenThePrivacyRowsAndTheTrademarks() {
        showGroup()
        val privacy = compose.onNodeWithText(string(R.string.settings_picture_text))
            .getBoundsInRoot()
        val link = compose.onNodeWithText(string(R.string.settings_privacy_policy))
            .getBoundsInRoot()
        val trademarks = compose.onNodeWithText(string(R.string.settings_trademarks_title))
            .getBoundsInRoot()
        assertTrue(privacy.bottom <= link.top)
        assertTrue(link.bottom <= trademarks.top)
    }

    @Test
    fun eachTextRowIsOneNodeWithoutAnAction() {
        showGroup()
        val rows = listOf(
            R.string.settings_unofficial_title to R.string.settings_unofficial_text,
            R.string.settings_source_title to R.string.settings_source_text,
            R.string.settings_privacy_title to R.string.settings_privacy_text,
            R.string.settings_maps_title to R.string.settings_maps_text,
            R.string.settings_github_title to R.string.settings_github_text,
            R.string.settings_picture_title to R.string.settings_picture_text,
            R.string.settings_trademarks_title to R.string.settings_trademarks_text,
        )
        for ((title, text) in rows) {
            // One node carries both texts, so TalkBack reads headline and text together.
            compose.onNode(hasText(string(title)) and hasText(string(text)))
                .assertExists()
                .assertHasNoClickAction()
        }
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
        compose.waitForIdle()
        assertNull(shadowOf(compose.activity).nextStartedActivity)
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
