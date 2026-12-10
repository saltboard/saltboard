// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.auth

import io.github.saltboard.data.auth.KeystoreCipher.Companion.KEY_ALIAS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** StrongBox when available, a graceful fallback to the TEE, and sign-out deletes the key. */
class KeystoreCipherTest {
    private fun roundTrip(backend: FakeKeyBackend): String {
        val cipher = KeystoreCipher(backend)
        val encoded = cipher.encrypt(SECRET)
        assertTrue(encoded.startsWith(KeystoreCipher.PREFIX))
        assertFalse(encoded.contains(SECRET))
        assertEquals(SECRET, cipher.decrypt(encoded))
        return encoded
    }

    @Test
    fun usesStrongBoxWhenTheDeviceHasOne() {
        val backend = FakeKeyBackend(strongBoxAvailable = true)
        roundTrip(backend)
        assertEquals(listOf(KEY_ALIAS to true), backend.generated)
    }

    @Test
    fun withoutStrongBoxTheTeeKeyIsUsed() {
        val backend = FakeKeyBackend(strongBoxAvailable = false)
        roundTrip(backend)
        assertEquals(listOf(KEY_ALIAS to false), backend.generated)
    }

    @Test
    fun fallsBackToTheTeeWhenStrongBoxIsUnavailable() {
        val backend = FakeKeyBackend(strongBoxAvailable = true, strongBoxFailure = true)
        roundTrip(backend)
        assertEquals(listOf(KEY_ALIAS to true, KEY_ALIAS to false), backend.generated)
    }

    @Test
    fun fallsBackToTheTeeWhenTheStrongBoxKeyCannotEncrypt() {
        val backend = FakeKeyBackend(strongBoxAvailable = true, strongBoxBroken = true)
        roundTrip(backend)
        assertEquals(listOf(KEY_ALIAS to true, KEY_ALIAS to false), backend.generated)
        assertEquals("AES", backend.keys.getValue(KEY_ALIAS).algorithm)
    }

    @Test
    fun theKeyIsCreatedOnceAndReused() {
        val backend = FakeKeyBackend(strongBoxAvailable = true)
        val cipher = KeystoreCipher(backend)
        val first = cipher.encrypt(SECRET)
        val second = KeystoreCipher(backend).encrypt(SECRET)
        assertEquals(1, backend.generated.size)
        assertEquals(SECRET, cipher.decrypt(second))
        assertEquals(SECRET, KeystoreCipher(backend).decrypt(first))
    }

    @Test
    fun decryptionWithoutItsKeyIsNullAndCreatesNothing() {
        val backend = FakeKeyBackend(strongBoxAvailable = true)
        val encoded = KeystoreCipher(backend).encrypt(SECRET)
        backend.keys.clear()
        backend.generated.clear()
        assertNull(KeystoreCipher(backend).decrypt(encoded))
        assertNull(KeystoreCipher(backend).decrypt("not base64 at all"))
        assertTrue(backend.generated.isEmpty())
    }

    @Test
    fun valuesWithoutThePrefixDoNotDecrypt() {
        val backend = FakeKeyBackend()
        val cipher = KeystoreCipher(backend)
        val encoded = cipher.encrypt(SECRET)
        assertNull(cipher.decrypt(encoded.removePrefix(KeystoreCipher.PREFIX)))
    }

    @Test
    fun signOutDeletesTheKey() {
        val backend = FakeKeyBackend()
        val cipher = KeystoreCipher(backend)
        val encoded = cipher.encrypt(SECRET)
        cipher.destroyKey()
        assertTrue(backend.keys.isEmpty())
        assertNull(cipher.decrypt(encoded))
    }

    private companion object {
        const val SECRET = "personal-api-key-0123456789"
    }
}
