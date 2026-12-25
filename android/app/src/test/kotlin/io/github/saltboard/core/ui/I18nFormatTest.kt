// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import io.github.saltboard.core.ui.theme.usesSystemFont
import io.github.saltboard.core.units.MeasureUnit
import io.github.saltboard.core.units.UnitSymbols
import io.github.saltboard.core.units.UnitSystem
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Formatting in other languages (docs/ux-i18n.md 3): which locale formats ([AppLocale]), Polish
 * numbers, dates and compact units, Arabic-Indic digits that follow the phone, and the whole-number
 * check behind spoken plurals. On the JVM ICU is a stub, so dates use the fallback patterns of
 * [DateSkeleton]; the device picks the locale's own order.
 */
class I18nFormatTest {
    private lateinit var saved: Locale

    @Before
    fun setUp() {
        saved = Locale.getDefault()
    }

    @After
    fun tearDown() {
        Locale.setDefault(saved)
        AppLocale.shipped = AppLocale.SHIPPED.toSet()
        FormatSymbols.use()
        UnitSymbols.use(emptyMap())
    }

    private fun use(tag: String) = Locale.setDefault(Locale.forLanguageTag(tag))

    // ------------------------------------------------------------ AppLocale

    @Test
    fun aShippedLanguageFormatsInItself() {
        val polish = Locale.forLanguageTag("pl-PL")
        assertEquals("pl-PL", AppLocale.resolve(listOf(polish)).toLanguageTag())
    }

    @Test
    fun theFirstShippedLanguageInTheListWins() {
        val list = listOf(Locale.forLanguageTag("da-DK"), Locale.forLanguageTag("pl-PL"))
        assertEquals("pl-PL", AppLocale.resolve(list).toLanguageTag())
    }

    @Test
    fun anUnshippedLanguageFormatsInEnglishWithThePhonesRegion() {
        // English words (the strings fall back to English) with the Danish decimal comma.
        val danish = Locale.forLanguageTag("da-DK")
        assertEquals("en-DK", AppLocale.resolve(listOf(danish)).toLanguageTag())
        val uzbek = Locale.forLanguageTag("uz-Latn-UZ")
        assertEquals("en-UZ", AppLocale.resolve(listOf(uzbek)).toLanguageTag())
        assertEquals(Locale.ENGLISH, AppLocale.resolve(emptyList()))
    }

    @Test
    fun theNumberingSystemExtensionIsKept() {
        val latin = Locale.forLanguageTag("ar-EG-u-nu-latn")
        assertEquals(latin, AppLocale.resolve(listOf(latin), shipped = setOf("en", "ar")))
    }

    @Test
    fun aDanishPhoneGetsEnglishMonthsButItsOwnDecimalComma() {
        use("da-DK")
        assertEquals("6,4", Format.decimal(6.4))
        assertEquals("6 Dec", Format.date(LocalDate.of(2026, 12, 6), DateSkeleton.DAY_MONTH))
    }

    // ------------------------------------------------------------ Polish

    @Test
    fun polishNumbers() {
        use("pl-PL")
        assertEquals("6,4", Format.decimal(6.4))
        assertEquals("12 345", Format.integer(12345))
        assertEquals("6,4 km", Format.distance(6400.0, UnitSystem.Metric))
        assertEquals("5:07", Format.minutesSeconds(307))
        assertEquals("1:02:03", Format.clock(3723))
    }

    @Test
    fun polishDates() {
        use("pl-PL")
        val day = LocalDate.of(2026, 12, 6)
        assertEquals("6 gru", Format.date(day, DateSkeleton.DAY_MONTH))
        assertEquals("6 grudnia", Format.date(day, DateSkeleton.DAY_MONTH_LONG))
        // Standalone (nominative) month name in a month title.
        assertEquals("grudzień 2026", Format.date(YearMonth.of(2026, 12), DateSkeleton.MONTH_YEAR))
        assertEquals("13:05", Format.timeOfDay(LocalTime.of(13, 5), is24Hour = true))
    }

