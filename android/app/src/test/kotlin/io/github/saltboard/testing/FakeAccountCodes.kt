// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.testing

import io.github.saltboard.data.auth.AccountCodes
import io.github.saltboard.data.auth.AccountNumber

/**
 * [AccountCodes] in memory: every new secret makes other codes, as a new Keystore key does.
 * [failing] is a Keystore that answers nothing.
 */
class FakeAccountCodes : AccountCodes {
    private var made = 0
    private var secret: Int? = null
    var failing = false

    /** The phone loses the key, as after a damaged Keystore. */
    fun lose() {
        secret = null
    }

    override fun hasKey(): Boolean = !failing && secret != null

    override fun of(account: AccountNumber, create: Boolean): String? {
        if (failing) return null
        if (secret == null && create) secret = ++made
        return secret?.let { "code-$it-${Integer.toHexString(account.value.hashCode() * 31 + it)}" }
    }

    override fun forget() {
        secret = null
    }
}
