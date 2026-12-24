// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.devlog

/**
 * Masks secrets in network log text, at every level (#224): the Personal API key and the access
 * token never reach an entry or the copied log. Four layers, each enough on its own for what it
 * covers:
 *
 * 1. every known secret value (the key of a token exchange, the token held in memory) is replaced
 *    wherever it appears;
 * 2. `Authorization` style credentials (`Bearer …`, `ApiKey …`) are replaced;
 * 3. JSON string fields whose name speaks of a token, key, secret or password are replaced;
 * 4. query parameters with such a name are replaced.
 *
 * The address of the own profile picture, which Garmin's activity answers hold, is replaced as well
 * (ADR 0022). Headers are never kept at all, and the token exchange's answer is never kept
 * ([NetworkLogEntry.Body.Hidden]).
 */
object LogMasking {
    /** What a masked value is replaced with. */
    const val MASK = "***"

    /** Secrets shorter than this are not searched for: they would mask ordinary text. */
    private const val MIN_SECRET_LENGTH = 8

    private const val SECRET_NAME = """[A-Za-z0-9_\-]*(?:token|api_?key|secret|password|jwt)""" +
        """[A-Za-z0-9_\-]*"""

    private val CREDENTIAL = Regex("""\b(Bearer|ApiKey)\s+[A-Za-z0-9._~+/=\-]+""")

    private val JSON_FIELD = Regex(
        """("$SECRET_NAME"\s*:\s*)"(?:[^"\\]|\\.)*"""",
        RegexOption.IGNORE_CASE,
    )

    private val QUERY_PARAMETER = Regex(
        """((?:^|[?&])$SECRET_NAME=)[^&#\s]*""",
        RegexOption.IGNORE_CASE,
    )

    /**
     * `ownerProfileImageUrlLarge`, `profileImageUrlSmall` and the like: whoever has the address has
     * the picture. A body is cut at a length, so the value may lack its closing quote.
     */
    private val PICTURE_FIELD = Regex(
        """("[A-Za-z]*profileImageUrl[A-Za-z]*"\s*:\s*)"(?:[^"\\]|\\.)*(?:"|\\?\z)""",
        RegexOption.IGNORE_CASE,
    )

    /** [text] with every secret of [secrets] and every secret-like value masked. */
    fun mask(text: String, secrets: Collection<String>): String {
        var masked = text
        secrets.asSequence()
            .map { it.trim() }
            .filter { it.length >= MIN_SECRET_LENGTH }
            .sortedByDescending { it.length }
            .forEach { masked = masked.replace(it, MASK) }
        masked = CREDENTIAL.replace(masked) { "${it.groupValues[1]} $MASK" }
        masked = JSON_FIELD.replace(masked) { "${it.groupValues[1]}\"$MASK\"" }
        masked = PICTURE_FIELD.replace(masked) { "${it.groupValues[1]}\"$MASK\"" }
        masked = QUERY_PARAMETER.replace(masked) { "${it.groupValues[1]}$MASK" }
        return masked
    }

    /** [entry] with every text in it masked ([mask]). */
    fun mask(entry: NetworkLogEntry, secrets: Collection<String>): NetworkLogEntry = entry.copy(
        target = mask(entry.target, secrets),
        detail = entry.detail?.let { mask(it, secrets) },
        body = when (val body = entry.body) {
            is NetworkLogEntry.Body.Text -> body.copy(value = mask(body.value, secrets))
            else -> body
        },
    )

    /**
     * The credential of an `Authorization` header value (`ApiKey <key>`, `Bearer <token>`): the
     * part after the scheme, or null when there is none.
     */
    fun credentialOf(authorization: String?): String? =
        authorization?.trim()?.substringAfter(' ', missingDelimiterValue = "")?.trim()
            ?.takeIf { it.isNotEmpty() }
}
