// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.translucent

import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.concentricRadius
import org.junit.Assert.assertEquals
import org.junit.Test

class TranslucentPolicyTest {
    @Test
    fun blurOnlyWhenNothingAsksForLessTransparency() {
        assertEquals(
            TranslucentQuality.Blur,
            translucentQuality(
                powerSave = false,
                reduceTransparency = false,
                highContrastText = false,
            ),
        )
        assertEquals(
            TranslucentQuality.Frosted,
            translucentQuality(
                powerSave = true,
                reduceTransparency = false,
                highContrastText = false,
            ),
        )
        assertEquals(
            TranslucentQuality.Frosted,
            translucentQuality(
                powerSave = false,
                reduceTransparency = true,
                highContrastText = false,
            ),
        )
        assertEquals(
            TranslucentQuality.Frosted,
            translucentQuality(
                powerSave = false,
                reduceTransparency = false,
                highContrastText = true,
            ),
        )
    }

    @Test
    fun concentricRadiusSubtractsInsetWithFallback() {
        assertEquals(24.dp, concentricRadius(outer = 40.dp, inset = 16.dp, min = 20.dp))
        assertEquals(20.dp, concentricRadius(outer = 30.dp, inset = 16.dp, min = 20.dp))
    }
}
