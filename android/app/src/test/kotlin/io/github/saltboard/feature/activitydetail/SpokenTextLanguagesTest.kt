// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.activity.ComponentActivity
import androidx.annotation.PluralsRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import io.github.saltboard.R
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.spokenActivityDuration
import io.github.saltboard.core.ui.spokenWhole
import io.github.saltboard.testing.FakeAppLanguage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * What TalkBack reads for an activity in languages whose grammar differs from English
 * (docs/ux-i18n.md 4): the parts of a list, an entry and a time are joined as the language does it,
 * and a unit has the form of its number.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class SpokenTextLanguagesTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @After
    fun tearDown() {
        AppLocale.unload()
    }

    /** The measure word of the noun, and full-width marks. */
    @Test
    @Config(qualifiers = "b+zh+Hans+CN")
    fun chineseEntriesHaveTheirMeasureWord() = assertReads(
        "zh-Hans-CN",
        spoken("第 1 个间歇，共 3，最快。统计数据只显示所选部分") { entry(ScopeNoun.Interval, 1) },
        spoken("第 2 圈，共 3。统计数据只显示所选部分") { entry(ScopeNoun.Lap, 2) },
        spoken("2 小时 5 分钟 1 秒") { spokenActivityDuration(7_501.0, withSeconds = true) },
        rpm(90, "每分钟 90 转"),
    )

    @Test
    @Config(qualifiers = "b+zh+Hant+TW")
    fun traditionalChineseEntriesHaveTheirMeasureWord() = assertReads(
        "zh-Hant-TW",
        spoken("第 1 個分段，共 3，最快。統計資料只顯示所選部分") { entry(ScopeNoun.Split, 1) },
    )

    /** "و" stands before each further part of a time, and lists have the Arabic comma. */
    @Test
    @Config(qualifiers = "ar-rAE")
    fun arabicJoinsWithItsOwnMarks() = assertReads(
        "ar-AE",
        spoken("اللفة 1 من 3، الأسرع. تعرض الإحصاءات هذا الاختيار فقط") { entry(ScopeNoun.Lap, 1) },
        spoken("ساعتان و5 دقائق وثانية واحدة") {
            spokenActivityDuration(7_501.0, withSeconds = true)
        },
        rpm(2, "دورتان في الدقيقة"),
        rpm(3, "3 دورات في الدقيقة"),
        rpm(90, "90 دورة في الدقيقة"),
        kcal(5, "5 سعرات حرارية نشطة"),
    )

    @Test
    @Config(qualifiers = "pl-rPL")
    fun polishUnitsAgreeWithTheirNumber() = assertReads(
        "pl-PL",
        spoken("Okrążenie 1 z 3, Najszybciej. Statystyki tylko dla wybranego fragmentu") {
            entry(ScopeNoun.Lap, 1)
        },
        rpm(1, "1 obrót na minutę"),
        rpm(82, "82 obroty na minutę"),
        rpm(85, "85 obrotów na minutę"),
        kcal(522, "522 aktywne kilokalorie"),
        kcal(525, "525 aktywnych kilokalorii"),
    )

    @Test
    @Config(qualifiers = "ru-rRU")
    fun russianUnitsAgreeWithTheirNumber() = assertReads(
        "ru-RU",
        rpm(81, "81 оборот в минуту"),
        rpm(82, "82 оборота в минуту"),
        rpm(85, "85 оборотов в минуту"),
        kcal(521, "521 активная килокалория"),
        kcal(522, "522 активные килокалории"),
        kcal(525, "525 активных килокалорий"),
    )

    @Test
    @Config(qualifiers = "fr-rFR")
    fun frenchZeroIsSingular() = assertReads(
        "fr-FR",
        rpm(0, "0 tour par minute"),
        rpm(1, "1 tour par minute"),
        rpm(90, "90 tours par minute"),
        kcal(1, "1 kilocalorie active"),
        kcal(525, "525 kilocalories actives"),
    )

    @Test
    @Config(qualifiers = "pt-rBR")
    fun portugueseZeroIsPlural() = assertReads(
        "pt-BR",
        rpm(0, "0 rotações por minuto"),
        rpm(1, "1 rotação por minuto"),
        rpm(90, "90 rotações por minuto"),
        kcal(0, "0 quilocalorias ativas"),
        kcal(1, "1 quilocaloria ativa"),
    )

    @Test
    @Config(qualifiers = "it-rIT")
    fun italianUnitsAgreeWithTheirNumber() = assertReads(
        "it-IT",
        spoken("Lap 1 di 3, Più veloce. I dati si riferiscono solo a questa selezione") {
            entry(ScopeNoun.Lap, 1)
        },
        spoken("2 ore 5 minuti 1 secondo") { spokenActivityDuration(7_501.0, withSeconds = true) },
        rpm(0, "0 giri al minuto"),
        rpm(1, "1 giro al minuto"),
        rpm(90, "90 giri al minuto"),
        kcal(1, "1 chilocaloria attiva"),
        kcal(525, "525 chilocalorie attive"),
    )

    /** "Uur" stays singular after a number, "minuut" does not. */
    @Test
    @Config(qualifiers = "nl-rNL")
    fun dutchUnitsAgreeWithTheirNumber() = assertReads(
        "nl-NL",
        spoken("Ronde 1 van 3, Snelste. De gegevens gelden alleen voor deze selectie") {
            entry(ScopeNoun.Lap, 1)
        },
        spoken("2 uur 5 minuten 1 seconde") { spokenActivityDuration(7_501.0, withSeconds = true) },
        rpm(1, "1 omwenteling per minuut"),
        rpm(90, "90 omwentelingen per minuut"),
        kcal(1, "1 actieve kilocalorie"),
        kcal(525, "525 actieve kilocalorieën"),
    )

    /** The unit stands before the number, a counter right behind it. */
    @Test
    @Config(qualifiers = "ko-rKR")
    fun koreanUnitsStandAsTheLanguageHasThem() = assertReads(
        "ko-KR",
        spoken("3개 중 랩 1, 가장 빠름. 선택한 구간의 통계만 표시돼요") { entry(ScopeNoun.Lap, 1) },
        spoken("2시간 5분 1초") { spokenActivityDuration(7_501.0, withSeconds = true) },
        rpm(90, "분당 90회전"),
        kcal(525, "활동 칼로리 525킬로칼로리"),
    )

    /** A counted noun stands before its number, in one form for every number. */
    @Test
    @Config(qualifiers = "si-rLK")
    fun sinhalaUnitsStandBeforeTheirNumber() = assertReads(
        "si-LK",
        spoken("3 අතරින් වටය 1, වේගවත්ම. සංඛ්\u200Dයාලේඛන මෙම තේරීමට පමණයි") {
            entry(ScopeNoun.Lap, 1)
        },
        spoken("පැය 2 මිනිත්තු 5 තත්පර 1") {
            spokenActivityDuration(7_501.0, withSeconds = true)
        },
        rpm(0, "මිනිත්තුවට වට 0"),
        rpm(1, "මිනිත්තුවට වට 1"),
        kcal(525, "සක්\u200Dරිය කිලෝකැලරි 525"),
    )

    @Test
    @Config(qualifiers = "ta-rIN")
    fun tamilUnitsAgreeWithTheirNumber() = assertReads(
        "ta-IN",
        spoken("சுற்று 1, மொத்தம் 3, மிக வேகம். புள்ளிவிவரங்கள் இந்தத் தேர்வுக்கு மட்டும்") {
            entry(ScopeNoun.Lap, 1)
        },
        spoken("2 மணிநேரம் 5 நிமிடங்கள் 1 விநாடி") {
            spokenActivityDuration(7_501.0, withSeconds = true)
        },
        rpm(1, "நிமிடத்துக்கு 1 சுழற்சி"),
        rpm(90, "நிமிடத்துக்கு 90 சுழற்சிகள்"),
        kcal(525, "525 செயல் கிலோகலோரிகள்"),
    )

    /** What a composable writes, and what it should. */
    private class Spoken(val expected: String, val text: @Composable () -> String)

    private fun spoken(expected: String, text: @Composable () -> String) = Spoken(expected, text)

    private fun rpm(value: Int, expected: String) =
        whole(R.plurals.unit_spoken_rpm, value, expected)

    private fun kcal(value: Int, expected: String) =
        whole(R.plurals.act_summary_active_kcal_spoken, value, expected)

    private fun whole(@PluralsRes unit: Int, value: Int, expected: String) =
        Spoken(expected) { spokenWhole(unit, value.toString()) }

    /** The entry [number] of 3 of a [noun], the first of which is the fastest. */
    @Composable
    private fun entry(noun: ScopeNoun, number: Int): String {
        val scopes = ScopeSet(noun, WholeNoun.Run, (1..3).map(::scope))
        return scopeText(scopes, scopes.scope(number)).spoken
    }

    private fun scope(number: Int) = RunScope(
        number = number,
        isLongest = number == 1,
        stats = emptyList(),
        heartRate = null,
        speed = null,
        hasGps = true,
        startLocal = null,
        endLocal = null,
    )

    private fun assertReads(tag: String, vararg texts: Spoken) {
        AppLocale.load(FakeAppLanguage(system = listOf(tag)))
        val read = mutableListOf<String>()
        compose.setContent {
            read.clear()
            texts.forEach { read += it.text() }
        }
        compose.waitForIdle()
        assertEquals(texts.map { it.expected }, read.map(::plain))
    }

    /** [text] without the marks that only order it on the screen, its digits as 0 to 9. */
    private fun plain(text: String): String = text.filter { it !in "\u200E\u200F\u2068\u2069" }
        .map { if (it.isDigit()) '0' + it.digitToInt() else it }
        .joinToString("")
}
