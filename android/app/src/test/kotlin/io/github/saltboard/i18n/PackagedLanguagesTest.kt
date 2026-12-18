// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.i18n

import io.github.saltboard.R
import io.github.saltboard.core.ui.AppLocale
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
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
 *
 * The libraries' own strings (Compose, Material) reach every shipped language too: AndroidX writes
 * Chinese only in `values-zh-rCN`, `-rTW` and `-rHK`, which the scripted app filters do not keep,
 * so `localeFilters` lists those three as well (#168). A library string is the language's own, not
 * English, in every shipped language, and Simplified in zh-Hans, Traditional in zh-Hant.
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

    /** The `values-*` folder of a shipped [tag]; English, the first tag, is `values`. */
    private fun folder(tag: String): String =
        if (tag == AppLocale.SHIPPED.first()) "values" else "values-${resourceQualifier(tag)}"

    @Test
    fun everyShippedLanguageShowsItsOwnStrings() {
        val english = sourceText("values")
        val likeEnglish = AppLocale.SHIPPED.drop(1).filter { sourceText(folder(it)) == english }
        assertTrue(
            "$KEY_NAME is the English text in $likeEnglish, so a missing folder would pass",
            likeEnglish.isEmpty(),
        )
        val wrong = AppLocale.SHIPPED.mapNotNull { tag ->
            val qualifier = resourceQualifier(tag)
            val want = sourceText(folder(tag))
            val got = packagedText(qualifier)
            if (got == want) null else "$tag ($qualifier): \"$got\", ${folder(tag)} has \"$want\""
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

    /** The library string [name] (merged into the app's resources) under [qualifiers]. */
    private fun libraryText(name: String, qualifiers: String): String {
        RuntimeEnvironment.setQualifiers(qualifiers)
        val app = RuntimeEnvironment.getApplication()
        val id = app.resources.getIdentifier(name, "string", app.packageName)
        assertNotEquals("$name is a library string of the packaged app", 0, id)
        return app.getString(id)
    }

    @Test
    fun everyShippedLanguageShowsTheLibrariesStrings() {
        val wrong = LIBRARY_STRINGS.flatMap { name ->
            val english = libraryText(name, "en")
            AppLocale.SHIPPED.drop(1).mapNotNull { tag ->
                val got = libraryText(name, resourceQualifier(tag))
                if (got == english) "$tag: $name is the English \"$got\"" else null
            }
        }
        val message = "Library strings missing from the packaged app:\n" + wrong.joinToString("\n")
        assertTrue(message, wrong.isEmpty())
    }

    @Test
    fun chineseGetsTheLibrariesStringsInItsOwnScript() {
        for (name in LIBRARY_STRINGS) {
            val simplified = libraryText(name, "b+zh+Hans")
            val traditional = libraryText(name, "b+zh+Hant")
            assertTrue("$name in zh-Hans is Chinese: $simplified", simplified.any(::isHan))
            assertTrue("$name in zh-Hant is Chinese: $traditional", traditional.any(::isHan))
            assertNotEquals("$name: zh-Hant has its own script", simplified, traditional)
            assertEquals("$name: mainland China", simplified, libraryText(name, "zh-rCN"))
            val taiwan = libraryText(name, "zh-rTW")
            assertNotEquals("$name: Taiwan reads Traditional", simplified, taiwan)
        }
    }

    private companion object {
        /**
         * Library strings, each with a different text in every shipped language: Compose UI's
         * drawer action and Material 3's snackbar action.
         */
        val LIBRARY_STRINGS = listOf("close_drawer", "m3c_snackbar_dismiss")

        fun isHan(c: Char): Boolean =
            Character.UnicodeScript.of(c.code) == Character.UnicodeScript.HAN

        /**
         * A string every translation has, with a text that differs from English in every language
         * (checked), so a folder that no filter keeps shows up as English.
         */
        const val KEY_NAME = "login_paste"

        /**
         * The resource qualifier of a BCP 47 [tag]: `pl` → "pl", `in` → "in", `pt-BR` →
         * "b+pt+BR", `zh-Hans` → "b+zh+Hans" (the `values-*` folder names).
         */
        fun resourceQualifier(tag: String): String =
            if ('-' in tag) "b+" + tag.replace('-', '+') else tag
    }
}
