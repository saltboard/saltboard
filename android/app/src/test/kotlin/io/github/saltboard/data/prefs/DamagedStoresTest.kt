// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.auth.AccessToken
import io.github.saltboard.data.auth.AuthState
import io.github.saltboard.data.auth.DataStoreCredentialStore
import io.github.saltboard.data.auth.LocalDataWiper
import io.github.saltboard.data.auth.SecretCipher
import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.data.auth.SessionManager
import io.github.saltboard.data.auth.TokenManager
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.testing.TestContext
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test

private val Context.settingsStore: DataStore<Preferences> by appDataStore("damaged_settings")
private val Context.cutStore: DataStore<Preferences> by appDataStore("cut_settings")
private val Context.keyStore: DataStore<Preferences> by appDataStore(
    "damaged_key",
    whenDamaged = DataStoreCredentialStore.DAMAGED,
)

/**
 * A damaged DataStore file never stops the app (#372): the settings start from their defaults and
 * can be changed again, and a damaged key store leads to Login through the sign-out, which wipes
 * the person's data. The stores are made by [appDataStore], as all of the app are.
 */
class DamagedStoresTest {
    private val context = TestContext.shared

    private fun file(name: String) =
        File(context.filesDir, "datastore/$name.preferences_pb").apply { parentFile!!.mkdirs() }

    /** Zeros, as a file system can leave them after a power loss. */
    private fun damage(name: String) = file(name).writeBytes(ByteArray(64))

    @Test
    fun damagedSettingsStartFromTheDefaults() = runBlocking {
        damage("damaged_settings")
        val settings = AppPreferences(context.settingsStore) { "PL" }
        assertEquals(AppPreferences.DEFAULT_COLOR_STYLE, settings.look.first().colorStyle)
        assertEquals(UnitSystem.Metric, settings.unitSystem.first())

        settings.setUnitSystem(UnitSystem.Imperial)
        assertEquals(UnitSystem.Imperial, settings.unitSystem.first())
        assertFalse("still damaged", file("damaged_settings").readBytes().all { it == 0.toByte() })
    }

    /** The first bytes of a real file: a write that was cut off. */
    @Test
    fun aCutFileTakesANewChoiceFirst() = runBlocking {
        file("cut_settings").writeBytes(byteArrayOf(0x0A, 0x20, 0x0A, 0x05, 0x75, 0x6E))
        val settings = AppPreferences(context.cutStore) { "PL" }
        settings.setUnitSystem(UnitSystem.Imperial)
        assertEquals(UnitSystem.Imperial, settings.unitSystem.first())
    }

    @Test
    fun aDamagedKeyStoreSignsOutAndTakesANewKey() = runBlocking {
        damage("damaged_key")
        val store = DataStoreCredentialStore(context.keyStore, MarkingCipher)
        val tokens = TokenManager(store, { AccessToken("synthetic-token", Long.MAX_VALUE) })
        val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
        var wiped = 0
        try {
            val wiper = LocalDataWiper { wiped++ }
            val fence = SessionFence()
            val session = SessionManager(store, tokens, scope, fence, listOf(wiper))
            assertNull(store.apiKey())
            assertNull(store.token())
            try {
                tokens.validToken()
                fail("a token without a key")
            } catch (e: GarminException.NoApiKey) {
                session.reportAuthFailure(e, fence.session())
            }
            session.authState.first { it == AuthState.SignedOut }
            session.awaitAuthSignOut()
            assertEquals("the person's data is wiped", 1, wiped)

            session.signIn(KEY)
            assertEquals(AuthState.SignedIn, session.authState.first { it == AuthState.SignedIn })
            assertEquals(KEY, store.apiKey())
            assertFalse("the key in plain text", KEY in file("damaged_key").readText())
        } finally {
            scope.cancel()
        }
    }

    /** A store made by hand would have no answer to a damaged file. */
    @Test
    fun everyDataStoreIsMadeInOnePlace() {
        val sources = listOf(File("src/main/kotlin"), File("app/src/main/kotlin"))
            .first { it.isDirectory }
        val makers = sources.walkTopDown().filter { it.extension == "kt" }
            .filter { MAKES_A_STORE.containsMatchIn(it.readText()) }
            .map { it.name }.toList()
        assertEquals(listOf("AppDataStore.kt"), makers)
    }

    /** Reverses the text; anything without its mark does not decrypt, as with the Keystore. */
    private object MarkingCipher : SecretCipher {
        override fun encrypt(plain: String): String = "enc:" + plain.reversed()

        override fun decrypt(encoded: String): String? =
            encoded.takeIf { it.startsWith("enc:") }?.removePrefix("enc:")?.reversed()
    }

    private companion object {
        const val KEY = "synthetic-personal-api-key-0002"
        val MAKES_A_STORE = Regex("""\bpreferencesDataStore\(|\bdataStore\(|DataStoreFactory\b""")
    }
}
