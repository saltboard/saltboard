// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.picture

import java.security.MessageDigest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * The web address of the own Garmin profile picture, the only address the app loads whatever its
 * host (ADR 0022). There are two ways to one: Garmin's activity list ([OwnPicture.of]) and a
 * redirect of such an address ([redirect]); both pass the same check.
 *
 * It must be HTTPS on port 443, without user info, and name its host: a bare IP address, a name
 * without a dot and a `.local` name belong to a phone or a local network. What a name resolves to
 * is checked when it is connected to ([PublicDns]).
 *
 * The address is account data, so [toString] does not tell it.
 */
class PictureAddress private constructor(internal val url: HttpUrl) {
    /** Tells one address from another without giving it away: what the phone remembers of it. */
    val fingerprint: String by lazy {
        MessageDigest.getInstance("SHA-256").digest(url.toString().toByteArray())
            .joinToString("") { "%02x".format(it) }
    }

    /** Where [location], a redirect of this address, leads; null where the app must not go. */
    internal fun redirect(location: String): PictureAddress? = url.resolve(location)?.let(::checked)

    override fun toString(): String = "PictureAddress(***)"

    companion object {
        private const val HTTPS_PORT = 443
        private const val MAX_LENGTH = 2048

        /** [text] as an address the app may load; null when it is none. */
        internal fun parse(text: String?): PictureAddress? =
            text?.trim()?.takeIf { it.length <= MAX_LENGTH }?.toHttpUrlOrNull()?.let(::checked)

        private fun checked(url: HttpUrl): PictureAddress? {
            val plain = url.isHttps && url.port == HTTPS_PORT &&
                url.username.isEmpty() && url.password.isEmpty()
            return if (plain && isPublicName(url.host)) PictureAddress(url) else null
        }

        private fun isPublicName(host: String): Boolean {
            val name = host.trimEnd('.')
            val isIpAddress = ':' in name || name.all { it.isDigit() || it == '.' }
            return !isIpAddress && '.' in name && !name.endsWith(".local", ignoreCase = true)
        }
    }
}

/**
 * What an activity list of the account says about its owner's picture: its [address], or null for
 * an account without one.
 */
class OwnPicture(val address: PictureAddress?) {
    companion object {
        /** The fields of a list row, the largest picture first. */
        private val FIELDS = listOf(
            "ownerProfileImageUrlLarge",
            "ownerProfileImageUrlMedium",
            "ownerProfileImageUrlSmall",
        )

        /**
         * The own picture in [list], an answer of Garmin's search in the account's own activities.
         * Null when it says nothing about one: a list without rows, or rows that do not all belong
         * to the same person, as then nobody could tell whose picture it is.
         *
         * Garmin does not document what an account without a picture gets, so a missing field,
         * null, an empty text and anything that is no address the app may load all mean "no
         * picture".
         */
        fun of(list: JsonElement): OwnPicture? {
            val rows = (list as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
            if (rows.isEmpty() || rows.mapTo(HashSet()) { it.text("ownerId") }.size > 1) return null
            val newest = rows.first()
            return OwnPicture(FIELDS.firstNotNullOfOrNull { PictureAddress.parse(newest.text(it)) })
        }

        private fun JsonObject.text(field: String): String? =
            (get(field) as? JsonPrimitive)?.contentOrNull
    }
}