    @Test
    fun compactUnitsComeFromTheLanguagesSymbols() {
        use("pl-PL")
        FormatSymbols.use(FormatSymbols(minute = "min", thousands = "%1\$s tys."))
        assertEquals("7h 05min", Format.duration(7 * 3600 + 5 * 60))
        assertEquals("42min", Format.duration(42 * 60))
        assertEquals("12 tys.", Format.thousands("12"))
    }

    @Test
    fun hoursAndMinutesSplitIntoPartsThatJoinToTheDuration() {
        use("ja-JP")
        FormatSymbols.use(FormatSymbols(hour = "時間", minute = "分"))
        assertEquals(listOf("1時間", "11分"), Format.hoursMinutesParts(1, 11))
        assertEquals("1時間 11分", Format.hoursMinutesText(1, 11))
        assertEquals(listOf("42分"), Format.hoursMinutesParts(0, 42))
        use("ar-EG")
        FormatSymbols.use(FormatSymbols(hour = "س", minute = "د"))
        // Each part is one isolate, so the hours stay first (at the right) in Arabic.
        assertEquals(
            listOf("${Bidi.FSI}١س${Bidi.PDI}", "${Bidi.FSI}٠٥د${Bidi.PDI}"),
            Format.hoursMinutesParts(1, 5),
        )
    }

    @Test
    fun unitSymbolsFollowTheLoadedTable() {
        assertEquals("km", MeasureUnit.Kilometer.symbol)
        UnitSymbols.use(mapOf(MeasureUnit.Kilometer to "км"))
        assertEquals("6.4 км", Measure("6.4", MeasureUnit.Kilometer).text)
        // A symbol the table leaves out stays English.
        assertEquals("kg", MeasureUnit.Kilogram.symbol)
        assertEquals(MeasureUnit.Kilometer, MeasureUnit.fromSymbol("км"))
    }

    // ------------------------------------------------------------ Russian, German, Spanish, French

    @Test
    fun russianNumbersGroupWithANoBreakSpace() {
        use("ru-RU")
        assertEquals("ru-RU", AppLocale.current().toLanguageTag())
        assertEquals("6,4", Format.decimal(6.4))
        assertEquals("12 345", Format.integer(12345))
        assertEquals("5:07", Format.minutesSeconds(307))
    }

    @Test
    fun russianCompactUnits() {
        use("ru-RU")
        FormatSymbols.use(FormatSymbols(hour = "ч", minute = "мин", thousands = "%1\$s тыс."))
        assertEquals("7ч 05мин", Format.duration(7 * 3600 + 5 * 60))
        assertEquals("12 тыс.", Format.thousands("12"))
        assertEquals(21, Format.pluralQuantity("21"))
        assertNull(Format.pluralQuantity("6,4"))
    }

    @Test
    fun germanNumbersGroupWithADot() {
        use("de-DE")
        assertEquals("de-DE", AppLocale.current().toLanguageTag())
        assertEquals("6,4", Format.decimal(6.4))
        assertEquals("12.345", Format.integer(12345))
        assertEquals(12345, Format.pluralQuantity("12.345"))
        assertNull(Format.pluralQuantity("6,4"))
        // A German phone in Switzerland keeps the Swiss grouping.
        val swiss = Locale.forLanguageTag("de-CH")
        assertEquals("de-CH", AppLocale.resolve(listOf(swiss)).toLanguageTag())
    }

    @Test
    fun spanishFollowsTheRegion() {
        use("es-ES")
        assertEquals("6,4", Format.decimal(6.4))
        assertEquals("12.345", Format.integer(12345))
        // Neutral Spanish strings, Mexican numbers.
        use("es-MX")
        assertEquals("es-MX", AppLocale.current().toLanguageTag())
        assertEquals("6.4", Format.decimal(6.4))
        assertEquals("12,345", Format.integer(12345))
    }

