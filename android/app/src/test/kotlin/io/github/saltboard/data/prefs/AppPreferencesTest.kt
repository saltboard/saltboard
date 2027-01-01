// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.prefs

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import io.github.saltboard.core.units.ClockFormat
import io.github.saltboard.data.model.AppTheme
import io.github.saltboard.data.model.ColorStyle
import io.github.saltboard.data.model.TodayArrangement
import io.github.saltboard.data.model.TodayCard
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * "Surf mode", "Show Saltboard", "Time format" and "Translucent bars" are remembered
 * (ux-art.md §4, share 3.2, ux-units.md 6).
 * The last tab and the Activities filter survive a restart and are forgotten on sign-out
 * (ux-period-navigation.md 6).
 */
class AppPreferencesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val dir get() = folder.root
    private val scopes = mutableListOf<CoroutineScope>()

    /** A fresh store on the same file, as after an app restart. */
    private fun open(): AppPreferences = AppPreferences(store()) { "PL" }

    private fun store() = CoroutineScope(Dispatchers.IO + SupervisorJob()).let { scope ->
        scopes += scope
        PreferenceDataStoreFactory.create(scope = scope) {
            File(dir, "saltboard_prefs.preferences_pb")
        }
    }

    private suspend fun closeAll() = scopes.forEach { it.coroutineContext[Job]!!.cancelAndJoin() }

    @After
    fun tearDown() {
        scopes.forEach { it.cancel() }
    }

    @Test
    fun showWeightIsOnByDefaultAndRemembered() = runBlocking {
        val first = open()
        assertTrue(first.showWeight.first())
        first.setShowWeight(false)
        assertFalse(first.showWeight.first())
        closeAll()
        assertFalse(open().showWeight.first())
    }

    @Test
    fun theProfilePictureIsOffByDefaultAndRemembered() = runBlocking {
        val first = open()
        assertFalse(first.showProfilePicture.first())
        first.setShowProfilePicture(true)
        closeAll()
        assertTrue(open().showProfilePicture.first())
    }

    @Test
    fun surfModeIsOffByDefaultAndRemembered() = runBlocking {
        val first = open()
        assertFalse(first.surfMode.first())
        first.setSurfMode(true)
        assertTrue(first.surfMode.first())
        // Close the first store before reopening the file (one active DataStore per file).
        scopes.forEach { it.coroutineContext[Job]!!.cancelAndJoin() }
        assertTrue(open().surfMode.first())
    }

    @Test
    fun lastTabAndActivitiesFilterAreRememberedAndClearedOnSignOut() = runBlocking {
        val first = open()
        assertNull(first.lastTab.first())
        assertNull(first.activitiesFilter.first())
        assertNull(first.trendsLength.first())
        first.setLastTab("Trends")
        first.setTrendsLength("Month")
        first.setActivitiesFilter("{\"groups\":[\"Run\"]}")
        closeAll()

        val second = open()
        assertEquals("Trends", second.lastTab.first())
        assertEquals("Month", second.trendsLength.first())
        assertEquals("{\"groups\":[\"Run\"]}", second.activitiesFilter.first())
        second.setActivitiesFilter(null)
        assertNull(second.activitiesFilter.first())
        second.setActivitiesFilter("x")
        second.clearNavigationState()
        assertNull(second.lastTab.first())
        assertNull(second.trendsLength.first())
        assertNull(second.activitiesFilter.first())
    }

    @Test
    fun showSaltboardIsOnByDefaultAndRemembered() = runBlocking {
        val first = open()
        assertTrue(first.shareShowBrand.first())
        first.setShareShowBrand(false)
        assertFalse(first.shareShowBrand.first())
        scopes.forEach { it.coroutineContext[Job]!!.cancelAndJoin() }
        assertFalse(open().shareShowBrand.first())
    }

    @Test
    fun timeFormatIsSystemByDefaultAndRemembered() = runBlocking {
        val first = open()
        assertEquals(ClockFormat.System, first.clockFormat.first())
        first.setClockFormat(ClockFormat.TwelveHour)
        assertEquals(ClockFormat.TwelveHour, first.clockFormat.first())
        scopes.forEach { it.coroutineContext[Job]!!.cancelAndJoin() }
        val reopened = open()
        assertEquals(ClockFormat.TwelveHour, reopened.clockFormat.first())
        reopened.setClockFormat(ClockFormat.TwentyFourHour)
        assertEquals(ClockFormat.TwentyFourHour, reopened.clockFormat.first())
    }

    @Test
    fun theThemeIsThePhonesUntilChosenAndEveryChoiceIsKept() = runBlocking {
        var preferences = open()
        assertEquals(AppTheme.System, preferences.theme.first())
        for (theme in listOf(AppTheme.Dark, AppTheme.Light, AppTheme.System)) {
            preferences.setTheme(theme)
            closeAll()
            preferences = open()
            assertEquals(theme, preferences.theme.first())
        }
    }

    @Test
    fun anUnknownThemeMeansThePhones() = runBlocking {
        val store = store()
        store.edit { it[AppPreferences.KEY_THEME] = "sepia" }
        assertEquals(AppTheme.System, AppPreferences(store) { "PL" }.theme.first())
    }

    @Test
    fun coloursAreCalmByDefaultAndAStoredVividIsKept() = runBlocking {
        val first = open()
        assertEquals(ColorStyle.Calm, first.colorStyle.first())
        first.setColorStyle(ColorStyle.Vivid)
        closeAll()
        assertEquals(ColorStyle.Vivid, open().colorStyle.first())
    }

    /**
     * What an installation that never stored a look setting shows, and one that stored them all.
     */
    @Test
    fun theLookHoldsEveryStoredChoice() = runBlocking {
        val first = open()
        assertEquals(LookSettings(false, ColorStyle.Calm, true, true), first.look.first())
        first.setUseDynamicColor(true)
        first.setColorStyle(ColorStyle.Vivid)
        first.setUseTranslucentBars(false)
        first.setUseSmoothCorners(false)
        closeAll()
        assertEquals(LookSettings(true, ColorStyle.Vivid, false, false), open().look.first())
    }

    @Test
    fun wallpaperColoursAreOffByDefaultAndAStoredOnIsKept() = runBlocking {
        val first = open()
        assertFalse(first.useDynamicColor.first())
        first.setUseDynamicColor(true)
        closeAll()
        assertTrue(open().useDynamicColor.first())
    }

    @Test
    fun translucentBarsAreOnUntilTurnedOffAndEveryStoredChoiceIsKept() = runBlocking {
        val first = open()
        assertTrue(first.useTranslucentBars.first())
        first.setUseTranslucentBars(false)
        closeAll()
        val reopened = open()
        assertFalse(reopened.useTranslucentBars.first())
        reopened.setUseTranslucentBars(true)
        closeAll()
        assertTrue(open().useTranslucentBars.first())
    }

    @Test
    fun todayIsAsItWasUntilItIsArrangedAndAChangeIsKept() = runBlocking {
        val first = open()
        assertEquals(TodayArrangement.Default, first.todayArrangement.first())
        first.editTodayArrangement { it.moved(TodayCard.Sleep, 0) }
        first.editTodayArrangement { it.withCard(TodayCard.Calories, shown = false) }
        closeAll()
        val second = open()
        val kept = second.todayArrangement.first()
        assertEquals(TodayCard.Sleep, kept.order.first())
        assertEquals(setOf(TodayCard.Calories), kept.hidden)
        // As the other settings of the look: the next account keeps it.
        second.clearNavigationState()
        assertEquals(kept, second.todayArrangement.first())
    }

    /** Only what differs is stored, so a later version may change the rest of its default. */
    @Test
    fun theDefaultOfTodayIsNotStored() = runBlocking {
        val store = store()
        val preferences = AppPreferences(store) { "PL" }
        preferences.editTodayArrangement { it.withCard(TodayCard.Spo2, shown = false) }
        val stored = store.data.first().asMap()
        assertEquals(mapOf("today_hidden" to "spo2"), stored.mapKeys { it.key.name })
        preferences.editTodayArrangement { TodayArrangement.Default }
        assertTrue(store.data.first().asMap().isEmpty())
    }

    /** A default may change later: only a choice of the person is written. */
    @Test
    fun readingTheLookStoresNothing() = runBlocking {
        val store = store()
        val preferences = AppPreferences(store) { "PL" }
        preferences.useTranslucentBars.first()
        preferences.useSmoothCorners.first()
        assertTrue(store.data.first().asMap().isEmpty())
    }

    @Test
    fun smoothCornersAreOnByDefaultAndAStoredOffIsKept() = runBlocking {
        val first = open()
        assertTrue(first.useSmoothCorners.first())
        first.setUseSmoothCorners(false)
        closeAll()
        val reopened = open()
        assertFalse(reopened.useSmoothCorners.first())
        reopened.setUseSmoothCorners(true)
        assertTrue(reopened.useSmoothCorners.first())
    }
}
