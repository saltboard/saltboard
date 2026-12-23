// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.i18n

import io.github.saltboard.R
import io.github.saltboard.core.ui.AppLocale
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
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
 * For each tag of [AppLocale.SHIPPED] (regioned `pt-BR`/`pt-PT`, scripted `zh-Hans`/`zh-Hant`,
 * legacy `in`), the app's `login_paste` under that locale must be the text of the tag's own
 * `values-*` folder, or of its base folder when the tag's folder only overrides other strings
 * (`values-b+pt+PT` falls back to `values-pt`). `StringResourcesTest` checks the same rule on the
 * build script without a build.
 *
 * Portuguese follows CLDR and Android: `values-pt` is Brazilian, the default content of `pt`, and
 * `values-b+pt+PT` holds the European Portuguese overrides. A Brazilian or bare `pt` phone reads
 * the base; a Portuguese phone reads an override where there is one and the base elsewhere.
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

    /** The string [name] as [folder]'s string files write it, or null when they lack it. */
    private fun sourceTextOrNull(folder: String, name: String = KEY_NAME): String? {
        val factory = DocumentBuilderFactory.newInstance()
        val files = File(res, folder)
            .listFiles { f -> f.name.startsWith("strings") && f.extension == "xml" }
            .orEmpty()
        return files.firstNotNullOfOrNull { file ->
            val strings = factory.newDocumentBuilder().parse(file).getElementsByTagName("string")
            (0 until strings.length).map { strings.item(it) as Element }
                .firstOrNull { it.getAttribute("name") == name }?.textContent
        }
    }

    /** The string [name] as [folder]'s string files write it. */
    private fun sourceText(folder: String, name: String = KEY_NAME): String =
        sourceTextOrNull(folder, name) ?: error("$folder has no $name")

    /**
     * The string [name] a shipped [tag] shows: from its own folder, else from the base folder an
     * overlay falls back to.
     */
    private fun shownText(tag: String, name: String = KEY_NAME): String {
        val own = folder(tag)
        val base = TranslationFolders.baseOf(TranslationFolders.qualifier(tag))
        return sourceTextOrNull(own, name)
            ?: base?.let { sourceText("values-$it", name) }
            ?: error("$own has no $name")
    }

    /** The string [id] as the packaged app shows it under the resource [qualifiers]. */
    private fun packagedText(qualifiers: String, id: Int = R.string.login_paste): String {
        RuntimeEnvironment.setQualifiers(qualifiers)
        return RuntimeEnvironment.getApplication().getString(id)
    }

    /** The `values-*` folder of a shipped [tag]; English, the first tag, is `values`. */
    private fun folder(tag: String): String = if (tag == AppLocale.SHIPPED.first()) {
        "values"
    } else {
        "values-${TranslationFolders.qualifier(tag)}"
    }

    @Test
    fun everyShippedLanguageShowsItsOwnStrings() {
        val english = sourceText("values")
        val likeEnglish = AppLocale.SHIPPED.drop(1).filter { shownText(it) == english }
        assertTrue(
            "$KEY_NAME is the English text in $likeEnglish, so a missing folder would pass",
            likeEnglish.isEmpty(),
        )
        val wrong = AppLocale.SHIPPED.mapNotNull { tag ->
            val qualifier = TranslationFolders.deviceQualifier(tag)
            val want = shownText(tag)
            val got = packagedText(qualifier)
            if (got == want) null else "$tag ($qualifier): \"$got\", ${folder(tag)} has \"$want\""
        }
        val message = "Languages missing from the packaged app:\n" + wrong.joinToString("\n")
        assertTrue(message, wrong.isEmpty())
    }

    @Test
    fun aPortuguesePhoneGetsItsOverridesAndTheBaseElsewhere() {
        val override = sourceText("values-b+pt+PT", OVERRIDDEN)
        assertNotEquals(sourceText("values-pt", OVERRIDDEN), override)
        assertEquals(override, packagedText("pt-rPT", R.string.settings_title))
        assertNull("$KEY_NAME is not overridden", sourceTextOrNull("values-b+pt+PT"))
        assertEquals(sourceText("values-pt"), packagedText("pt-rPT"))
    }

    @Test
    fun brazilianAndBarePortuguesePhonesGetTheBase() {
        for (qualifiers in listOf("pt-rBR", "pt")) {
            val want = sourceText("values-pt", OVERRIDDEN)
            assertEquals(qualifiers, want, packagedText(qualifiers, R.string.settings_title))
            assertEquals(qualifiers, sourceText("values-pt"), packagedText(qualifiers))
        }
    }

    /**
     * Brazilian Portuguese keeps its own wording next to the overrides: a few strings that
     * Portugal overrides, pinned as a Brazilian phone shows them.
     */
    @Test
    fun brazilianPortugueseIsUnchanged() {
        val pinned = mapOf(
            R.string.settings_title to "Configurações",
            R.string.login_sign_in to "Entrar",
            R.string.error_offline to "Sem conexão · mostrando dados salvos",
            R.string.today_loading to "Carregando hoje",
            R.string.share_action to "Compartilhar",
            R.string.metric_stress to "Estresse",
            R.string.settings_log_out_text to
                "Isso remove sua chave da API, todos os dados salvos e suas sessões unidas " +
                "deste celular. Suas atividades continuam no Garmin Connect.",
        )
        for ((id, text) in pinned) assertEquals(text, packagedText("pt-rBR", id))
    }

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
                val got = libraryText(name, TranslationFolders.deviceQualifier(tag))
                if (got == english) "$tag: $name is the English \"$got\"" else null
            }
        }
        val message = "Library strings missing from the packaged app:\n" + wrong.joinToString("\n")
        assertTrue(message, wrong.isEmpty())
    }

    /** The `<string>`s of [folder]/[file], by name. */
    private fun stringsOf(folder: String, file: String): Map<String, String> {
        val strings = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File(res, "$folder/$file")).getElementsByTagName("string")
        return (0 until strings.length).map { strings.item(it) as Element }
            .associate { it.getAttribute("name") to it.textContent }
    }

    /**
     * MapLibre ships Portuguese only as `values-pt-rPT`, which the `b+pt+PT` filter keeps: the
     * app's `values-pt` gives Brazil (and a bare `pt`) its own text for the MapLibre strings the
     * map shows, and Portugal keeps European Portuguese (the library's, or the app's where the
     * library's is wrong).
     */
    @Test
    fun mapLibreStringsAreBrazilianInBrazilAndEuropeanInPortugal() {
        val brazilian = stringsOf("values-pt", MAPLIBRE_FILE)
        val european = stringsOf("values-b+pt+PT", MAPLIBRE_FILE)
        assertEquals(MAPLIBRE_STRINGS, brazilian.keys)
        for (name in MAPLIBRE_STRINGS) {
            for (qualifiers in listOf("pt-rBR", "pt")) {
                val got = libraryText(name, qualifiers)
                assertEquals("$name in $qualifiers", brazilian.getValue(name), got)
            }
            val portugal = libraryText(name, "pt-rPT")
            assertNotEquals("$name in pt-PT is not Brazilian", brazilian.getValue(name), portugal)
            assertNotEquals("$name in pt-PT is not English", libraryText(name, "en"), portugal)
            european[name]?.let { assertEquals("$name in pt-PT", it, portugal) }
        }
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

        /** The app's file of MapLibre strings in its own Portuguese wording. */
        const val MAPLIBRE_FILE = "library_maplibre.xml"

        /** The MapLibre strings the map can show: compass, attribution, map, no-browser error. */
        val MAPLIBRE_STRINGS = setOf(
            "maplibre_compassContentDescription",
            "maplibre_attributionsIconContentDescription",
            "maplibre_mapActionDescription",
            "maplibre_attributionErrorNoBrowser",
        )

        /** A string `values-b+pt+PT` overrides (Settings' title: "Definições", "Configurações"). */
        const val OVERRIDDEN = "settings_title"
    }
}
