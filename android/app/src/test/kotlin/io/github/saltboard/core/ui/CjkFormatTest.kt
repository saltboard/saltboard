// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import androidx.compose.ui.text.style.LineBreak
import io.github.saltboard.core.metric.PaceLength
import io.github.saltboard.core.ui.theme.cjkTextLocale
import io.github.saltboard.core.ui.theme.typographyFor
import io.github.saltboard.core.ui.theme.usesSystemFont
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Chinese, Japanese and Korean on the JVM (docs/ux-i18n.md 2.3, 3.1, 3.3): which script a Chinese locale
 * is shown in, the range fallback, and the CJK type scale. ICU's own range output is checked on
 * Robolectric's real ICU by `CjkResourcesTest`.
 */
class CjkFormatTest {
    private fun l(tag: String): Locale = Locale.forLanguageTag(tag)

    private val chinese = setOf("en", "zh-Hans", "zh-Hant", "ja")

    // ------------------------------------------------------------ script matching

    @Test
    fun theRegionImpliesTheChineseScriptLikeAndroidResources() {
        for (tag in listOf("zh-TW", "zh-HK", "zh-MO", "zh-Hant", "zh-Hant-CN")) {
            assertEquals(tag, "Hant", AppLocale.scriptOf(l(tag)))
        }
        for (tag in listOf("zh", "zh-CN", "zh-SG", "zh-MY", "zh-Hans", "zh-Hans-HK")) {
            assertEquals(tag, "Hans", AppLocale.scriptOf(l(tag)))
        }
        assertEquals("", AppLocale.scriptOf(l("ja-JP")))
    }

    @Test
    fun aChineseEntryMatchesTheShippedScriptOnly() {
        assertTrue(AppLocale.matches(l("zh-TW"), "zh-Hant"))
        assertFalse(AppLocale.matches(l("zh-TW"), "zh-Hans"))
        assertTrue(AppLocale.matches(l("zh-SG"), "zh-Hans"))
        assertFalse(AppLocale.matches(l("zh-HK"), "zh-Hans"))
        assertTrue(AppLocale.matches(l("ja-JP"), "ja"))
        assertFalse(AppLocale.matches(l("ja-JP"), "zh-Hans"))
    }

    @Test
    fun chineseFormatsInItselfWithItsRegion() {
        assertEquals("zh-TW", resolve(listOf(l("zh-TW")), chinese))
        assertEquals("zh-CN", resolve(listOf(l("zh-CN")), chinese))
        assertEquals("ja-JP", resolve(listOf(l("ko-KR"), l("ja-JP")), chinese))
    }

    @Test
    fun anUnshippedScriptFallsBackToEnglish() {
        // Only Simplified shipped: a Taiwanese phone gets English (Android shows English strings).
        val simplifiedOnly = setOf("en", "zh-Hans")
        assertEquals("en-TW", resolve(listOf(l("zh-TW")), simplifiedOnly))
        assertEquals("zh-CN", resolve(listOf(l("zh-CN")), simplifiedOnly))
    }

    /** The formatting locale's tag for the phone's list [system] when only [shipped] ship. */
    private fun resolve(system: List<Locale>, shipped: Set<String>): String =
        AppLocale.resolve(system, shipped = shipped).toLanguageTag()

    // ------------------------------------------------------------ ranges (JVM fallback)

    private val d1 = LocalDate.of(2026, 12, 1)
    private val d7 = LocalDate.of(2026, 12, 7)

    @Test
    fun rangeFallbackWritesSharedFieldsOnce() {
        val en = Locale.UK
        assertEquals("1 – 7 Dec", Format.fallbackRange(d1, d7, DateSkeleton.DAY_MONTH, en))
        assertEquals(
            "30 Nov – 6 Dec 2026",
            Format.fallbackRange(
                LocalDate.of(2026, 11, 30),
                LocalDate.of(2026, 12, 6),
                DateSkeleton.DAY_MONTH_YEAR,
                en,
            ),
        )
        assertEquals(
            "29 Dec 2025 – 4 Jan 2026",
            Format.fallbackRange(
                LocalDate.of(2025, 12, 29),
                LocalDate.of(2026, 1, 4),
                DateSkeleton.DAY_MONTH,
                en,
            ),
        )
        assertEquals("7 Dec", Format.fallbackRange(d7, d7, DateSkeleton.DAY_MONTH, en))
        assertEquals("Dec", Format.fallbackRange(d1, d7, DateSkeleton.MONTH_SHORT, en))
    }

    @Test
    fun rangeFallbackInPolish() {
        val pl = l("pl-PL")
        assertEquals("1 – 7 gru", Format.fallbackRange(d1, d7, DateSkeleton.DAY_MONTH, pl))
    }

    @Test
    fun dateRangeFallsBackWhereIcuIsAStub() {
        assertEquals(
            "1 – 7 Dec 2026",
            Format.dateRange(d1, d7, DateSkeleton.DAY_MONTH_YEAR, Locale.UK),
        )
        assertEquals("1 – 7 Dec", PeriodTitles.week(d1, d7, d7, Locale.UK))
    }

