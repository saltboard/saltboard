// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.i18n

import io.github.saltboard.R
import io.github.saltboard.core.ui.DateSkeleton
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.PeriodTitles
import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Chinese, Japanese and Korean resources and date ranges on Robolectric (the debug variant's resources,
 * after `localeFilters`). Android picks `values-b+zh+Hant` for Taiwan, Hong Kong and Macau and
 * `values-b+zh+Hans` for mainland China, Singapore and plain `zh` by the script it infers from the
 * region; this checks that the folders, that inference and the `b+zh+Hans`/`b+zh+Hant` locale
 * filters work together.
 *
 * Date ranges on Android's real ICU (Robolectric's framework jar; on the plain JVM `android.icu`
 * is a stub): `Format.dateRange` writes the fields both ends share once, in each language's order
 * and with its separator (docs/ux-i18n.md 3.3).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class CjkResourcesTest {
    private val dec1 = LocalDate.of(2026, 12, 1)
    private val dec7 = LocalDate.of(2026, 12, 7)
    private val nov30 = LocalDate.of(2026, 11, 30)
    private val dec6 = LocalDate.of(2026, 12, 6)

    /** CLDR puts thin or no-break spaces around range dashes; compare them as plain spaces. */
    private fun plain(text: String): String = text.replace(Regex("[   ]"), " ")

    private fun range(start: LocalDate, end: LocalDate, skeleton: String, tag: String): String =
        plain(Format.dateRange(start, end, skeleton, Locale.forLanguageTag(tag)))

    @Test
    fun englishRanges() {
        assertEquals("1–7 Dec", range(dec1, dec7, DateSkeleton.DAY_MONTH, "en-GB"))
        assertEquals("Dec 1 – 7", range(dec1, dec7, DateSkeleton.DAY_MONTH, "en-US"))
        assertEquals("30 Nov – 6 Dec", range(nov30, dec6, DateSkeleton.DAY_MONTH, "en-GB"))
    }

    @Test
    fun polishRanges() {
        assertEquals("1–7 gru", range(dec1, dec7, DateSkeleton.DAY_MONTH, "pl-PL"))
        assertEquals("30 lis–6 gru", range(nov30, dec6, DateSkeleton.DAY_MONTH, "pl-PL"))
    }

    @Test
    fun japaneseRanges() {
        assertEquals("12月1日～7日", range(dec1, dec7, DateSkeleton.DAY_MONTH, "ja-JP"))
        assertEquals("11月30日～12月6日", range(nov30, dec6, DateSkeleton.DAY_MONTH, "ja-JP"))
    }

    @Test
    fun koreanRangesAndDates() {
        assertEquals("12월 1일~7일", range(dec1, dec7, DateSkeleton.DAY_MONTH, "ko-KR"))
        assertEquals("11월 30일 ~ 12월 6일", range(nov30, dec6, DateSkeleton.DAY_MONTH, "ko-KR"))
        val ko = Locale.KOREA
        assertEquals("12월 6일", Format.date(dec6, DateSkeleton.DAY_MONTH, ko))
        assertEquals("2026년 12월 6일", Format.date(dec6, DateSkeleton.DAY_MONTH_YEAR, ko))
        assertEquals("12월", PeriodTitles.month(java.time.YearMonth.of(2026, 12), dec6, ko))
    }

    @Test
    fun chineseRanges() {
        assertEquals("12月1日至7日", range(dec1, dec7, DateSkeleton.DAY_MONTH, "zh-CN"))
        assertEquals("12月1日至7日", range(dec1, dec7, DateSkeleton.DAY_MONTH, "zh-TW"))
        assertEquals("11月30日至12月6日", range(nov30, dec6, DateSkeleton.DAY_MONTH, "zh-CN"))
        assertEquals(
            "2025年12月29日至2026年1月4日",
            range(
                LocalDate.of(2025, 12, 29),
                LocalDate.of(2026, 1, 4),
                DateSkeleton.DAY_MONTH_YEAR,
                "zh-CN",
            ),
        )
    }

    @Test
    fun weekTitleAndSkeletonDates() {
        val ja = Locale.JAPAN
        assertEquals("12月1日～7日", plain(PeriodTitles.week(dec1, dec7, dec7, ja)))
        assertEquals("12月6日", Format.date(dec6, DateSkeleton.DAY_MONTH, ja))
        assertEquals("12月", PeriodTitles.month(java.time.YearMonth.of(2026, 12), dec6, ja))
    }

    private fun paste(): String =
        RuntimeEnvironment.getApplication().getString(R.string.login_paste)

    @Test
    @Config(qualifiers = "zh-rTW")
    fun taiwanGetsTraditional() = assertEquals(TRADITIONAL, paste())

    @Test
    @Config(qualifiers = "zh-rHK")
    fun hongKongGetsTraditional() = assertEquals(TRADITIONAL, paste())

    @Test
    @Config(qualifiers = "zh-rMO")
    fun macauGetsTraditional() = assertEquals(TRADITIONAL, paste())

    @Test
    @Config(qualifiers = "zh-rCN")
    fun mainlandChinaGetsSimplified() = assertEquals(SIMPLIFIED, paste())

    @Test
    @Config(qualifiers = "zh-rSG")
    fun singaporeGetsSimplified() = assertEquals(SIMPLIFIED, paste())

    @Test
    @Config(qualifiers = "zh")
    fun plainChineseGetsSimplified() = assertEquals(SIMPLIFIED, paste())

    @Test
    @Config(qualifiers = "ja-rJP")
    fun japanGetsJapanese() = assertEquals("貼り付け", paste())

    @Test
    @Config(qualifiers = "ko-rKR")
    fun koreaGetsKorean() = assertEquals("붙여넣기", paste())

    @Test
    @Config(qualifiers = "da-rDK")
    fun anUnshippedLanguageGetsEnglish() = assertEquals("Paste", paste())

    private companion object {
        /** `login_paste` in `values-b+zh+Hans` and `values-b+zh+Hant` (Taiwan wording). */
        const val SIMPLIFIED = "粘贴"
        const val TRADITIONAL = "貼上"
    }
}
