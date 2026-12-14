// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import io.github.saltboard.navigation.LoginRoute
import io.github.saltboard.navigation.TopLevelDestination
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.zip.ZipFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The QA screenshots job keeps in step with the app (AGENTS.md, "Quality"): every navigation route
 * is a screen the job renders, and every app setting is a key its `app_settings` input accepts.
 * A new route or setting fails here until the job handles it. The workflow's `screen` options
 * match [QaScreen.ALL] through `QaWorkflowTest`, and its data sets and states through the same
 * test.
 */
class QaJobInStepTest {
    /** The main sources, from the module folder (Gradle's working folder for tests). */
    private val main = File("src/main/kotlin/io/github/saltboard")

    /** The class folder or jar the app's classes are loaded from. */
    private val classes: File
        get() = File(
            checkNotNull(LoginRoute::class.java.protectionDomain?.codeSource?.location).toURI(),
        )

    /**
     * The route classes of the navigation package, by simple name: the compiled top-level classes
     * whose name ends in `Route`, so how or in which file a route is written does not matter. They
     * are read from where [LoginRoute] was loaded, a class folder or a jar.
     */
    private val routes: Set<String> =
        compiledClasses(classes).filter { it.endsWith("Route") && '$' !in it }.toSet()

    /** The routes the job's screens show, as the render test opens them. */
    private val rendered: Set<String> by lazy {
        val account = SyntheticAccount(QaDataSet.TypicalDay, NOW, ZoneOffset.UTC)
        QaScreen.ALL.map { screen ->
            if (screen.kind == QaScreen.Kind.Login) {
                LoginRoute::class
            } else {
                val route = ScreenshotRenderTest.launchRoute(screen, account)
                    ?: TopLevelDestination.valueOf(ScreenshotRenderTest.startTab(screen)).route
                route::class
            }
        }.map { checkNotNull(it.simpleName) }.toSet()
    }

    @Test
    fun everyRouteHasAScreenInTheJob() {
        assertTrue(
            "no routes found in $NAVIGATION of $classes",
            LoginRoute::class.simpleName in routes,
        )
        val missing = routes - rendered - NOT_RENDERED.keys
        assertTrue(
            "Routes without a screen in the QA screenshots job: $missing. Add a QaScreen, its " +
                "launch route in ScreenshotRenderTest and the workflow's `screen` option " +
                "(android/docs/qa-screenshots.md).",
            missing.isEmpty(),
        )
        assertEquals(
            "rendered routes not found in $NAVIGATION",
            emptySet<String>(),
            rendered - routes,
        )
    }

    @Test
    fun routesNotRenderedAreStillGaps() {
        assertEquals(
            "routes listed as not rendered that the job renders or that no longer exist",
            NOT_RENDERED.keys,
            NOT_RENDERED.keys.filter { it in routes && it !in rendered }.toSet(),
        )
    }

    @Test
    fun everyAppSettingIsAcceptedByTheJob() {
        val declared = KEY.findAll(main.resolve(APP_PREFERENCES).readText())
            .map { it.groupValues[1] }
            .toSet()
        assertEquals(declared, PreferenceSchema.entries.keys)
        PreferenceSchema.entries.values.forEach { entry ->
            val settings = QaAppSettings.parse("${entry.name}=${sample(entry)}")
            assertTrue(entry.name, settings[entry.name] != null)
        }
    }

    @Test
    fun preferenceKeysOutsideTheAppSettingsAreListed() {
        val files = main.walk()
            .filter { it.isFile && it.extension == "kt" && KEY_CALL.containsMatchIn(it.readText()) }
            .map { it.relativeTo(main).invariantSeparatorsPath }
            .toSet()
        assertEquals(
            "Files with preference keys: app settings go into $APP_PREFERENCES (the job reads " +
                "them from there); any other store is listed in NOT_APP_SETTINGS with its reason.",
            setOf(APP_PREFERENCES) + NOT_APP_SETTINGS.keys,
            files,
        )
    }

    /** The simple names of the classes directly in [NAVIGATION] under [root]. */
    private fun compiledClasses(root: File): List<String> {
        val paths = if (root.isDirectory) {
            root.resolve(NAVIGATION).list().orEmpty().map { "$NAVIGATION/$it" }
        } else {
            ZipFile(root).use { jar -> jar.entries().toList().map { it.name } }
        }
        return paths
            .filter { it.startsWith("$NAVIGATION/") && it.endsWith(".class") }
            .map { it.removePrefix("$NAVIGATION/").removeSuffix(".class") }
            .filter { '/' !in it }
    }

    /** A value [QaAppSettings] accepts for [entry]. */
    private fun sample(entry: PreferenceSchema.Entry): String =
        QaAppSettings.KNOWN_VALUES[entry.name]?.first() ?: when (entry.type) {
            PreferenceSchema.Type.Boolean -> "on"
            PreferenceSchema.Type.String -> "text"
            else -> "1"
        }

    private companion object {
        val NOW: LocalDateTime = LocalDateTime.of(2026, 6, 15, 18, 0)

        const val APP_PREFERENCES = "data/prefs/AppPreferences.kt"

        /** The package of the routes, as a folder of compiled classes. */
        const val NAVIGATION = "io/github/saltboard/navigation"

        val KEY = Regex("""\w+PreferencesKey\("([a-z0-9_]+)"\)""")
        val KEY_CALL = Regex("""\w+PreferencesKey\(""")

        /**
         * Routes the job does not render, each with the reason. A route listed here is a known
         * gap (#189; the share image #184); once the job renders it, it leaves this list
         * (`routesNotRenderedAreStillGaps`).
         */
        val NOT_RENDERED = mapOf(
            "ShareRoute" to "the Share previews workflow renders the share image",
            "DayRoute" to "a past day pushed from Month; Today shows the same cards",
            "FilteredActivitiesRoute" to "the Activities list with a filter from Week or Month",
            "LicenseTextRoute" to "the text of one licence, pushed from the licences screen",
        )

        /** Stores of preference keys that are not app settings, with the reason. */
        val NOT_APP_SETTINGS = mapOf(
            "data/auth/CredentialStore.kt" to "the encrypted key and token, never a setting",
            "data/update/UpdateStore.kt" to "the update checks' state, without network in the job",
            "data/prefs/ShareOptionsStore.kt" to "the share choices per sport (known limit)",
        )
    }
}