    @Test
    fun frenchGroupsWithANarrowNoBreakSpace() {
        use("fr-FR")
        assertEquals("fr-FR", AppLocale.current().toLanguageTag())
        assertEquals("6,4", Format.decimal(6.4))
        assertEquals("12\u202F345", Format.integer(12345))
        assertEquals(12345, Format.pluralQuantity("12\u202F345"))
        assertNull(Format.pluralQuantity("1,5"))
        FormatSymbols.use(FormatSymbols(minute = "min", thousands = "%1\$s\u202Fk"))
        assertEquals("7h 05min", Format.duration(7 * 3600 + 5 * 60))
        assertEquals("12\u202Fk", Format.thousands("12"))
    }

    @Test
    fun brazilianPortugueseNumbersAndCompactUnits() {
        use("pt-BR")
        assertEquals("pt-BR", AppLocale.current().toLanguageTag())
        assertEquals("6,4", Format.decimal(6.4))
        assertEquals("12.345", Format.integer(12345))
        assertEquals(12345, Format.pluralQuantity("12.345"))
        assertNull(Format.pluralQuantity("6,4"))
        FormatSymbols.use(FormatSymbols(minute = "min", thousands = "%1\$s mil"))
        assertEquals("7h 05min", Format.duration(7 * 3600 + 5 * 60))
        assertEquals("12 mil", Format.thousands("12"))
    }

    @Test
    fun aPortuguesePhoneFormatsInItsOwnRegion() {
        // Portugal shows its European Portuguese strings with its own formats.
        val portugal = Locale.forLanguageTag("pt-PT")
        assertEquals("pt-PT", AppLocale.resolve(listOf(portugal)).toLanguageTag())
        use("pt-PT")
        assertEquals("pt-PT", AppLocale.current().toLanguageTag())
        assertEquals("6,4", Format.decimal(6.4))
        // Portugal groups with a no-break space; Brazil with a dot ("12.345").
        assertEquals("12\u00A0345", Format.integer(12345))
    }

    // ------------------------------------------------------------ Indonesian

    @Test
    fun indonesianNumbersAndDates() {
        use("id-ID")
        assertEquals("id-ID", AppLocale.current().toLanguageTag())
        assertEquals("6,4", Format.decimal(6.4))
        assertEquals("12.345", Format.integer(12345))
        assertEquals(12345, Format.pluralQuantity("12.345"))
        assertNull(Format.pluralQuantity("6,4"))
        val day = LocalDate.of(2026, 12, 6)
        assertEquals("6 Des", Format.date(day, DateSkeleton.DAY_MONTH))
        assertEquals("6 Desember", Format.date(day, DateSkeleton.DAY_MONTH_LONG))
        assertEquals("Desember 2026", Format.date(YearMonth.of(2026, 12), DateSkeleton.MONTH_YEAR))
        // CLDR writes Indonesian clock times with a dot; paces keep the colon.
        assertEquals("13.05", Format.timeOfDay(LocalTime.of(13, 5), is24Hour = true))
        assertEquals("5:07", Format.minutesSeconds(307))
    }

    @Test
    fun indonesianCompactUnits() {
        use("id-ID")
        FormatSymbols.use(FormatSymbols(hour = "j", minute = "mnt", thousands = "%1\$s rb"))
        assertEquals("7j 05mnt", Format.duration(7 * 3600 + 5 * 60))
        assertEquals("12 rb", Format.thousands("12"))
    }

    @Test
    fun indonesianShipsUnderEitherCode() {
        // The shipped tag is Android's resource code "in". The JVM normalises "in-ID", "id-ID" and
        // the shipped "in" to "id", so this checks only that both tags match on the JVM; Android,
        // which reports "in", is covered by the owner's phone check (PR #71).
        for (tag in listOf("id-ID", "in-ID")) {
            val phone = Locale.forLanguageTag(tag)
            assertTrue(tag, AppLocale.matches(phone, "in"))
            assertEquals(phone, AppLocale.resolve(listOf(phone)))
        }
    }

