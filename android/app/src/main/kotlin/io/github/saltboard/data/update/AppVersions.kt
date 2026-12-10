// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.update

import java.net.URI
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/**
 * One platform's entry of `app-versions.json` (ADR 0011, schema in `docs/app-versions.md`).
 *
 * @property minimum installed versions below it are blocked until updated ("Update required").
 * @property recommended installed versions below it get a dismissible banner on Today; never below
 *   [minimum].
 * @property message optional English note shown on the "Update required" screen and the banner.
 * @property channels the update page per distribution channel (`github`, later `play`, `fdroid`):
 *   only https URLs on [AppVersionsParser.CHANNEL_HOSTS].
 */
data class VersionPolicy(
    val minimum: SemVer,
    val recommended: SemVer,
    val message: String?,
    val channels: Map<String, String>,
)

/**
 * Strict, failure-tolerant reader of `app-versions.json`: anything unexpected (not JSON, a missing
 * or wrong-typed field, a version that is not SemVer) gives null, and the app then behaves as if
 * the file did not exist. Unknown fields are ignored, so later additions keep older apps working.
 */
object AppVersionsParser {
    /** The platform key this app reads. */
    const val PLATFORM = "android"

    /** Longest file accepted, in bytes (the real file is well under 1 KiB). */
    const val MAX_BYTES = 64L * 1024

    /** Longest [VersionPolicy.message] kept, in characters; longer ones are cut. */
    const val MAX_MESSAGE_LENGTH = 500

    /**
     * Hosts a channel URL may point at: the public repo's releases, Google Play and F-Droid. The
     * app opens them in the browser; it never downloads from them.
     */
    val CHANNEL_HOSTS = setOf("github.com", "play.google.com", "f-droid.org")

    /** The [platform] entry of [text], or null when the file is not valid (see the class KDoc). */
    fun parse(text: String, platform: String = PLATFORM): VersionPolicy? =
        runCatching { parseOrThrow(text, platform) }.getOrNull()

    /** True for an https URL on one of [CHANNEL_HOSTS], without user info or port. */
    fun isAllowedChannelUrl(url: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        val plain = uri.rawUserInfo == null && uri.port == -1
        return uri.scheme == "https" && uri.host in CHANNEL_HOSTS && plain
    }

    /** Throws [IllegalArgumentException] (or a serialization error) for an invalid file. */
    private fun parseOrThrow(text: String, platform: String): VersionPolicy {
        require(text.length <= MAX_BYTES) { "too long" }
        val entry = requireNotNull(Json.parseToJsonElement(text).jsonObject[platform]).jsonObject
        val minimum = requireNotNull(SemVer.parse(entry.requireString("minimum")))
        val recommended = entry.optionalString("recommended")
            ?.let { requireNotNull(SemVer.parse(it)) }
            ?: minimum
        return VersionPolicy(
            minimum = minimum,
            recommended = maxOf(minimum, recommended),
            message = entry.optionalString("message")
                ?.trim()
                ?.take(MAX_MESSAGE_LENGTH)
                ?.takeIf { it.isNotEmpty() },
            channels = channels(entry["channels"]),
        )
    }

    /** The channel map (empty when absent). Entries with an invalid URL are dropped. */
    private fun channels(element: JsonElement?): Map<String, String> {
        if (element == null || element is JsonNull) return emptyMap()
        return element.jsonObject.mapNotNull { (channel, value) ->
            val url = (value as? JsonPrimitive)?.takeIf { it.isString }?.content
            url?.takeIf(::isAllowedChannelUrl)?.let { channel to it }
        }.toMap()
    }

    private fun JsonObject.requireString(key: String): String =
        requireNotNull(optionalString(key)) { "$key missing" }

    /** The string at [key]; null when absent or JSON null; throws for any other type. */
    private fun JsonObject.optionalString(key: String): String? {
        val value = this[key]
        if (value == null || value is JsonNull) return null
        require(value is JsonPrimitive && value.isString) { "$key is not a string" }
        return value.content
    }
}
