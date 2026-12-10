// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.prefetch

import io.github.saltboard.testing.TestContext
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Without the platform services (no network known) prefetch stays off and counts as metered. */
class AndroidPrefetchConditionsTest {
    @Test
    fun unknownNetworkMeansNoPrefetch() {
        val state = AndroidPrefetchConditions(TestContext()).current()
        assertFalse(state.allowed)
        assertTrue(state.metered)
    }
}
