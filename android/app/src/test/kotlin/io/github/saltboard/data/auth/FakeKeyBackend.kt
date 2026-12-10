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
        val bytes = ByteArray(32).also(SecureRandom()::nextBytes)
        val key = SecretKeySpec(bytes, if (strongBox && strongBoxBroken) "HmacSHA256" else "AES")
        keys[alias] = key
        return key
    }

    override fun delete(alias: String) {
        keys.remove(alias)
    }
}
