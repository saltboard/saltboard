// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.translucent

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The plain values of the translucent bars look: chrome insets and backdrop sources. */
class TranslucentBasicsTest {
    @Test
    fun chromeIsZeroUntilTheShellMeasuresIt() {
        assertEquals(TranslucentChrome(0.dp, 0.dp), TranslucentChrome())
        val chrome = TranslucentChrome(top = 64.dp, bottom = 80.dp)
        assertEquals(64.dp, chrome.top)
        assertEquals(80.dp, chrome.bottom)
    }

    @Test
    fun aNewBackdropHasNoSources() {
        assertTrue(TranslucentBackdrop().sources.isEmpty())
        assertEquals(
            listOf(TranslucentStyle.Bar, TranslucentStyle.Floating),
            TranslucentStyle.entries,
        )
    }
}