    // ------------------------------------------------------------ Italian, Dutch

    @Test
    fun italianNumbersDatesAndCompactUnits() {
        use("it-IT")
        assertEquals("it-IT", AppLocale.current().toLanguageTag())
        assertEquals("6,4", Format.decimal(6.4))
        assertEquals("12.345", Format.integer(12345))
        val day = LocalDate.of(2026, 12, 6)
        assertEquals("6 dic", Format.date(day, DateSkeleton.DAY_MONTH))
        assertEquals("6 dicembre", Format.date(day, DateSkeleton.DAY_MONTH_LONG))
        assertEquals("dicembre 2026", Format.date(YearMonth.of(2026, 12), DateSkeleton.MONTH_YEAR))
        assertEquals("13:05", Format.timeOfDay(LocalTime.of(13, 5), is24Hour = true))
        FormatSymbols.use(FormatSymbols(minute = "min", thousands = "%1\$s mila"))
        assertEquals("7h 05min", Format.duration(7 * 3600 + 5 * 60))
        assertEquals("12 mila", Format.thousands("12"))
    }

    @Test
    fun dutchNumbersDatesAndCompactUnits() {
        use("nl-NL")
        assertEquals("nl-NL", AppLocale.current().toLanguageTag())
        assertEquals("6,4", Format.decimal(6.4))
        assertEquals("12.345", Format.integer(12345))
        val day = LocalDate.of(2026, 12, 6)
        assertEquals("6 dec", Format.date(day, DateSkeleton.DAY_MONTH))
        assertEquals("6 december", Format.date(day, DateSkeleton.DAY_MONTH_LONG))
        assertEquals("december 2026", Format.date(YearMonth.of(2026, 12), DateSkeleton.MONTH_YEAR))
        assertEquals("13:05", Format.timeOfDay(LocalTime.of(13, 5), is24Hour = true))
        FormatSymbols.use(FormatSymbols(hour = "u", minute = "min"))
        assertEquals("7u 05min", Format.duration(7 * 3600 + 5 * 60))
    }

    // ------------------------------------------------------------ Korean

    @Test
    fun koreanNumbersTimesAndCompactUnits() {
        use("ko-KR")
        assertEquals("ko-KR", AppLocale.current().toLanguageTag())
        assertEquals("6.4", Format.decimal(6.4))
        assertEquals("12,345", Format.integer(12345))
        assertEquals("13:05", Format.timeOfDay(LocalTime.of(13, 5), is24Hour = true))
        assertEquals("오후 1:05", Format.timeOfDay(LocalTime.of(13, 5), is24Hour = false))
        FormatSymbols.use(FormatSymbols(hour = "시간", minute = "분"))
        assertEquals("7시간 05분", Format.duration(7 * 3600 + 5 * 60))
        assertEquals("42분", Format.duration(42 * 60))
    }

    // ------------------------------------------------------------ Sinhala, Tamil

    @Test
    fun sinhalaNumbersTimesAndCompactUnits() {
        use("si-LK")
        assertEquals("si-LK", AppLocale.current().toLanguageTag())
        assertEquals("6.4", Format.decimal(6.4))
        assertEquals("12,345", Format.integer(12345))
        assertEquals("13.05", Format.timeOfDay(LocalTime.of(13, 5), is24Hour = true))
        // The day period stands before the hour, where the pattern of the locale has none.
        assertEquals("ප.ව. 1.05", Format.timeOfDay(LocalTime.of(13, 5), is24Hour = false))
        assertEquals("ප.ව. 1", Format.axisHour(13, is24Hour = false))
        val window = Format.timeWindow(LocalTime.of(1, 0), LocalTime.of(1, 20), is24Hour = false)
        assertEquals("පෙ.ව. 1.00–1.20", window)
        // Hours and minutes stand before their number, the sign right at it.
        FormatSymbols.use(FormatSymbols(hour = "පැය", minute = "මිනි"))
        assertEquals("පැය 7 මිනි 05", Format.duration(7 * 3600 + 5 * 60))
        assertEquals("මිනි 42", Format.duration(42 * 60))
        assertEquals("පැය 8", Format.hours(8))
        assertEquals("මිනි −20", Format.signedMinutes(-20))
        assertEquals("පැය +1 මිනි 05", Format.signedMinutes(65))
    }

