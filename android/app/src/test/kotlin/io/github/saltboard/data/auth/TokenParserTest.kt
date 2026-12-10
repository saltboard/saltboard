// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.auth

import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TokenParserTest {
    private val now = 1_796_000_000_000L

    private fun jwt(exp: Long?): String {
        val enc = Base64.getUrlEncoder().withoutPadding()
        val header = enc.encodeToString("""{"alg":"RS256","typ":"JWT"}""".toByteArray())
        val payload = enc.encodeToString(
            (
                if (exp !=
                    null
                ) {
                    """{"sub":"x","exp":$exp}"""
                } else {
                    """{"sub":"x"}"""
                }
                ).toByteArray(),
        )
        return "$header.$payload.signature"
    }

    @Test
    fun plainTextJwtUsesExpClaim() {
        val token = jwt(exp = now / 1000 + 86_400)
        val parsed = TokenParser.parse("$token\n", now)
        assertEquals(token, parsed.value)
        assertEquals(now + 86_400_000, parsed.expiresAtMillis)
    }

    @Test
    fun jsonObjectWithAccessToken() {
        val token = jwt(exp = null)
        val parsed = TokenParser.parse("""{"access_token":"$token","expires_in":3600}""", now)
        assertEquals(token, parsed.value)
        assertEquals(now + 3_600_000, parsed.expiresAtMillis)
    }

    @Test
    fun quotedJsonString() {
        val token = jwt(exp = now / 1000 + 100)
        assertEquals(token, TokenParser.parse("\"$token\"", now).value)
    }

    @Test
    fun unknownFormatDefaultsTo24h() {
        val parsed = TokenParser.parse("opaque-token", now)
        assertEquals("opaque-token", parsed.value)
        assertEquals(now + 24 * 3_600_000L, parsed.expiresAtMillis)
    }

    @Test
    fun validityMargin() {
        val token = AccessToken("t", expiresAtMillis = now + 10 * 60_000)
        assertTrue(token.isValidAt(now))
        assertFalse(token.isValidAt(now + 6 * 60_000)) // within the 5 min margin
        assertFalse(token.toString().contains("t,")) // redacted
    }

    @Test(expected = IllegalArgumentException::class)
    fun emptyBodyFails() {
        TokenParser.parse("  ", now)
    }
}
