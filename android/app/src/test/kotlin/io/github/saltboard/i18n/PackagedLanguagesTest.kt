// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.i18n

import io.github.saltboard.R
import io.github.saltboard.core.ui.AppLocale
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.w3c.dom.Element

/**
 * Every shipped language reaches the packaged app. Robolectric reads the debug variant's linked
 * resources, after aapt2 has applied `localeFilters` (app/build.gradle.kts), so a translation
 * folder that no filter keeps is missing here as it is on a phone, and the language shows English.
 *
 * For each tag of [AppLocale.SHIPPED] (regioned `pt-BR`, scripted `zh-Hans`/`zh-Hant`, legacy
 * `in`), the app's `login_paste` under that locale must be the text of the tag's own `values-*`
 * folder. `StringResourcesTest` checks the same rule on the build script without a build.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class PackagedLanguagesTest {
    private val res: File = listOf(File("src/main/res"), File("app/src/main/res"))
        .first { it.isDirectory }

    /** `login_paste` as [folder]'s string files write it. */
    private fun sourceText(folder: String): String {
        val factory = DocumentBuilderFactory.newInstance()
        val files = File(res, folder)
            .listFiles { f -> f.name.startsWith("strings") && f.extension == "xml" }
            .orEmpty()
        return files.firstNotNullOfOrNull { file ->
            val strings = factory.newDocumentBuilder().parse(file).getElementsByTagName("string")
            (0 until strings.length).map { strings.item(it) as Element }
                .firstOrNull { it.getAttribute("name") == KEY_NAME }?.textContent
        } ?: error("$folder has no $KEY_NAME")
    }

    /** `login_paste` as the packaged app shows it under the resource [qualifiers]. */
    private fun packagedText(qualifiers: String): String {
        RuntimeEnvironment.setQualifiers(qualifiers)
        return RuntimeEnvironment.getApplication().getString(R.string.login_paste)
    }

    @Test
    fun everyShippedLanguageShowsItsOwnStrings() {
        val wrong = AppLocale.SHIPPED.mapNotNull { tag ->
            val qualifier = resourceQualifier(tag)
            val folder = if (tag == AppLocale.SHIPPED.first()) "values" else "values-$qualifier"
            val want = sourceText(folder)
            val got = packagedText(qualifier)
            if (got == want) null else "$tag ($qualifier): \"$got\", $folder has \"$want\""
        }
        val message = "Languages missing from the packaged app:\n" + wrong.joinToString("\n")
        assertTrue(message, wrong.isEmpty())
    }

    @Test
    @Config(qualifiers = "pt-rBR")
    fun aBrazilianPhoneGetsBrazilianPortuguese() = assertEquals(
        sourceText("values-b+pt+BR"),
        RuntimeEnvironment.getApplication().getString(R.string.login_paste),
    )

    private companion object {
        /** A string every translation has; its text differs from English in every language. */
        const val KEY_NAME = "login_paste"

        /**
         * The resource qualifier of a BCP 47 [tag]: `pl` → "pl", `in` → "in", `pt-BR` →
         * "b+pt+BR", `zh-Hans` → "b+zh+Hans" (the `values-*` folder names).
         */
        fun resourceQualifier(tag: String): String =
            if ('-' in tag) "b+" + tag.replace('-', '+') else tag
    }
}
