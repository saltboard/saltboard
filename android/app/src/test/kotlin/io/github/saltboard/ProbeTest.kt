// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard

import org.junit.Assert.assertEquals
import org.junit.Test

class ProbeTest {
    @Test
    fun alwaysFails() = assertEquals("expected value", "actual value")

    @Test
    fun failsInOddSeconds() = assertEquals(0L, System.nanoTime() / 1000 % 2)

    @Test
    fun passes() = Unit
}
