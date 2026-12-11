// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import android.os.LocaleList
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.prefs.AppPreferences
import java.io.File
import java.nio.file.Files
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

/**
 * [PlatformAppLanguage] on Robolectric (ADR 0014): the platform per-app language round trip on
 * Android 13+ (Robolectric's `LocaleManager` shadow stores the app's locales; it does not recreate
 * the activity, so the picker tests use [io.github.saltboard.testing.FakeAppLanguage]), no choice on
 * Android 12, and the phone's region from the system list even when a per-app language has
 * replaced the process default (the units and formatting regression of #51).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 35], qualifiers = "en-rUS", application = android.app.Application::class)
// Conscrypt off: Robolectric registers it as the JVM-wide first security provider, and this class
// runs before the plain JVM KeystoreCipherTest, whose software AES-GCM must reject a non-AES key.
@ConscryptMode(ConscryptMode.Mode.OFF)
class AppLanguageTest {
    private val language by lazy { PlatformAppLanguage(RuntimeEnvironment.getApplication()) }
    private val defaultLocale: Locale = Locale.getDefault()
    private val defaultList: LocaleList = LocaleList.getDefault()
    private val dir: File = Files.createTempDirectory("app-language").toFile()
    private val storeScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    @After
    fun tearDown() {
        language.set(null)
        Locale.setDefault(defaultLocale)
        LocaleList.setDefault(defaultList)
        AppLocale.unload()
        storeScope.cancel()
        dir.deleteRecursively()
    }

    @Test
    fun theChoiceIsThePlatformPerAppLanguage() {
        assertTrue(language.canChoose)
        assertNull(language.choice())
        language.set("pl")
        assertEquals("pl", language.choice())
        language.set("zh-Hant")
        assertEquals("zh-Hant", language.choice())
        language.set(null)
        assertNull(language.choice())
    }

    @Test
    fun aPerAppLanguageKeepsThePhoneRegion() {
        language.set("pl")
        // What the platform does to the process with a per-app language: its default has no region.
        Locale.setDefault(Locale.forLanguageTag("pl"))
        LocaleList.setDefault(LocaleList.forLanguageTags("pl"))

        assertEquals("US", language.systemRegion())
        val preferences = AppPreferences(
            PreferenceDataStoreFactory.create(scope = storeScope) {
                File(dir, "saltboard_prefs.preferences_pb")
            },
        ) { language.systemRegion() }
        assertEquals(UnitSystem.Imperial, preferences.defaultUnitSystem())
        AppLocale.load(language)
        assertEquals("pl-US", AppLocale.current().toLanguageTag())
    }

    @Test
    @Config(sdk = [31])
    fun android12HasNoChoice() {
        assertFalse(language.canChoose)
        language.set("pl")
        assertNull(language.choice())
        assertEquals("US", language.systemRegion())
    }
}
