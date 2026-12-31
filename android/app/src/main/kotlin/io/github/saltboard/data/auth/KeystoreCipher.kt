// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.auth

import android.content.Context
import android.content.pm.PackageManager
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Encrypts small secrets (API key, token). Abstracted so tests can use a fake. */
interface SecretCipher {
    fun encrypt(plain: String): String

    /** Null if the value cannot be decrypted (e.g. the Keystore key was wiped). */
    fun decrypt(encoded: String): String?

    /**
     * Sign-out: deletes the encryption key itself (crypto-shredding), so any
     * ciphertext left anywhere can never be decrypted again. The next [encrypt] creates a new key.
     * No-op for ciphers without one.
     */
    fun destroyKey() {}
}

/**
 * The Android Keystore operations [KeystoreCipher] needs, behind an interface so its key and
 * fallback decisions are unit-tested with a software fake ([AndroidKeyBackend] is the real one).
 */
interface KeyBackend {
    /** Whether the device has a StrongBox secure element (`FEATURE_STRONGBOX_KEYSTORE`). */
    val strongBoxAvailable: Boolean

    /** The key stored under [alias], or null when there is none. */
    fun existingKey(alias: String): SecretKey?

    /**
     * Generates (and stores) a non-exportable AES-256-GCM key under [alias], in StrongBox when
     * [strongBox]. Throws when that is not possible (`StrongBoxUnavailableException` and other
     * Keystore errors).
     */
    fun generate(alias: String, strongBox: Boolean): SecretKey

    /** Deletes [alias] if it exists. */
    fun delete(alias: String)
}

/**
 * AES-256/GCM with a non-exportable key in the Android Keystore, StrongBox-backed when the phone
 * has a StrongBox (a separate secure chip, harder to extract keys from), otherwise TEE-backed.
 * Uses the Keystore directly instead of the deprecated EncryptedSharedPreferences.
 *
 * Output: [PREFIX] + Base64(iv || ciphertext+tag) with the [KEY_ALIAS] key; a value without the
 * prefix is not ours and does not decrypt.
 *
 * Deliberately no `setUnlockedDeviceRequired(true)`: the background refresh (`FreshDataWorker`)
 * decrypts the token while the phone is locked. StrongBox is slower than the TEE, but
 * [TokenManager] keeps the token in memory, so the cost is paid about once per process.
 */
class KeystoreCipher(private val backend: KeyBackend) : SecretCipher {

    /**
     * The current key, created on first use: StrongBox when available and working, else the TEE.
     */
    @Synchronized
    private fun currentKey(): SecretKey {
        backend.existingKey(KEY_ALIAS)?.let { return it }
        if (backend.strongBoxAvailable) {
            // Any StrongBox failure (StrongBoxUnavailableException, an implementation that cannot
            // do AES-256-GCM) falls back to the TEE: StrongBox must never lock the user out.
            val strongBoxKey = runCatching { backend.generate(KEY_ALIAS, strongBox = true) }
                .getOrNull()
                ?.takeIf { worksForGcm(it) }
            if (strongBoxKey != null) return strongBoxKey
            val _ = runCatching { backend.delete(KEY_ALIAS) }
        }
        return backend.generate(KEY_ALIAS, strongBox = false)
    }

    /**
     * Round trip with a throw-away value: a key that cannot encrypt must never guard the secret.
     */
    private fun worksForGcm(key: SecretKey): Boolean = runCatching {
        val probe = "probe".toByteArray(Charsets.UTF_8)
        open(key, seal(key, probe)).contentEquals(probe)
    }.getOrDefault(false)

    override fun encrypt(plain: String): String {
        val sealed = seal(currentKey(), plain.toByteArray(Charsets.UTF_8))
        return PREFIX + Base64.getEncoder().encodeToString(sealed)
    }

    override fun decrypt(encoded: String): String? = runCatching {
        // Decryption never creates a key: without its own key a value is lost anyway.
        if (!encoded.startsWith(PREFIX)) return@runCatching null
        val key = backend.existingKey(KEY_ALIAS) ?: return@runCatching null
        val sealed = Base64.getDecoder().decode(encoded.removePrefix(PREFIX))
        String(open(key, sealed), Charsets.UTF_8)
    }.getOrNull()

    @Synchronized
    override fun destroyKey() {
        // May fail silently: CredentialStore.clear removes the encrypted values first.
        val _ = runCatching { backend.delete(KEY_ALIAS) }
    }

    private fun seal(key: SecretKey, plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        return cipher.iv + cipher.doFinal(plain)
    }

    private fun open(key: SecretKey, sealed: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, sealed, 0, IV_LENGTH))
        return cipher.doFinal(sealed, IV_LENGTH, sealed.size - IV_LENGTH)
    }

    companion object {
        /** Keystore alias of the secrets key (StrongBox when available). */
        const val KEY_ALIAS = "saltboard_secrets_v2"

        /** Marks ciphertext of the [KEY_ALIAS] key; Base64 never contains ':'. */
        const val PREFIX = "v2:"

        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_LENGTH = 12
        private const val TAG_BITS = 128

        /** The cipher on the real Keystore, StrongBox-backed when [context]'s device has one. */
        fun create(context: Context): KeystoreCipher = KeystoreCipher(
            AndroidKeyBackend(
                strongBoxAvailable = context.packageManager
                    .hasSystemFeature(PackageManager.FEATURE_STRONGBOX_KEYSTORE),
            ),
        )
    }
}

/** [KeyBackend] on the Android Keystore (`AndroidKeyStore` provider). */
class AndroidKeyBackend(override val strongBoxAvailable: Boolean) : KeyBackend {
    private fun keyStore(): KeyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    override fun existingKey(alias: String): SecretKey? =
        (keyStore().getEntry(alias, null) as? KeyStore.SecretKeyEntry)?.secretKey

    override fun generate(alias: String, strongBox: Boolean): SecretKey {
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setIsStrongBoxBacked(strongBox)
                .build(),
        )
        return generator.generateKey()
    }

    override fun delete(alias: String) {
        val keyStore = keyStore()
        if (keyStore.containsAlias(alias)) keyStore.deleteEntry(alias)
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
    }
}
