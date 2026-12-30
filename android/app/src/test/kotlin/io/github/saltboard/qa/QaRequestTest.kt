// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import io.github.saltboard.core.metric.CompositionMetric
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.ui.AppLocale
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** The workflow inputs of the "QA screenshots" job: defaults, lists and clear failures. */
class QaRequestTest {
    private fun parse(vararg inputs: Pair<String, String>) = QaRequest.parse(inputs.toMap())

    private fun failure(vararg inputs: Pair<String, String>): String =
        assertThrows(QaInputException::class.java) { parse(*inputs) }.message.orEmpty()

    @Test
    fun blankInputsTakeTheDefaults() {
        val request = parse("screen" to " ", "languages" to "")
        assertEquals(QaScreen(QaScreen.Kind.Today), request.screen)
        assertEquals(QaDataSet.TypicalDay, request.dataSet)
        assertEquals(QaState.Loaded, request.state)
        assertTrue(request.appSettings.values.isEmpty())
        assertEquals(AppLocale.SHIPPED, request.languages)
        assertEquals(listOf(1f), request.system.fontScales)
        assertEquals(listOf(QaWindow(411, 914)), request.system.screens)
        assertEquals(listOf(false), request.system.darkThemes)
        assertEquals(AppLocale.SHIPPED.size, request.cases().size)
    }

    @Test
    fun everyCombinationIsOneCaseNamedByItsChoices() {
        val request = parse(
            "screen" to "metric-vo2-max",
            "data_set" to "vo2max-older-than-60-days",
            "state" to "429",
            "languages" to "ar, en-XA",
            "system" to "font_scale=1.0,2.0 screen=360x800;theme=light,dark density=xhdpi",
        )
        val cases = request.cases()
        assertEquals(2 * 2 * 1 * 2, cases.size)
        assertEquals("xhdpi", request.system.density)
        assertTrue(
            cases.map { it.fileName }.contains(
                "metric-vo2-max_vo2max-older-than-60-days_429_ar_fs200_360x800_dark.png",
            ),
        )
        assertEquals(cases.size, cases.map { it.fileName }.toSet().size)
    }

    @Test
    fun metricScreensCoverEveryMetric() {
        val metrics = QaScreen.ALL
            .filter { it.range == null && !it.yesterday && it.composition == null }
            .mapNotNull { it.metric }
        assertEquals(DetailMetric.entries, metrics)
        assertEquals(
            "metric-heart-rate",
            QaScreen(QaScreen.Kind.Metric, DetailMetric.HeartRate).key,
        )
        assertEquals("metric-active-kcal", QaScreen.parse("metric-active-kcal").key)
        assertEquals(QaScreen.ALL.size, QaScreen.ALL.map { it.key }.toSet().size)
        assertTrue(QaScreen.parse("metric-body-battery-yesterday").yesterday)
        assertFalse(QaScreen.parse("metric-body-battery").yesterday)
        assertEquals(DetailRange.D7, QaScreen.parse("metric-weight-d7").range)
        val bodyFat = QaScreen.parse("metric-weight-body-fat").composition
        assertEquals(CompositionMetric.BodyFat, bodyFat)
    }

    /** The other screens ask for a day, which has nothing yet: that is no state worth an image. */
    @Test
    fun afterMidnightIsOnlyForTheScreensThatShowTheDayBefore() {
        for (screen in listOf("me", "all-metrics")) {
            val request = parse("screen" to screen, "state" to "after-midnight")
            assertEquals(QaState.AfterMidnight, request.state)
        }
        val message = failure("screen" to "today", "state" to "after-midnight")
        assertTrue(message, message.contains("me, all-metrics"))
    }

    @Test
    fun unknownChoicesFailWithTheAllowedOnes() {
        assertTrue(failure("screen" to "home").contains("Unknown screen 'home'"))
        assertTrue(failure("screen" to "home").contains("activity-detail"))
        assertTrue(failure("data_set" to "real").contains("typical-day"))
        assertTrue(failure("state" to "broken").contains("cold-start"))
        assertTrue(failure("languages" to "en, da").contains("Unknown language 'da'"))
    }

    @Test
    fun badSystemSettingsFailClearly() {
        assertTrue(failure("system" to "font_scale=3").contains("font_scale=3"))
        assertTrue(failure("system" to "screen=411").contains("WIDTHxHEIGHT"))
        assertTrue(failure("system" to "screen=100x800").contains("WIDTHxHEIGHT"))
        assertTrue(failure("system" to "theme=sepia").contains("light, dark"))
        assertTrue(failure("system" to "density=retina").contains("xxhdpi"))
        assertTrue(failure("system" to "battery_saver=maybe").contains("on or off"))
        assertTrue(failure("system" to "brightness=50").contains("Unknown system setting"))
        assertTrue(failure("system" to "theme").contains("not key=value"))
    }

    @Test
    fun phoneSwitchesAreRead() {
        val system = parse("system" to "battery_saver=on reduce_transparency=on").system
        assertTrue(system.batterySaver)
        assertTrue(system.reduceTransparency)
        assertFalse(parse().system.batterySaver)
    }

    @Test
    fun theContrastIsOneOfTheSystemsSteps() {
        assertEquals(0f, parse().system.contrast)
        assertEquals(0.5f, parse("system" to "contrast=medium").system.contrast)
        assertEquals(1f, parse("system" to "contrast=high").system.contrast)
        assertTrue(failure("system" to "contrast=on").contains("standard, medium, high"))
    }

    @Test
    fun theTimeOfDayIsFourDigits() {
        assertNull(parse().system.time)
        assertEquals(LocalTime.of(6, 5), parse("system" to "time=0605").system.time)
        assertEquals(LocalTime.of(23, 59), parse("system" to "time=2359").system.time)
        for (time in listOf("2400", "0660", "630", "06:30", "0630,1200")) {
            assertTrue(time, failure("system" to "time=$time").contains("HHMM"))
        }
        val message =
            failure("screen" to "me", "state" to "after-midnight", "system" to "time=0630")
        assertTrue(message, message.contains("a time of its own"))
    }

    @Test
    fun tooManyScreenshotsFail() {
        val message = failure(
            "system" to "font_scale=1.0,1.1,1.2,1.3,1.5,2.0 screen=320x640,360x800,411x914 " +
                "theme=light,dark",
        )
        assertTrue(message, message.contains("at most ${QaRequest.MAX_CASES}"))
    }

    @Test
    fun everyLanguageHasARegion() {
        AppLocale.SHIPPED.forEach {
            assertTrue(it, QaRequest.systemLocale(it).country.isNotEmpty())
        }
        assertEquals("BR", QaRequest.systemLocale("pt-BR").country)
        assertEquals("PT", QaRequest.systemLocale("pt-PT").country)
    }
}
