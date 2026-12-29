// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.update

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.saltboard.data.prefs.appDataStore
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

/**
 * Everything the update checks remember (ADR 0011). No personal data: versions, URLs and times.
 * Times are epoch milliseconds.
 */
data class UpdateRecord(
    /** The last `app-versions.json` that parsed, verbatim; re-read on every start. */
    val versionsJson: String? = null,
    val versionsCheckedAt: Long? = null,
    val versionsAttemptAt: Long? = null,
    /** The `recommended` version whose banner the user closed. */
    val dismissedRecommended: String? = null,
    /** [UpdateCheckMode.key] the stored release result was found with. */
    val releasesMode: String? = null,
    val releasesCheckedAt: Long? = null,
    val releasesAttemptAt: Long? = null,
    /** Newest release newer than the app at the last check; null when up to date. */
    val availableVersion: String? = null,
    val availableUrl: String? = null,
    /** The available version whose card the user closed. */
    val dismissedAvailable: String? = null,
)

/** Storage of [UpdateRecord] and the update-check setting; a fake in tests. */
interface UpdateStore {
    val record: Flow<UpdateRecord>

    val mode: Flow<UpdateCheckMode>

    suspend fun update(transform: (UpdateRecord) -> UpdateRecord)

    suspend fun setMode(mode: UpdateCheckMode)

    /**
     * "Reset to defaults": the check is off, and what it found and every closed card are forgotten.
     * The required-update file and its times stay, so a reset never lifts a required update.
     */
    suspend fun reset()
}

private val Context.updatesDataStore: DataStore<Preferences> by appDataStore(
    name = "saltboard_updates",
)

/**
 * [UpdateStore] in its own DataStore file (`saltboard_updates`), so a read error there can never
 * touch the other settings. Not wiped on sign-out: it holds no personal data. A read error gives
 * the empty record (no notice), never an exception.
 */
class DataStoreUpdateStore internal constructor(private val store: DataStore<Preferences>) :
    UpdateStore {
    constructor(context: Context) : this(context.applicationContext.updatesDataStore)

    private val data: Flow<Preferences> = store.data.catch { error ->
        if (error is IOException) emit(emptyPreferences()) else throw error
    }

    override val record: Flow<UpdateRecord> = data.map { it.toRecord() }

    override val mode: Flow<UpdateCheckMode> = data.map {
        UpdateCheckMode.fromKey(it[KEY_MODE])
    }

    override suspend fun update(transform: (UpdateRecord) -> UpdateRecord) {
        store.edit { prefs -> prefs.write(transform(prefs.toRecord())) }
    }

    override suspend fun setMode(mode: UpdateCheckMode) {
        store.edit { it[KEY_MODE] = mode.key }
    }

    override suspend fun reset() {
        store.edit { prefs ->
            (prefs.asMap().keys - KEPT_ON_RESET).forEach { prefs.remove(it) }
        }
    }

    private fun Preferences.toRecord() = UpdateRecord(
        versionsJson = this[KEY_VERSIONS_JSON],
        versionsCheckedAt = this[KEY_VERSIONS_CHECKED],
        versionsAttemptAt = this[KEY_VERSIONS_ATTEMPT],
        dismissedRecommended = this[KEY_DISMISSED_RECOMMENDED],
        releasesMode = this[KEY_RELEASES_MODE],
        releasesCheckedAt = this[KEY_RELEASES_CHECKED],
        releasesAttemptAt = this[KEY_RELEASES_ATTEMPT],
        availableVersion = this[KEY_AVAILABLE_VERSION],
        availableUrl = this[KEY_AVAILABLE_URL],
        dismissedAvailable = this[KEY_DISMISSED_AVAILABLE],
    )

    private fun MutablePreferences.write(record: UpdateRecord) {
        put(KEY_VERSIONS_JSON, record.versionsJson)
        put(KEY_VERSIONS_CHECKED, record.versionsCheckedAt)
        put(KEY_VERSIONS_ATTEMPT, record.versionsAttemptAt)
        put(KEY_DISMISSED_RECOMMENDED, record.dismissedRecommended)
        put(KEY_RELEASES_MODE, record.releasesMode)
        put(KEY_RELEASES_CHECKED, record.releasesCheckedAt)
        put(KEY_RELEASES_ATTEMPT, record.releasesAttemptAt)
        put(KEY_AVAILABLE_VERSION, record.availableVersion)
        put(KEY_AVAILABLE_URL, record.availableUrl)
        put(KEY_DISMISSED_AVAILABLE, record.dismissedAvailable)
    }

    /** Stores [value], or removes [key] when it is null. */
    private fun <T> MutablePreferences.put(key: Preferences.Key<T>, value: T?) {
        if (value == null) remove(key) else set(key, value)
    }

    internal companion object {
        val KEY_MODE = stringPreferencesKey("update_check_mode")
        val KEY_VERSIONS_JSON = stringPreferencesKey("versions_json")
        val KEY_VERSIONS_CHECKED = longPreferencesKey("versions_checked_at")
        val KEY_VERSIONS_ATTEMPT = longPreferencesKey("versions_attempt_at")
        val KEY_DISMISSED_RECOMMENDED = stringPreferencesKey("dismissed_recommended")
        val KEY_RELEASES_MODE = stringPreferencesKey("releases_mode")
        val KEY_RELEASES_CHECKED = longPreferencesKey("releases_checked_at")
        val KEY_RELEASES_ATTEMPT = longPreferencesKey("releases_attempt_at")
        val KEY_AVAILABLE_VERSION = stringPreferencesKey("available_version")
        val KEY_AVAILABLE_URL = stringPreferencesKey("available_url")
        val KEY_DISMISSED_AVAILABLE = stringPreferencesKey("dismissed_available")

        /** The required-update file and when it was asked for ([reset]). */
        val KEPT_ON_RESET: Set<Preferences.Key<*>> =
            setOf(KEY_VERSIONS_JSON, KEY_VERSIONS_CHECKED, KEY_VERSIONS_ATTEMPT)
    }
}
