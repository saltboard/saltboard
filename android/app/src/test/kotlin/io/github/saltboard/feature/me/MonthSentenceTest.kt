// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.me

import android.content.res.Resources
import io.github.saltboard.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Where the last month stands, as a whole sentence for each case: the forms that numbers need. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class MonthSentenceTest {
    private fun resources(language: String): Resources {
        RuntimeEnvironment.setQualifiers(language)
        return RuntimeEnvironment.getApplication().resources
    }

    private fun text(language: String, id: Int, of: Int, month: String, count: Int? = null) =
        resources(language).getQuantityString(
            id,
            of,
            *listOfNotNull(month, count?.toString(), "$of").toTypedArray(),
        )

    @Test
    fun everyCaseReadsAsASentence() {
        fun en(id: Int, count: Int? = null) = text("en", id, 35, "November", count)
        assertEquals(
            "November: more steps than in any of the 35 months before",
            en(R.plurals.me_months_steps_highest),
        )
        assertEquals(
            "November: fewer floors than in any of the 35 months before",
            en(R.plurals.me_months_floors_lowest),
        )
        assertEquals(
            "November: more running than in 26 of the 35 months before",
            en(R.plurals.me_months_running_higher, 26),
        )
        assertEquals(
            "November: fewer intensity minutes than in 9 of the 35 months before",
            en(R.plurals.me_months_intensity_lower, 9),
        )
        assertEquals(
            "November: the same as in all 35 months before",
            en(R.plurals.me_months_equal),
        )
    }

    @Test
    fun polishAndRussianAgreeWithTheNumberOfMonths() {
        fun pl(of: Int) = text("pl", R.plurals.me_months_steps_higher, of, "Listopad", 8)
        assertEquals("Listopad: więcej kroków niż w 8 z 22 poprzednich miesięcy", pl(22))
        assertEquals("Listopad: więcej kroków niż w 8 z 35 poprzednich miesięcy", pl(35))
        fun ru(of: Int) = text("ru", R.plurals.me_months_steps_higher, of, "Ноябрь", 8)
        assertEquals("Ноябрь: больше шагов, чем в 8 из 21 предыдущего месяца", ru(21))
        assertEquals("Ноябрь: больше шагов, чем в 8 из 35 предыдущих месяцев", ru(35))
    }

    @Test
    fun arabicTakesTheFormOfElevenAndMore() {
        val sentence = text("ar", R.plurals.me_months_steps_higher, 35, "نوفمبر", 26)
        assertTrue(sentence, sentence.endsWith("35 شهرًا سابقًا"))
    }
}