    @Test
    fun tamilNumbersTimesAndCompactUnits() {
        use("ta-LK")
        assertEquals("ta-LK", AppLocale.current().toLanguageTag())
        assertEquals("6.4", Format.decimal(6.4))
        assertEquals("12,345", Format.integer(12345))
        assertEquals("13:05", Format.timeOfDay(LocalTime.of(13, 5), is24Hour = true))
        // Sri Lanka has a 24-hour pattern, India one with the day period; both write it first.
        assertEquals("பிற்பகல் 1:05", Format.timeOfDay(LocalTime.of(13, 5), is24Hour = false))
        FormatSymbols.use(FormatSymbols(hour = "மணி", minute = "நிமி"))
        assertEquals("7மணி 05நிமி", Format.duration(7 * 3600 + 5 * 60))
    }

    // ------------------------------------------------------------ digits

    @Test
    fun arabicIndicDigitsFollowThePhoneEverywhere() {
        AppLocale.shipped = AppLocale.SHIPPED.toSet() + "ar"
        use("ar-EG")
        assertEquals("١٢٬٣٤٥", Format.integer(12345))
        assertEquals("٥:٠٧", Format.minutesSeconds(307))
        assertEquals("٧h ٠٥m", Bidi.strip(Format.duration(7 * 3600 + 5 * 60)))
        // java.time would print Latin digits without the locale's DecimalStyle.
        val time = Format.timeOfDay(LocalTime.of(13, 5), is24Hour = true)
        assertEquals("١٣:٠٥", time.filter { it != '\u200F' })
        val date = Format.date(LocalDate.of(2026, 12, 6), DateSkeleton.DAY_MONTH)
        assertEquals('٦', date.first())
    }

    @Test
    fun latinDigitsWhenThePhoneAsksForThem() {
        AppLocale.shipped = AppLocale.SHIPPED.toSet() + "ar"
        use("ar-EG-u-nu-latn")
        assertEquals("5:07", Format.minutesSeconds(307))
        assertEquals("12,345", Format.integer(12345))
    }

    @Test
    fun arabicShipsAndFormatsInArabic() {
        assertEquals(true, "ar" in AppLocale.SHIPPED)
        val egypt = Locale.forLanguageTag("ar-EG")
        val danish = Locale.forLanguageTag("da-DK")
        assertEquals("ar-EG", AppLocale.resolve(listOf(danish, egypt)).toLanguageTag())
    }

    @Test
    fun anUnshippedRightToLeftPhoneGetsEnglishWithLatinDigits() {
        use("he-IL")
        assertEquals("12,345", Format.integer(12345))
        assertEquals("5:07", Format.minutesSeconds(307))
        // English text: no isolate marks.
        assertEquals("7h 05m", Format.duration(7 * 3600 + 5 * 60))
    }

    // ------------------------------------------------------------ bidi (RTL)

    @Test
    fun rightToLeftLocales() {
        for (tag in listOf("ar", "ar-EG", "ar-XB", "he", "fa-IR", "ur-PK", "pa-Arab-PK")) {
            assertEquals(tag, true, Bidi.isRtl(Locale.forLanguageTag(tag)))
        }
        for (tag in listOf("en", "pl-PL", "de-DE", "en-XA", "zh-Hant-TW", "pa-Guru-IN")) {
            assertEquals(tag, false, Bidi.isRtl(Locale.forLanguageTag(tag)))
        }
    }

