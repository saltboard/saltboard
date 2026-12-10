// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.auth

import io.github.saltboard.data.json.GarminJson
import java.util.Base64
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull

/**
 * A Personal API access token (JWT, valid 24 h, no refresh token).
 * [toString] is redacted so the token can never end up in a log by accident.
 */
@Serializable
data class AccessToken(val value: String, val expiresAtMillis: Long) {
    /** Valid if it does not expire within [marginMillis] (default 5 minutes). */
    fun isValidAt(nowMillis: Long, marginMillis: Long = 5 * 60_000L): Boolean =
        nowMillis < expiresAtMillis - marginMillis

    override fun toString(): String = "AccessToken(<redacted>, expiresAtMillis=$expiresAtMillis)"
}

/** Parses the token endpoint's answer. Pure Kotlin: unit-tested in TokenParserTest. */
object TokenParser {
    private const val DEFAULT_LIFETIME_MILLIS = 24 * 60 * 60 * 1000L
    private val TOKEN_FIELDS =
        listOf("access_token", "accessToken", "token", "jwt", "personalApiToken")

    /**
     * The body is normally the plain-text JWT. JSON is handled too: a quoted string, or an object
     * with one of [TOKEN_FIELDS] (and optionally `expires_in` seconds).
     * Expiry comes from the JWT `exp` claim, then `expires_in`, then now + 24 h.
     */
    fun parse(body: String, nowMillis: Long): AccessToken {
        val trimmed = body.trim()
        require(trimmed.isNotEmpty()) { "Empty token response" }
        var token: String = trimmed
        var expiresInSeconds: Long? = null
        when {
            trimmed.startsWith("{") -> {
                val obj = GarminJson.parseToJsonElement(trimmed).jsonObject
                token = TOKEN_FIELDS.firstNotNullOfOrNull { obj.string(it) }
                    ?: obj.values.firstNotNullOfOrNull {
                        (it as? JsonPrimitive)?.takeIf { p ->
                            p.isString &&
                                p.content.count { c -> c == '.' } == 2
                        }?.content
                    }
                    ?: throw IllegalArgumentException("No token field in JSON response")
                expiresInSeconds = (obj["expires_in"] as? JsonPrimitive)?.longOrNull
                    ?: (obj["expiresIn"] as? JsonPrimitive)?.longOrNull
            }

            trimmed.startsWith("\"") ->
                token =
                    (GarminJson.parseToJsonElement(trimmed) as JsonPrimitive).content
        }
        val expiresAt = jwtExpiryMillis(token)
            ?: expiresInSeconds?.let { nowMillis + it * 1000 }
            ?: (nowMillis + DEFAULT_LIFETIME_MILLIS)
        return AccessToken(token, expiresAt)
    }

    /** `exp` claim of a JWT in epoch millis, or null if [jwt] is not a decodable JWT. */
    fun jwtExpiryMillis(jwt: String): Long? {
        val payload = jwt.split('.').takeIf { it.size == 3 }?.get(1) ?: return null
        return runCatching {
            val json = String(Base64.getUrlDecoder().decode(payload.trimEnd('=')), Charsets.UTF_8)
            (
                GarminJson.parseToJsonElement(
                    json,
                ).jsonObject["exp"] as? JsonPrimitive
                )?.longOrNull?.times(1000)
        }.getOrNull()
    }

    private fun JsonObject.string(name: String): String? = (this[name] as? JsonPrimitive)?.takeIf {
        it.isString
    }?.contentOrNull?.takeIf { it.isNotBlank() }
}
