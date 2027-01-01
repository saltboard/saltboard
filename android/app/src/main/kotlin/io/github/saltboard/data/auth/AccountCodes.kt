// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.auth

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey

/**
 * Garmin's number of an account, from its own activity list. Account data, so [toString] does not
 * tell it, and it is never stored: what the phone keeps is its code ([AccountCodes]).
 */
@JvmInline
value class AccountNumber(internal val value: Long) {
    override fun toString(): String = "AccountNumber(***)"
}

/**
 * Turns an account's number into a code that tells one account from another and that nobody can
 * turn back: a hash keyed with a secret of this phone. A plain hash would not do, as all numbers
 * can be tried. Calls are blocking, and none throws: a code that cannot be made is null, which
 * means that the account is not known.
 */
interface AccountCodes {
    /** Whether the secret that made the earlier codes is still there. */
    fun hasKey(): Boolean

    /**
     * The code of [account]. Without the secret a new one is made only with [create]: its codes
     * match no earlier one, so whoever compares must not create.
     */
    fun of(account: AccountNumber, create: Boolean): String?

    /** Deletes the secret, so that a code left anywhere says nothing. */
    fun forget()
}

/**
 * [AccountCodes] as HMAC-SHA256 with a key of its own in the Android Keystore that cannot be
 * exported. It guards a number, not a credential, so it stays in the phone's default secure
 * hardware and does not ask for StrongBox as [KeystoreCipher] does.
 */
class KeystoreAccountCodes : AccountCodes {
    override fun hasKey(): Boolean = runCatching { existingKey() != null }.getOrDefault(false)

    override fun of(account: AccountNumber, create: Boolean): String? = runCatching {
        val key = existingKey() ?: if (create) generateKey() else return@runCatching null
        Mac.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256)
            .apply { init(key) }
            .doFinal(account.value.toString().toByteArray())
            .joinToString("") { "%02x".format(it) }
    }.getOrNull()

    override fun forget() {
        val _ = runCatching { keyStore().deleteEntry(KEY_ALIAS) }
    }

    private fun keyStore(): KeyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    private fun existingKey(): SecretKey? =
        (keyStore().getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey

    private fun generateKey(): SecretKey =
        KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, ANDROID_KEYSTORE)
            .apply {
                init(KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_SIGN).build())
            }
            .generateKey()

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "saltboard_account_code"
    }
}
