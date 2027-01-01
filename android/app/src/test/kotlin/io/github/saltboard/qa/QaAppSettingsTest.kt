// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.saltboard.data.model.ColorStyle
import io.github.saltboard.data.model.TodayCard
import io.github.saltboard.data.prefs.AppPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * The `app_settings` input against the app's real preference keys ([PreferenceSchema]): every key
 * of `AppPreferences` is accepted with its type, anything else fails with the list of keys.
 */
class QaAppSettingsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun failure(text: String): String =
        assertThrows(QaInputException::class.java) { QaAppSettings.parse(text) }.message.orEmpty()

    /** The app's preferences after a render stored [text], as `QaContainer.applySettings` does. */
    private fun <T> renderedWith(text: String, read: suspend AppPreferences.() -> T): T {
        val dir = folder.newFolder()
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        return try {
            val store = PreferenceDataStoreFactory.create(scope = scope) {
                dir.resolve("qa.preferences_pb")
            }
            runBlocking {
                store.edit { QaAppSettings.parse(text).applyTo(it) }
                AppPreferences(store) { "US" }.read()
            }
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun schemaIsReadFromAppPreferences() {
        val types = PreferenceSchema.entries.mapValues { it.value.type }
        assertEquals(PreferenceSchema.Type.Boolean, types["use_translucent_bars"])
        assertEquals(PreferenceSchema.Type.Boolean, types["use_smooth_corners"])
        assertEquals(PreferenceSchema.Type.Boolean, types["use_dynamic_color"])
        assertEquals(PreferenceSchema.Type.Boolean, types["surf_mode"])
        assertEquals(PreferenceSchema.Type.Boolean, types["show_weight"])
        assertEquals(PreferenceSchema.Type.String, types["units"])
        assertEquals(PreferenceSchema.Type.String, types["clock_format"])
        assertEquals(PreferenceSchema.Type.String, types["last_tab"])
    }

    @Test
    fun knownValuesNameRealStringSettings() {
        QaAppSettings.KNOWN_VALUES.keys.forEach {
            assertEquals(it, PreferenceSchema.Type.String, PreferenceSchema.entries[it]?.type)
        }
    }

    @Test
    fun settingsAreParsedAndWritten() {
        val settings = QaAppSettings.parse(
            "use_translucent_bars=off, units=imperial clock_format=24h,show_weight=OFF",
        )
        assertEquals(false, settings["use_translucent_bars"])
        assertEquals("imperial", settings["units"])
        assertEquals(false, settings["show_weight"])
        val preferences = mutablePreferencesOf()
        settings.applyTo(preferences)
        assertEquals(false, preferences[booleanPreferencesKey("use_translucent_bars")])
        assertEquals("24h", preferences[stringPreferencesKey("clock_format")])
        assertEquals(false, preferences[booleanPreferencesKey("show_weight")])
    }

    @Test
    fun emptyInputSetsNothing() {
        assertTrue(QaAppSettings.parse(" , ").values.isEmpty())
    }

    @Test
    fun unknownKeyFailsWithAHintAndTheKeys() {
        val message = failure("translucent_bars=on")
        assertTrue(message, message.contains("Unknown app setting 'translucent_bars'"))
        assertTrue(message, message.contains("Did you mean 'use_translucent_bars'?"))
        assertTrue(message, message.contains("surf_mode (boolean)"))
    }

    @Test
    fun badValuesFailWithWhatIsExpected() {
        assertTrue(failure("surf_mode=maybe").contains("expected on or off"))
        assertTrue(failure("units=furlongs").contains("expected metric or imperial"))
        assertTrue(failure("clock_format=13h").contains("24h"))
        assertTrue(failure("color_style=loud").contains("expected calm or vivid"))
        assertTrue(failure("theme=sepia").contains("expected system or light or dark"))
        assertTrue(failure("last_tab=Home").contains("Trends"))
        assertTrue(failure("trends_length=Year").contains("Month"))
        assertTrue(failure("units").contains("not key=value"))
        assertTrue(failure("=on").contains("not key=value"))
    }

    @Test
    fun theCardsOfTodayAreTakenByTheirIds() {
        val read = renderedWith("today_order=sleep.vitals.calories, today_hidden=spo2.hr") {
            todayArrangement.first()
        }
        assertEquals(setOf(TodayCard.Spo2, TodayCard.HeartRate), read.hidden)
        val named = listOf(TodayCard.Sleep, TodayCard.Vitals, TodayCard.Calories)
        assertEquals(named, read.order.filter { it in named })
        val none = renderedWith("today_hidden=all") { todayArrangement.first() }
        assertEquals(emptyList<TodayCard>(), none.shown)
        assertEquals(TodayCard.entries, none.order)
        assertTrue(failure("today_order=sleep.steps").contains("body-battery"))
        assertTrue(failure("today_hidden=sleep.sleep").contains("each once"))
        // Publish evidence takes 64 characters: every card but one, which then keeps its place.
        val longest = TodayCard.entries.dropLast(1).joinToString(".") { it.id }
        assertTrue(longest, longest.length <= 64)
    }

    @Test
    fun coloursFollowTheAppDefaultAndCanBeSwitched() {
        assertEquals(ColorStyle.Calm, renderedWith("") { colorStyle.first() })
        val vivid = renderedWith("color_style=vivid") { colorStyle.first() }
        assertEquals(ColorStyle.Vivid, vivid)
    }

    @Test
    fun experimentalLooksFollowTheAppDefaultsAndCanBeSwitched() {
        val defaults = renderedWith("") { useTranslucentBars.first() to useSmoothCorners.first() }
        assertEquals(true to true, defaults)
        val switched = renderedWith("use_translucent_bars=off, use_smooth_corners=off") {
            useTranslucentBars.first() to useSmoothCorners.first()
        }
        assertEquals(false to false, switched)
    }
}
