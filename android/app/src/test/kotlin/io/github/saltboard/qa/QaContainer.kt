// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import io.github.saltboard.BuildConfig
import io.github.saltboard.core.ui.AppLanguage
import io.github.saltboard.data.auth.CredentialStore
import io.github.saltboard.data.prefs.AppPreferences
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.update.UpdateCheckMode
import io.github.saltboard.data.update.UpdateChecker
import io.github.saltboard.data.update.UpdateHttp
import io.github.saltboard.data.update.UpdateRecord
import io.github.saltboard.data.update.UpdateStore
import io.github.saltboard.di.AppContainer
import io.github.saltboard.testing.FakeAppLanguage
import io.github.saltboard.testing.InMemoryCredentialStore
import java.io.File
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * The app's [AppContainer] with everything that reaches outside the app replaced: Garmin by a
 * [SyntheticGarminRepository], the key by an in-memory one (signed in unless [signedIn] is
 * false), the settings by a DataStore file of its own in [dir] (written by [applySettings]), the
 * phone's language list by [systemLocale] (Automatic app language), and the update checks by
 * ones that never reach the network. Everything else (caches, prefetch, FIT extras, session) is
 * the app's own.
 */
class QaContainer(
    context: Context,
    override val repository: GarminRepository,
    systemLocale: Locale,
    signedIn: Boolean,
    dir: File,
) : AppContainer(context) {
    private val store: DataStore<Preferences> = PreferenceDataStoreFactory.create(
        scope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
        produceFile = { File(dir, "qa.preferences_pb") },
    )

    override val appLanguage: AppLanguage =
        FakeAppLanguage(system = listOf(systemLocale.toLanguageTag()))

    override val preferences: AppPreferences = AppPreferences(store) { systemLocale.country }

    override val credentials: CredentialStore = InMemoryCredentialStore(signedIn)

    override val updates: UpdateChecker = UpdateChecker(
        store = MemoryUpdateStore(),
        http = OfflineHttp,
        installedVersion = BuildConfig.VERSION_NAME,
        channel = BuildConfig.UPDATE_CHANNEL,
        scope = appScope,
    )

    /**
     * Stores [settings] and the tab a cold start opens ([lastTab], a `TopLevelDestination` name).
     */
    suspend fun applySettings(settings: QaAppSettings, lastTab: String?) {
        store.edit {
            settings.applyTo(it)
            if (lastTab != null) it[LAST_TAB] = lastTab
        }
    }

    /** Never reaches the network: every update request fails, so nothing blocks the app. */
    private object OfflineHttp : UpdateHttp {
        override suspend fun get(url: String, accept: String, maxBytes: Long): String? = null
    }

    /** Update state in memory: checks Off, nothing found. */
    private class MemoryUpdateStore : UpdateStore {
        private val records = MutableStateFlow(UpdateRecord())
        private val modes = MutableStateFlow(UpdateCheckMode.Off)
        override val record: Flow<UpdateRecord> = records
        override val mode: Flow<UpdateCheckMode> = modes

        override suspend fun update(transform: (UpdateRecord) -> UpdateRecord) {
            records.value = transform(records.value)
        }

        override suspend fun setMode(mode: UpdateCheckMode) {
            modes.value = mode
        }
    }

    private companion object {
        /** The real key ([PreferenceSchema]): the screen input decides the tab, not a setting. */
        val LAST_TAB by lazy {
            @Suppress("UNCHECKED_CAST")
            (PreferenceSchema.entries.getValue("last_tab").key as Preferences.Key<String>)
        }
    }
}
