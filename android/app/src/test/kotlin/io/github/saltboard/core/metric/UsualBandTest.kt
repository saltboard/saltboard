// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UsualBandTest {
    private val eps = 1e-9

    @Test
    fun aroundIsTheMeanPlusMinusTheThreshold() {
        val band = UsualBand.around(52.0, UsualBand.RESTING_HR_BPM)!!
        assertEquals(49.0, band.start, eps)
        assertEquals(55.0, band.endInclusive, eps)
    }

    @Test
    fun noBandWithoutAMean() {
        assertNull(UsualBand.around(null, UsualBand.RESTING_HR_BPM))
    }

    @Test
    fun sleepBandIsTwentyMinutesInHours() {
        val band = UsualBand.around(7.0, UsualBand.SLEEP_HOURS)!!
        assertEquals(7.0 - 20 / 60.0, band.start, eps)
        assertEquals(7.0 + 20 / 60.0, band.endInclusive, eps)
    }

    @Test
    fun balancedNeedsBothBoundsAndAWidth() {
        assertEquals(40.0..60.0, UsualBand.balanced(40.0, 60.0))
        assertNull(UsualBand.balanced(null, 60.0))
        assertNull(UsualBand.balanced(40.0, null))
        assertNull(UsualBand.balanced(60.0, 60.0))
        assertNull(UsualBand.balanced(60.0, 40.0))
    }

    @Test
    fun vo2MaxIsTheMeanOfTheEstimatesPlusMinusOne() {
        val band = UsualBand.vo2Max(listOf(41.0, 43.0, 42.0))!!
        assertEquals(41.0, band.start, eps)
        assertEquals(43.0, band.endInclusive, eps)
    }

    @Test
    fun vo2MaxNeedsTwoEstimates() {
        assertNull(UsualBand.vo2Max(listOf(42.0)))
        assertNull(UsualBand.vo2Max(emptyList()))
    }
}
