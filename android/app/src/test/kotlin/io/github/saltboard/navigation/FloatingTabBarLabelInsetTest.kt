// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

/** Room between a floating-bar label and the ends of its pill (docs/floating-bar.md 2). */
class FloatingTabBarLabelInsetTest {
    @Test
    fun aLabelThatFitsKeepsEightDpFromEachEnd() {
        assertEquals(8.dp, FloatingTabBarDefaults.labelInset(tabWidth = 72.dp, labelWidth = 30.dp))
        assertEquals(8.dp, FloatingTabBarDefaults.labelInset(tabWidth = 72.dp, labelWidth = 56.dp))
    }

    @Test
    fun aLongerLabelTakesTheRoomDownToFourDp() {
        assertEquals(6.dp, FloatingTabBarDefaults.labelInset(tabWidth = 62.dp, labelWidth = 50.dp))
        assertEquals(4.dp, FloatingTabBarDefaults.labelInset(tabWidth = 62.dp, labelWidth = 54.dp))
    }

    @Test
    fun aLabelTooLongEvenThenKeepsFourDpAndEllipsizes() {
        assertEquals(4.dp, FloatingTabBarDefaults.labelInset(tabWidth = 62.dp, labelWidth = 80.dp))
    }
}
