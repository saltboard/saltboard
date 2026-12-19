// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.ResolvedTextDirection
import io.github.saltboard.R
import io.github.saltboard.core.legal.OssLicense
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The licence text screen ([LicenseTextScreen]) with native text layout (#257): the licence body
 * is English legal text, so in Arabic as in English it is laid out left to right, every line starts
 * at its left edge and the numbering stays before its heading ("1. Definitions."), while the screen
 * around it follows the app language: the "Open website" button sits at the right in Arabic.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class LicenseTextRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    @Config(qualifiers = "ar-ldrtl-w411dp-h914dp-mdpi")
    fun arabicKeepsTheLicenceLeftToRightAndTheChromeMirrored() = assertLicenceLayout(rtl = true)

    @Test
    @Config(qualifiers = "en-w411dp-h914dp-mdpi")
    fun englishLaysTheLicenceOutLeftToRight() = assertLicenceLayout(rtl = false)

    private fun assertLicenceLayout(rtl: Boolean) {
        compose.setContent {
            MaterialTheme { LicenseTextScreen(OssLicense.Apache2, onBack = {}) }
        }
        // The text is read from the assets off the main thread.
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithTag(LICENSE_BODY_TAG).fetchSemanticsNodes().isNotEmpty()
        }
        val node = compose.onNodeWithTag(LICENSE_BODY_TAG).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
        val layout = results.single()
        val text = layout.layoutInput.text.text

        val heading = text.indexOf("1. Definitions.")
        assertTrue("the Apache licence has its first section", heading >= 0)
        for (offset in listOf(0, heading, text.lastIndex)) {
            assertEquals(
                "rtl=$rtl: paragraph at $offset",
                ResolvedTextDirection.Ltr,
                layout.getParagraphDirection(offset),
            )
        }
        // Left-aligned: every line starts at the left edge of the text (its leading spaces are
        // part of the line).
        for (line in 0 until layout.lineCount) {
            assertEquals("rtl=$rtl: line $line starts at the left", 0f, layout.getLineLeft(line))
        }
        // The bidi algorithm moved no punctuation: "1." stands before "Definitions", "." after.
        val number = layout.getBoundingBox(heading)
        val word = layout.getBoundingBox(heading + 3)
        val stop = layout.getBoundingBox(heading + "1. Definitions".length)
        assertTrue("rtl=$rtl: \"1.\" before its heading", number.right <= word.left)
        assertTrue("rtl=$rtl: \".\" after its heading", word.right <= stop.left)

        // The body spans the content width from the left gutter, in both directions.
        val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
        val body = node.boundsInRoot
        assertTrue("rtl=$rtl: body starts on the left (${body.left})", body.left < root.width / 4)

        // The chrome follows the app language: the button starts at the right in Arabic.
        val open = RuntimeEnvironment.getApplication().getString(R.string.licenses_open_website)
        val button = compose.onNodeWithText(open).fetchSemanticsNode().boundsInRoot
        val center = root.width / 2
        if (rtl) {
            assertTrue("the button sits at the right (${button.left})", button.left > center)
        } else {
            assertTrue("the button sits at the left (${button.right})", button.right < center)
        }
    }
}
