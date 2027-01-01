// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import io.github.saltboard.BuildConfig
import io.github.saltboard.core.time.AppClock
import io.github.saltboard.core.ui.AppLanguage
import io.github.saltboard.core.ui.map.MapEngine
import io.github.saltboard.data.auth.AccessToken
import io.github.saltboard.data.auth.AccountCodes
import io.github.saltboard.data.auth.CredentialStore
import io.github.saltboard.data.auth.TokenManager
import io.github.saltboard.data.prefs.AppPreferences
import io.github.saltboard.data.prefs.ShareOptionsStore
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.ProfilePicture
import io.github.saltboard.data.update.UpdateChecker
import io.github.saltboard.data.update.UpdateHttp
import io.github.saltboard.di.AppContainer
import io.github.saltboard.testing.FakeAccountCodes
import io.github.saltboard.testing.FakeAppLanguage
import io.github.saltboard.testing.FakeUpdateStore
import io.github.saltboard.testing.InMemoryCredentialStore
import java.io.File
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * The app's [AppContainer] with everything that reaches outside the app replaced: Garmin by a
 * [SyntheticGarminRepository], the key by an in-memory one (signed in unless [signedIn] is
 * false) that any sign-in accepts, the settings by a DataStore file of its own in [dir] (written by
 * [applySettings]), the phone's language list by [systemLocale] (Automatic app language), the
 * update checks by ones that never reach the network, the map by its stand-in ([MapEngine.StandIn]:
 * MapLibre's native library does not run on the JVM, and no tiles are loaded), the time by [clock]
 * ([QaClock]), the codes of accounts by ones without a Keystore ([FakeAccountCodes]), the own
 * profile picture by a drawn one ([QaProfilePicture]), and the Share screen's remembered choices by
 * those of [share]. Everything else (caches, prefetch, FIT extras, session)
 * is the app's own.
 */
open class QaContainer(
    context: Context,
    override val repository: GarminRepository,
    systemLocale: Locale,
    signedIn: Boolean,
    dir: File,
    override val clock: AppClock,
    share: QaShare? = null,
    /** Whether the account has a profile picture; it shows with `show_profile_picture=on`. */
    hasPicture: Boolean = true,
) : AppContainer(context) {
    private val store: DataStore<Preferences> = PreferenceDataStoreFactory.create(
        scope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
        produceFile = { File(dir, "qa.preferences_pb") },
    )

    override val appLanguage: AppLanguage =
        FakeAppLanguage(system = listOf(systemLocale.toLanguageTag()))

    override val preferences: AppPreferences = AppPreferences(store) { systemLocale.country }

    override val profilePicture: ProfilePicture =
        QaProfilePicture(preferences, appScope, hasPicture)

    override val credentials: CredentialStore = InMemoryCredentialStore(signedIn)

    override val tokenManager: TokenManager =
        TokenManager(credentials, { AccessToken("synthetic", Long.MAX_VALUE) }, clock = clock)

    override val accountCodes: AccountCodes = FakeAccountCodes()

    override val mapEngine: MapEngine get() = MapEngine.StandIn

    override val shareOptions: ShareOptionsStore = QaShareOptionsStore(share)

    override val updates: UpdateChecker = UpdateChecker(
        store = FakeUpdateStore(),
        http = OfflineHttp,
        installedVersion = BuildConfig.VERSION_NAME,
        channel = BuildConfig.UPDATE_CHANNEL,
        scope = appScope,
        clock = clock,
    )

    /**
     * Stores [settings] and where a cold start opens the app ([start]): the screen input decides
     * the tab and the length of Trends, not a setting.
     */
    suspend fun applySettings(settings: QaAppSettings, start: QaStart) {
        store.edit {
            settings.applyTo(it)
            it[LAST_TAB] = start.tab.name
            start.length?.let { length -> it[TRENDS_LENGTH] = length.name }
        }
    }

    /** Never reaches the network: every update request fails, so nothing blocks the app. */
    private object OfflineHttp : UpdateHttp {
        override suspend fun get(url: String, accept: String, maxBytes: Long): String? = null
    }

    private companion object {
        /** The app's own keys ([PreferenceSchema]). */
        val LAST_TAB by lazy { key("last_tab") }
        val TRENDS_LENGTH by lazy { key("trends_length") }

        @Suppress("UNCHECKED_CAST")
        private fun key(name: String): Preferences.Key<String> =
            PreferenceSchema.entries.getValue(name).key as Preferences.Key<String>
    }
}