    @Test
    fun compositeValuesAreIsolatedInArabicOnly() {
        val fsi = Bidi.FSI
        val pdi = Bidi.PDI
        use("pl-PL")
        assertEquals("6,4 km", Measure("6,4", MeasureUnit.Kilometer).text)
        use("ar-EG")
        UnitSymbols.use(mapOf(MeasureUnit.Kilometer to "كم", MeasureUnit.PerKilometer to "/كم"))
        FormatSymbols.use(FormatSymbols(hour = "س", minute = "د", bpm = "ن/د", kcal = "سعرة"))
        assertEquals("${fsi}٥:٣٢ /كم$pdi", Measure("٥:٣٢", MeasureUnit.PerKilometer).text)
        assertEquals("${fsi}٧س ٠٥د$pdi", Format.duration(7 * 3600 + 5 * 60))
        assertEquals("${fsi}\u2212٢٠د$pdi", Format.signedMinutes(-20))
        assertEquals("$fsi+١س ٠٥د$pdi", Format.signedMinutes(65))
        assertEquals("${fsi}١٣٢ ن/د$pdi", Format.bpm(132))
        assertEquals("${fsi}٦٤٠ سعرة$pdi", Format.kcal(640))
        val window = Format.timeWindow(LocalTime.of(1, 0), LocalTime.of(1, 20), is24Hour = true)
        assertEquals(fsi, window.first())
        assertEquals(pdi, window.last())
        // Building blocks stay bare, so a composite is isolated once.
        assertEquals("٥:٠٧", Format.minutesSeconds(307))
        assertEquals("–", Format.bpm(null))
    }

    @Test
    fun arabicTextIsSetInTheSystemFont() {
        // Roboto Flex has no Arabic glyphs (docs/ux-i18n.md 2.2).
        assertEquals(true, usesSystemFont(Locale.forLanguageTag("ar-EG")))
        assertEquals(true, usesSystemFont(Locale.forLanguageTag("ar-XB")))
        assertEquals(false, usesSystemFont(Locale.forLanguageTag("pl-PL")))
        assertEquals(false, usesSystemFont(Locale.ENGLISH))
    }

    /** Right-to-left marks where every letter reads that way, an isolate where one does not. */
    @Test
    fun aValueInASentenceNeedsNoIsolateWhenItReadsRightToLeft() {
        val arabic = Locale.forLanguageTag("ar")
        assertEquals("\u200F٦س ٤٨د\u200F", Bidi.inSentence(Bidi.isolate("٦س ٤٨د", arabic), arabic))
        assertEquals(Bidi.isolate("٥ km", arabic), Bidi.inSentence("٥ km", arabic))
        assertEquals(Bidi.isolate("+٥", arabic), Bidi.inSentence("+٥", arabic))
        assertEquals("6h 48m", Bidi.inSentence("6h 48m", Locale.ENGLISH))
    }

    @Test
    fun isolatingTwiceChangesNothing() {
        val arabic = Locale.forLanguageTag("ar")
        val once = Bidi.isolate("5:32 /km", arabic)
        assertEquals(once, Bidi.isolate(once, arabic))
        assertEquals("5:32 /km", Bidi.strip(once))
        assertEquals("", Bidi.isolate("", arabic))
        assertEquals("5:32 /km", Bidi.isolate("5:32 /km", Locale.ENGLISH))
    }

    // ------------------------------------------------------------ plural counts

    @Test
    fun wholeNumbersPickAPluralFormFractionsDoNot() {
        use("en-US")
        assertEquals(1000, Format.pluralQuantity("1,000"))
        assertEquals(1, Format.pluralQuantity("1"))
        assertNull(Format.pluralQuantity("1.0"))
        assertNull(Format.pluralQuantity("6.4"))
        assertNull(Format.pluralQuantity("5:32"))
        assertNull(Format.pluralQuantity(""))
        use("pl-PL")
        assertEquals(12345, Format.pluralQuantity("12 345"))
        assertNull(Format.pluralQuantity("6,4"))
        AppLocale.shipped = AppLocale.SHIPPED.toSet() + "ar"
        use("ar-EG")
        assertEquals(3, Format.pluralQuantity("٣"))
    }
}
