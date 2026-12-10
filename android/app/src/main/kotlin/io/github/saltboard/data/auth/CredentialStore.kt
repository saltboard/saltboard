// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.auth

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.saltboard.data.json.GarminJson
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Stores the Personal API key and the cached access token. */
interface CredentialStore {
    /** Emits true while an API key is stored. */
    val hasApiKey: Flow<Boolean>

    suspend fun apiKey(): String?
    suspend fun saveApiKey(key: String)
    suspend fun token(): AccessToken?
    suspend fun saveToken(token: AccessToken)
    suspend fun clearToken()

    /** Logout: removes key and token, and destroys the key that encrypted them. */
    suspend fun clear()
}

private val Context.secureDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "saltboard_secure",
)

/**
 * DataStore holding only ciphertext: values are encrypted with [SecretCipher] (Android Keystore
 * AES/GCM, StrongBox when available). The key persists until logout. Never log the values.
 */
class DataStoreCredentialStore(
    context: Context,
    private val cipher: SecretCipher = KeystoreCipher.create(context.applicationContext),
) : CredentialStore {
    private val store = context.applicationContext.secureDataStore

    override val hasApiKey: Flow<Boolean> = store.data.map {
        it[KEY_API_KEY] != null
    }.distinctUntilChanged()

    override suspend fun apiKey(): String? = store.data.first()[KEY_API_KEY]?.let(cipher::decrypt)

    override suspend fun saveApiKey(key: String) {
        val encrypted = cipher.encrypt(key.trim())
        store.edit { it[KEY_API_KEY] = encrypted }
    }

    override suspend fun token(): AccessToken? = store.data.first()[KEY_TOKEN]
        ?.let(cipher::decrypt)
        ?.let { json ->
            runCatching { GarminJson.decodeFromString(AccessToken.serializer(), json) }
                .getOrNull()
        }

    override suspend fun saveToken(token: AccessToken) {
        val encrypted = cipher.encrypt(GarminJson.encodeToString(AccessToken.serializer(), token))
        store.edit { it[KEY_TOKEN] = encrypted }
    }

    override suspend fun clearToken() {
        store.edit { it.remove(KEY_TOKEN) }
    }

    override suspend fun clear() {
        store.edit { it.clear() }
        cipher.destroyKey()
    }

    private companion object {
        val KEY_API_KEY = stringPreferencesKey("api_key")
        val KEY_TOKEN = stringPreferencesKey("access_token")
    }
}
