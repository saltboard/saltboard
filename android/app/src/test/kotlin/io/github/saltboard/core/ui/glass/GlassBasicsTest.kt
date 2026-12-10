// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.glass

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The plain values of the experimental glass look: chrome insets and backdrop sources. */
class GlassBasicsTest {
    @Test
    fun chromeIsZeroUntilTheShellMeasuresIt() {
        assertEquals(GlassChrome(0.dp, 0.dp), GlassChrome())
        val chrome = GlassChrome(top = 64.dp, bottom = 80.dp)
        assertEquals(64.dp, chrome.top)
        assertEquals(80.dp, chrome.bottom)
    }

    @Test
    fun aNewBackdropHasNoSources() {
        assertTrue(GlassBackdrop().sources.isEmpty())
        assertEquals(listOf(GlassStyle.Bar, GlassStyle.Floating), GlassStyle.entries)
    }
}
