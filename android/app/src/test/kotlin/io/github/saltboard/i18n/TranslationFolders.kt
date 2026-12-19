// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.i18n

/**
 * Where each shipped language's strings live (docs/ux-i18n.md 1). A language that ships in two
 * regions keeps one variant as the default content of its language-only folder, as CLDR and
 * Android do: `values-pt` is Brazilian, and `values-b+pt+PT` holds only the European overrides.
 */
internal object TranslationFolders {
    /** Shipped tags that are the default content of their language: tag → folder qualifier. */
    val DEFAULT_CONTENT: Map<String, String> = mapOf("pt-BR" to "pt")

    /**
     * The `values-*` qualifier of a shipped [tag]: `pl` → "pl", `in` → "in", `pt-BR` → "pt",
     * `pt-PT` → "b+pt+PT", `zh-Hans` → "b+zh+Hans".
     */
    fun qualifier(tag: String): String = DEFAULT_CONTENT[tag] ?: deviceQualifier(tag)

    /**
     * The resource qualifier of a phone set to [tag]: `pt-BR` → "b+pt+BR", `zh-Hans` →
     * "b+zh+Hans" (for a default-content tag it names no folder: Android falls back to the
     * language's).
     */
    fun deviceQualifier(tag: String): String =
        if ('-' in tag) "b+" + tag.replace('-', '+') else tag

    /** The shipped tag of a `values-*` [qualifier]: `pt` → "pt-BR", `b+zh+Hans` → "zh-Hans". */
    fun tag(qualifier: String): String =
        DEFAULT_CONTENT.entries.firstOrNull { it.value == qualifier }?.key
            ?: if (qualifier.startsWith("b+")) {
                qualifier.removePrefix("b+").split('+').joinToString("-")
            } else {
                qualifier.substringBefore('-')
            }

    /**
     * The language-only qualifier a regional overlay [qualifier] falls back to (`b+pt+PT` →
     * "pt"), or null when [qualifier] is not an overlay of a shipped default-content folder.
     */
    fun baseOf(qualifier: String): String? {
        val language = tag(qualifier).substringBefore('-')
        return language.takeIf { qualifier != it && it in DEFAULT_CONTENT.values }
    }
}
