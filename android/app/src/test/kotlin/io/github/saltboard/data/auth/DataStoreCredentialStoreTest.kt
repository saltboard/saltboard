// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.auth

import io.github.saltboard.testing.TestContext
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The credential store keeps only ciphertext on disk: the key and the
 * token never appear in the file, and sign-out wipes both and destroys the cipher key. Synthetic
 * key and token; the Keystore cipher is replaced by a reversible fake.
 */
class DataStoreCredentialStoreTest {
    /** Reverses and tags the text; forgets everything after [destroyKey]. */
    private class FakeCipher : SecretCipher {
        var destroyed = 0

        override fun encrypt(plain: String): String = "enc:" + plain.reversed()

        override fun decrypt(encoded: String): String? = if (destroyed > 0 ||
            !encoded.startsWith("enc:")
        ) {
            null
        } else {
            encoded.removePrefix("enc:").reversed()
        }

        override fun destroyKey() {
            destroyed++
        }
    }

    private val key = "synthetic-personal-api-key-0001"
    private val token = AccessToken("synthetic-access-token-0001", 1_800_000_000_000L)

    /** The store's file under the test context's files folder. */
    private fun storeFile(): File =
        File(TestContext.shared.filesDir, "datastore/saltboard_secure.preferences_pb")

    @Test
    fun keyAndTokenAreStoredEncryptedAndWipedOnSignOut() = runBlocking {
        val cipher = FakeCipher()
        val store = DataStoreCredentialStore(TestContext.shared, cipher)
        store.clear()
        cipher.destroyed = 0
        assertFalse(store.hasApiKey.first())

        store.saveApiKey("  $key ")
        store.saveToken(token)

        assertTrue(store.hasApiKey.first())
        assertEquals(key, store.apiKey())
        assertEquals(token, store.token())
        val onDisk = storeFile().readBytes().toString(Charsets.ISO_8859_1)
        assertFalse("the key is never stored in plain text", key in onDisk)
        assertFalse("the token is never stored in plain text", token.value in onDisk)

        store.clearToken()
        assertNull(store.token())
        assertEquals(key, store.apiKey())

        store.clear()
        assertFalse(store.hasApiKey.first())
        assertNull(store.apiKey())
        assertEquals(1, cipher.destroyed)
    }

    @Test
    fun anUnreadableTokenIsNoToken() = runBlocking {
        val cipher = FakeCipher()
        val store = DataStoreCredentialStore(TestContext.shared, cipher)
        store.saveToken(token)
        // The Keystore key is gone (e.g. after a restore): the ciphertext cannot be read.
        cipher.destroyed = 1
        assertNull(store.token())
        cipher.destroyed = 0
        store.clear()
    }
}
