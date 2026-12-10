// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.login

import io.github.saltboard.testing.TestContext
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The clipboard wrapper never fails when the system has no clipboard service to offer. */
class AndroidKeyClipboardTest {
    @Test
    fun withoutAClipboardServiceThereIsNothingToPasteOrClear() {
        val clipboard = AndroidKeyClipboard(TestContext())
        assertNull(clipboard.readText())
        assertFalse(clipboard.clearIfHolds("synthetic-key"))
    }

    @Test
    fun onlyTheSameTrimmedKeyCounts() {
        assertTrue(clipHoldsKey("  synthetic-key\n", "synthetic-key "))
        assertFalse(clipHoldsKey("other", "synthetic-key"))
        assertFalse(clipHoldsKey("   ", "   "))
        assertFalse(clipHoldsKey(null, "synthetic-key"))
    }
}
