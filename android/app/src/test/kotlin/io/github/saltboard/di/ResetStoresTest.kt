// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.di

import android.content.Context
import android.content.ContextWrapper
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.saltboard.core.ui.AppLanguage
import io.github.saltboard.core.ui.map.MapEngine
import io.github.saltboard.data.devlog.NetworkLogEntry
import io.github.saltboard.data.devlog.NetworkLogLevel
import io.github.saltboard.data.update.DataStoreUpdateStore
import io.github.saltboard.qa.PreferenceSchema
import io.github.saltboard.testing.FakeAppLanguage
import java.io.File
import java.lang.reflect.Modifier
import java.lang.reflect.ParameterizedType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * "Reset to defaults" on everything the app stores, as [AppContainer] puts it on the disk. Every
 * stored key and every store is named here as reset or as kept, so a new one fails until somebody
 * has decided which it is.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class ResetStoresTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val files by lazy { folder.newFolder("files") }
    private val cache by lazy { folder.newFolder("cache") }

    /** The app's context with folders of this test. */
    private inner class Phone : ContextWrapper(RuntimeEnvironment.getApplication()) {
        override fun getApplicationContext(): Context = this

        override fun getFilesDir(): File = files

        override fun getCacheDir(): File = cache
    }

    private val language = FakeAppLanguage(chosen = "pl")

    private inner class TestContainer : AppContainer(Phone()) {
        override val appLanguage: AppLanguage = language
        override val mapEngine: MapEngine get() = MapEngine.StandIn
    }

    /**
     * One test for all stores: the app opens each DataStore file once per process, so they are
     * written before it does.
     */
    @Test
    fun aResetLeavesOnlyWhatIsNamedAsKept() = runBlocking {
        // Neither can be read by the app here: a reset does not need to.
        val kept = listOf(
            file("datastore/saltboard_secure.preferences_pb", "synthetic key and token"),
            file("outings.json", """{"version":1,"joined":[[11,12]],"apart":[[13,14]]}"""),
        )
        val before = kept.map { it.readBytes() }
        val settings = PreferenceSchema.entries.values.associate { Pair(it.key, sample(it)) }
        write("saltboard_prefs", settings)
        write("share_options", mapOf(Pair(stringPreferencesKey("share_running"), "synthetic")))
        write("saltboard_updates", UPDATE_KEYS)
        SAVED.forEach { file(it, "{}") }
        File(cache, "share").mkdirs()
        File(cache, "share/synthetic.png").writeText("image")
        val container = TestContainer()
        assertEquals("the settings are there", true, container.preferences.surfMode.first())
        container.developerOptions.setEnabled(true)
        container.networkLog.add(LOGGED)
        assertEquals(NetworkLogLevel.Basic, container.networkLog.level.value)
        assertEquals(1, container.networkLog.entries.value.size)

        container.reset.resetToDefaults()
        val outcome = withTimeout(WAIT_MILLIS) { container.reset.outcome.first { it != null } }

        assertEquals(true, outcome?.complete)
        assertEquals("pl", outcome?.leavingLanguage)
        assertNull(language.choice())
        assertEquals(NetworkLogLevel.Off, container.networkLog.level.value)
        assertEquals(emptyList<NetworkLogEntry>(), container.networkLog.entries.value)
        kept.zip(before).forEach { (file, bytes) ->
            assertArrayEquals(file.name, bytes, file.readBytes())
        }
        assertEquals(STORES.filterValues { it != GOES }.keys, storesOnDisk())
        assertEquals(emptySet<String>(), read("saltboard_prefs").names())
        assertEquals(emptySet<String>(), read("share_options").names())
        val updates = read("saltboard_updates")
        assertEquals(KEPT_UPDATE_KEYS, updates.names())
        UPDATE_KEYS.filterKeys { it.name in KEPT_UPDATE_KEYS }.forEach { (key, value) ->
            assertEquals(key.name, value, updates[key])
        }
    }

    @Test
    fun everySettingIsNamed() = assertEquals(
        "A new setting: name it in RESET_SETTINGS, or keep it in AppPreferences.reset and here",
        RESET_SETTINGS,
        PreferenceSchema.entries.keys,
    )

    @Test
    fun everyKeyOfTheUpdateCheckIsNamed() = assertEquals(
        "A new key: name it here, and in DataStoreUpdateStore.KEPT_ON_RESET if it has to stay",
        RESET_UPDATE_KEYS + KEPT_UPDATE_KEYS,
        UPDATE_KEYS.keys.map { it.name }.toSet(),
    )

    /** Every DataStore file, and every file or folder that [AppContainer] makes. */
    @Test
    fun everyStoreIsNamed() {
        val sources = MAIN.walkTopDown().filter { it.extension == "kt" }.associate {
            it.relativeTo(MAIN).invariantSeparatorsPath to code(it)
        }
        val stores = sources.values.flatMap { DATA_STORE.findAll(it) }
            .map { "datastore/${it.groupValues[1]}.preferences_pb" }
        val container = sources.getValue("di/AppContainer.kt")
        val ownFiles = OWN_FILE.findAll(container).map { it.groupValues[1] }
        assertEquals(
            "A new store: add it to AppContainer.reset, or name it here as kept with the reason",
            STORES.keys,
            (stores + ownFiles).toSet(),
        )
        assertEquals(
            "Files elsewhere: name the store in STORES and the source here",
            FILE_SOURCES,
            sources.filterValues(OTHER_FILES::containsMatchIn).keys,
        )
    }

    /** The source of [file] without its comment lines. */
    private fun code(file: File): String = file.readLines()
        .filterNot { it.trim().startsWith("*") || it.trim().startsWith("/") }
        .joinToString("\n")

    private fun file(path: String, text: String) = File(files, path).apply {
        parentFile?.mkdirs()
        writeText(text)
    }

    /** The first names of [STORES] of the files on the disk, share images included. */
    private fun storesOnDisk(): Set<String> {
        val paths = files.walk().filter { it.isFile }
            .map { it.relativeTo(files).invariantSeparatorsPath } +
            cache.walk().filter { it.isFile }.map { it.name }
        return paths.map { path -> STORES.keys.firstOrNull { path.startsWith(it) } ?: path }.toSet()
    }

    private fun Preferences.names() = asMap().keys.map { it.name }.toSet()

    /** Writes [values] as the app's DataStore file [name], through a store that is then closed. */
    @Suppress("UNCHECKED_CAST")
    private suspend fun write(name: String, values: Map<out Preferences.Key<*>, Any>) {
        val made = File(folder.root, "$name.preferences_pb")
        withStore(made) { store ->
            store.edit {
                values.forEach { (key, value) -> it[key as Preferences.Key<Any>] = value }
            }
        }
        made.copyTo(File(files, "datastore/$name.preferences_pb").apply { parentFile?.mkdirs() })
    }

    /** What the app's DataStore file [name] holds, read from a copy: the app has it open. */
    private suspend fun read(name: String): Preferences {
        val copy = File(folder.root, "$name-after.preferences_pb")
        File(files, "datastore/$name.preferences_pb").copyTo(copy)
        return withStore(copy) { it.data.first() }
    }

    private suspend fun <T> withStore(
        file: File,
        block: suspend (DataStore<Preferences>) -> T,
    ): T {
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        return try {
            block(PreferenceDataStoreFactory.create(scope = scope) { file })
        } finally {
            scope.coroutineContext.job.cancelAndJoin()
        }
    }

    private companion object {
        const val WAIT_MILLIS = 20_000L
        const val GOES = "goes"

        val LOGGED = NetworkLogEntry(
            level = NetworkLogLevel.Basic,
            kind = NetworkLogEntry.Kind.Request,
            method = "GET",
            target = "/synthetic",
            status = 200,
        )

        val MAIN = listOf(
            File("src/main/kotlin/io/github/saltboard"),
            File("app/src/main/kotlin/io/github/saltboard"),
        ).first { it.isDirectory }

        /** Each place on the disk: [GOES], or why a reset keeps the file. */
        val STORES = mapOf(
            "datastore/saltboard_secure.preferences_pb" to "the key and the token",
            "outings.json" to "the joined sessions, the person's own work",
            "datastore/saltboard_prefs.preferences_pb" to "the file; its keys are RESET_SETTINGS",
            "datastore/share_options.preferences_pb" to "the file; every key goes",
            "datastore/saltboard_updates.preferences_pb" to "the file; KEPT_UPDATE_KEYS stay",
            "garmin-cache" to GOES,
            "profile-picture" to GOES,
        )

        /** Files with a store or a file name of their own, besides those in [STORES]. */
        val FILE_SOURCES = setOf(
            "data/prefs/AppDataStore.kt",
            "data/share/ShareFiles.kt",
            "di/AppContainer.kt",
        )

        /** What the saved data looks like on the disk. */
        val SAVED = listOf(
            "garmin-cache/${"0a".repeat(32)}.json",
            "garmin-cache/activity-index.json",
            "garmin-cache/fit-runs/11.json",
            "profile-picture/picture.png",
            "profile-picture/record.json",
        )

        val RESET_SETTINGS = setOf(
            "theme",
            "color_style",
            "use_dynamic_color",
            "use_translucent_bars",
            "use_smooth_corners",
            "surf_art",
            "surf_mode",
            "share_show_brand",
            "units",
            "clock_format",
            "last_tab",
            "trends_length",
            "activities_filter",
            "vo2_history_from",
            "show_weight",
            "show_profile_picture",
            "today_order",
            "today_hidden",
            "developer_options",
        )

        val RESET_UPDATE_KEYS = setOf(
            "update_check_mode",
            "dismissed_recommended",
            "releases_mode",
            "releases_checked_at",
            "releases_attempt_at",
            "available_version",
            "available_url",
            "dismissed_available",
        )

        /** The required-update file and its times: a reset must not lift a required update. */
        val KEPT_UPDATE_KEYS = setOf("versions_json", "versions_checked_at", "versions_attempt_at")

        val DATA_STORE = Regex("""by appDataStore\(\s*(?:name = )?"(\w+)"""")
        val OWN_FILE = Regex("""File\(appContext\.(?:filesDir|cacheDir), "([^"]+)"""")
        val OTHER_FILES = Regex(
            """\b(filesDir|cacheDir|noBackupFilesDir|dataDir|externalCacheDir)\b|""" +
                """\b(getSharedPreferences|openFileOutput|getDir|openOrCreateDatabase|""" +
                """preferencesDataStore|dataStoreFile)\(""",
        )

        /** Every key of the update check with a value of its type. */
        val UPDATE_KEYS: Map<Preferences.Key<*>, Any> =
            DataStoreUpdateStore::class.java.declaredFields
                .filter {
                    Modifier.isStatic(it.modifiers) &&
                        Preferences.Key::class.java.isAssignableFrom(it.type)
                }
                .associate { field ->
                    field.isAccessible = true
                    val type = (field.genericType as ParameterizedType).actualTypeArguments.single()
                    val value: Any = if (type == Long::class.javaObjectType) 7L else "synthetic"
                    Pair(field.get(null) as Preferences.Key<*>, value)
                }

        fun sample(entry: PreferenceSchema.Entry): Any = when (entry.type) {
            PreferenceSchema.Type.Boolean -> true
            PreferenceSchema.Type.String -> "synthetic"
            PreferenceSchema.Type.Int -> 7
            PreferenceSchema.Type.Long -> 7L
            PreferenceSchema.Type.Float -> 7f
            PreferenceSchema.Type.Double -> 7.0
        }
    }
}
