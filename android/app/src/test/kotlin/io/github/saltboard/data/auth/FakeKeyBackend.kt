// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.auth

import java.security.SecureRandom
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

/**
 * Software stand-in for the Android Keystore: AES keys in a map. [strongBoxFailure] simulates
 * `StrongBoxUnavailableException`; [strongBoxBroken] returns a StrongBox key that cannot do
 * AES-GCM.
 */
class FakeKeyBackend(
    override val strongBoxAvailable: Boolean = false,
    var strongBoxFailure: Boolean = false,
    var strongBoxBroken: Boolean = false,
    var generateFailure: Boolean = false,
) : KeyBackend {
    val keys = mutableMapOf<String, SecretKey>()

    /** Every [generate] call: alias and whether StrongBox was asked for. */
    val generated = mutableListOf<Pair<String, Boolean>>()

    override fun existingKey(alias: String): SecretKey? = keys[alias]

    override fun generate(alias: String, strongBox: Boolean): SecretKey {
        generated += alias to strongBox
        if (generateFailure) throw IllegalStateException("Keystore unavailable")
        if (strongBox && strongBoxFailure) throw IllegalStateException("StrongBox unavailable")
        val broken = strongBox && strongBoxBroken
        // A broken key has no valid AES length, so every security provider rejects it for AES-GCM,
        // not only the JDK's, which also checks the algorithm name (Robolectric tests can register
        // another provider for the whole test JVM).
        val bytes = ByteArray(if (broken) BROKEN_KEY_BYTES else AES_KEY_BYTES)
        SecureRandom().nextBytes(bytes)
        val key = SecretKeySpec(bytes, if (broken) "HmacSHA256" else "AES")
        keys[alias] = key
        return key
    }

    override fun delete(alias: String) {
        keys.remove(alias)
    }

    private companion object {
        const val AES_KEY_BYTES = 32
        const val BROKEN_KEY_BYTES = 7
    }
}
