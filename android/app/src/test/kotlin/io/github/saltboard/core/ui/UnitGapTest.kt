// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** What stands between a number and its unit (docs/ux-i18n.md 4). */
class UnitGapTest {
    @Test
    fun aKoreanCounterFollowsItsNumberWithoutASpace() {
        listOf("분", "시간", "세", "개의 파도").forEach { assertEquals(it, "", unitGap(it)) }
    }

    @Test
    fun everyOtherUnitHasASpace() {
        listOf("min", "bpm", "km", "分钟", "分", "/일", "목표 150", "최저 19", "오늘 지금까지")
            .forEach { assertEquals(it, " ", unitGap(it)) }
    }
}