    // ------------------------------------------------------------ 12-hour clock

    @Test
    fun theDayPeriodStandsBeforeTheHour() {
        val initial = Locale.getDefault()
        try {
            Locale.setDefault(l("ja-JP"))
            assertEquals("午後1:05", twelveHour(13, 5))
            // Japanese counts the hours of a half day from 0.
            assertEquals("午後0:05", twelveHour(12, 5))
            assertEquals("午前0:30", twelveHour(0, 30))
            assertEquals("午後1", Format.axisHour(13, is24Hour = false))
            val window = Format.timeWindow(
                LocalTime.of(1, 0),
                LocalTime.of(1, 20),
                is24Hour = false,
            )
            assertEquals("午前1:00–1:20", window)
            assertEquals("13:05", Format.timeOfDay(LocalTime.of(13, 5), is24Hour = true))
            Locale.setDefault(l("zh-CN"))
            assertEquals("下午1:05", twelveHour(13, 5))
            assertEquals("下午12:05", twelveHour(12, 5))
        } finally {
            Locale.setDefault(initial)
        }
    }

    private fun twelveHour(hour: Int, minute: Int): String =
        Format.timeOfDay(LocalTime.of(hour, minute), is24Hour = false)

    // ------------------------------------------------------------ type scale

    @Test
    fun cjkTextIsSetInTheSystemFontWithItsLocaleAndStrictBreaks() {
        assertTrue(usesSystemFont(l("ja-JP")))
        assertTrue(usesSystemFont(l("zh-TW")))
        val ja = typographyFor(l("ja-JP"))
        assertEquals("ja-JP", ja.bodyLarge.localeList?.first()?.toLanguageTag())
        assertEquals(LineBreak.Strictness.Strict, ja.bodyLarge.lineBreak.strictness)
        assertEquals(LineBreak.WordBreak.Phrase, ja.titleLarge.lineBreak.wordBreak)
        assertEquals(LineBreak.WordBreak.Phrase, ja.labelLargeEmphasized.lineBreak.wordBreak)
        assertEquals(LineBreak.WordBreak.Default, ja.bodyMedium.lineBreak.wordBreak)
        val tw = typographyFor(l("zh-TW"))
        assertEquals("zh-Hant-TW", tw.titleMedium.localeList?.first()?.toLanguageTag())
        assertEquals("zh-Hant-TW", tw.displayMediumEmphasized.localeList?.first()?.toLanguageTag())
        assertEquals(LineBreak.WordBreak.Default, tw.titleLarge.lineBreak.wordBreak)
    }

    /** Korean has spaces, so all of its text, long texts too, ends its lines only between words. */
    @Test
    fun koreanTextKeepsItsWordsWhole() {
        assertTrue(usesSystemFont(l("ko-KR")))
        val ko = typographyFor(l("ko-KR"))
        assertEquals("ko-KR", ko.bodyLarge.localeList?.first()?.toLanguageTag())
        listOf(ko.titleLarge, ko.bodyMedium, ko.bodyLargeEmphasized, ko.labelSmall).forEach {
            assertEquals(LineBreak.WordBreak.Phrase, it.lineBreak.wordBreak)
        }
    }

    @Test
    fun otherLanguagesKeepTheirTypeScale() {
        assertNull(typographyFor(l("pl-PL")).bodyLarge.localeList)
        assertNull(typographyFor(l("ar-EG")).bodyLarge.localeList)
    }

    @Test
    fun theTextLocaleNamesTheChineseScript() {
        assertEquals("zh-Hans-SG", cjkTextLocale(l("zh-SG")).toLanguageTag())
        assertEquals("zh-Hant-HK", cjkTextLocale(l("zh-HK")).toLanguageTag())
        assertEquals("zh-Hant", cjkTextLocale(l("zh-Hant")).toLanguageTag())
        assertEquals("ja-JP", cjkTextLocale(l("ja-JP")).toLanguageTag())
    }

    // ------------------------------------------------------------ digits in units and labels

    @Test
    fun thePaceLengthUnitWritesTheLocalesDigits() {
        val saved = Locale.getDefault()
        try {
            Locale.setDefault(l("ar-EG"))
            FormatSymbols.use(FormatSymbols(perMeters = "/%1\$s م", perYards = "/%1\$s ياردة"))
            assertEquals("/١٠٠ م", Format.paceLengthSymbol(PaceLength.Swim100m))
            assertEquals("/١٠٠ ياردة", Format.paceLengthSymbol(PaceLength.Swim100yd))
            assertEquals("/٥٠٠ م", Format.paceLengthSymbol(PaceLength.Rowing500m))
            Locale.setDefault(Locale.UK)
            FormatSymbols.use()
            assertEquals("/100 m", Format.paceLengthSymbol(PaceLength.Swim100m))
            assertEquals("/100 yd", Format.paceLengthSymbol(PaceLength.Swim100yd))
        } finally {
            Locale.setDefault(saved)
            FormatSymbols.use()
        }
    }
}
