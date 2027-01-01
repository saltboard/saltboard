// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.di

import android.content.Context
import io.github.saltboard.BuildConfig
import io.github.saltboard.core.coroutines.AppDispatchers
import io.github.saltboard.core.time.AppClock
import io.github.saltboard.core.time.SystemAppClock
import io.github.saltboard.core.ui.AppLanguage
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.PlatformAppLanguage
import io.github.saltboard.core.ui.map.MapEngine
import io.github.saltboard.core.ui.map.clearMapTileCache
import io.github.saltboard.core.ui.systemRegion
import io.github.saltboard.data.activities.ActivityIndexStore
import io.github.saltboard.data.activities.OutingStore
import io.github.saltboard.data.auth.AccountCodes
import io.github.saltboard.data.auth.CredentialStore
import io.github.saltboard.data.auth.DataStoreCredentialStore
import io.github.saltboard.data.auth.HttpTokenExchanger
import io.github.saltboard.data.auth.KeystoreAccountCodes
import io.github.saltboard.data.auth.LocalDataWiper
import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.data.auth.SessionManager
import io.github.saltboard.data.auth.TokenManager
import io.github.saltboard.data.cache.CacheJanitor
import io.github.saltboard.data.cache.CachePruning
import io.github.saltboard.data.cache.DiskResponseCache
import io.github.saltboard.data.cache.MemoryResponseCache
import io.github.saltboard.data.cache.ResponseCache
import io.github.saltboard.data.cache.TwoLevelResponseCache
import io.github.saltboard.data.devlog.AndroidLogClipboard
import io.github.saltboard.data.devlog.DeveloperOptions
import io.github.saltboard.data.devlog.NetworkLog
import io.github.saltboard.data.fit.ActivityRunsStore
import io.github.saltboard.data.network.GarminApiExecutor
import io.github.saltboard.data.network.HttpClients
import io.github.saltboard.data.picture.PictureHttp
import io.github.saltboard.data.picture.ProfilePictureStore
import io.github.saltboard.data.prefetch.AndroidPrefetchConditions
import io.github.saltboard.data.prefetch.PrefetchConditions
import io.github.saltboard.data.prefetch.PrefetchGate
import io.github.saltboard.data.prefetch.PrefetchRules
import io.github.saltboard.data.prefetch.Prefetcher
import io.github.saltboard.data.prefetch.RepositoryPrefetchTarget
import io.github.saltboard.data.prefs.AppPreferences
import io.github.saltboard.data.prefs.DataStoreShareOptionsStore
import io.github.saltboard.data.prefs.LookSettings
import io.github.saltboard.data.prefs.ShareOptionsStore
import io.github.saltboard.data.prefs.StoredVo2HistoryDepth
import io.github.saltboard.data.prefs.Vo2HistoryDepth
import io.github.saltboard.data.repository.CacheCuts
import io.github.saltboard.data.repository.DefaultGarminRepository
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.ProfilePicture
import io.github.saltboard.data.repository.ShareExporter
import io.github.saltboard.data.repository.rereadSavedActivities
import io.github.saltboard.data.request.SyncStatusTracker
import io.github.saltboard.data.reset.AppReset
import io.github.saltboard.data.share.AndroidShareExporter
import io.github.saltboard.data.share.ShareFiles
import io.github.saltboard.data.sync.FreshDataRefresher
import io.github.saltboard.data.update.DataStoreUpdateStore
import io.github.saltboard.data.update.OkHttpUpdateHttp
import io.github.saltboard.data.update.UpdateChecker
import java.io.File
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext

/**
 * Manual dependency injection: one instance per process, created in
 * [io.github.saltboard.SaltboardApplication]. ViewModels get their dependencies from here via
 * `saltboardViewModel { container -> ... }`. To add a dependency: add a `val` (lazy if expensive)
 * and use it in the ViewModel factory.
 *
 * Open for the JVM screenshot renders (android/docs/qa-screenshots.md): they replace only what
 * reaches outside the app ([appLanguage], [preferences], [credentials], [tokenManager],
 * [repository], [updates], [profilePicture], [accountCodes]) and the remembered share choices
 * ([shareOptions]) with synthetic, in-memory versions, draw maps without MapLibre ([mapEngine]),
 * stop the time ([clock]) and keep everything else as the app builds it.
 */
open class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    /**
     * The real dispatchers, chosen here only: every class below that switches threads gets them,
     * and tests give the same classes a test dispatcher instead.
     */
    val dispatchers = AppDispatchers(io = Dispatchers.IO, compute = Dispatchers.Default)

    /**
     * The app's one clock (today, now and the time zone), chosen here only: every class below
     * that needs the time gets it, and tests give the same classes a fake clock instead.
     */
    open val clock: AppClock = SystemAppClock

    /** Lives as long as the process (session state, cache maintenance). */
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + dispatchers.compute)

    /**
     * The app's language choice (the platform per-app language) and the phone's own language list
     * (ADR 0014).
     */
    open val appLanguage: AppLanguage by lazy { PlatformAppLanguage(appContext) }

    /** Default units from the phone's region, which a per-app language does not change. */
    open val preferences: AppPreferences by lazy {
        AppPreferences(appContext) { appLanguage.systemRegion() }
    }

    /**
     * The look of every screen, null until the settings are read. Kept for the process, so an
     * activity that is created again (a rotation) has it in its first frame.
     */
    open val look: StateFlow<LookSettings?> by lazy {
        preferences.look.stateIn(appScope, SharingStarted.Eagerly, null)
    }

    open val credentials: CredentialStore by lazy { DataStoreCredentialStore(appContext) }

    private val userAgent = HttpClients.USER_AGENT

    /**
     * What draws maps, provided to the UI as `LocalMapEngine`: MapLibre on a phone; the JVM
     * renders, where MapLibre's native library cannot load, use [MapEngine.StandIn].
     */
    open val mapEngine: MapEngine get() = MapEngine.MapLibre

    /** MapLibre's HTTP client: OpenFreeMap only, with [userAgent] ([HttpClients.map]). */
    val mapHttpClient by lazy { HttpClients.map(userAgent) }

    /**
     * The developer options' in-memory network log (#224): off until they are turned on, never
     * written anywhere; masks the token held in memory in every entry.
     */
    val networkLog: NetworkLog by lazy {
        NetworkLog(clock, secrets = { listOfNotNull(tokenManager.currentToken()) })
    }

    /** The hidden developer options (Settings, version tapped 7 times) and their log level. */
    val developerOptions: DeveloperOptions by lazy {
        DeveloperOptions(preferences, networkLog, appScope, AndroidLogClipboard(appContext))
    }

    private val baseHttpClient by lazy {
        HttpClients.base(
            userAgent = userAgent,
            debugLogging = BuildConfig.DEBUG,
            networkLog = networkLog,
        )
    }

    open val tokenManager: TokenManager by lazy {
        TokenManager(
            credentials,
            HttpTokenExchanger(baseHttpClient, clock = clock, io = dispatchers.io),
            clock = clock,
        )
    }

    /**
     * Raw responses on disk; also holds the activity index and the parsed FIT extras (subfolder).
     */
    private val cacheDir = File(appContext.filesDir, "garmin-cache")

    /**
     * Ends the session on sign-out: every cache and store write goes through it, so work that
     * started before the sign-out writes nothing afterwards ([SessionFence]).
     */
    private val sessionFence = SessionFence()

    private val diskCache by lazy { DiskResponseCache(cacheDir, dispatchers.io) }

    private val cache: ResponseCache by lazy {
        TwoLevelResponseCache(MemoryResponseCache(), diskCache, sessionFence)
    }

    private val syncStatus by lazy { SyncStatusTracker() }

    private val executor: GarminApiExecutor by lazy {
        GarminApiExecutor(
            tokenManager,
            cache,
            sessionFence,
            clock = clock,
            status = syncStatus,
            io = dispatchers.io,
            compute = dispatchers.compute,
            // Every lost login goes to the session once (it signs out and Login explains why).
            onAuthFailure = { error, began -> session.reportAuthFailure(error, began) },
            log = networkLog,
        )
    }

    private val defaultRepository: DefaultGarminRepository by lazy {
        val api = HttpClients.retrofit(HttpClients.api(baseHttpClient, tokenManager))
        DefaultGarminRepository(
            api,
            executor,
            cache,
            clock = clock,
            statusTracker = syncStatus,
            io = dispatchers.io,
            ownPictureReports = {
                val session = sessionFence.generation();
                { own, fetchedAt -> profilePictureStore.offer(own, fetchedAt, session) }
            },
            accountReports = { outings.accountReport() },
        )
    }

    open val repository: GarminRepository get() = defaultRepository

    private val pictureDir = File(appContext.filesDir, "profile-picture")

    /** Built with the first request, so not at all while the setting is off. */
    private val pictureHttp by lazy { PictureHttp(PictureHttp.client()) }

    /**
     * The own Garmin profile picture, off by default (ADR 0022). [PictureHttp] is the one client
     * without a fixed host; nothing but this store gets it. Outside [cacheDir], so "Clear saved
     * data" deletes it through [ProfilePicture.clear].
     */
    private val profilePictureStore: ProfilePictureStore by lazy {
        ProfilePictureStore(
            preferences,
            { address -> pictureHttp.load(address) },
            pictureDir,
            sessionFence,
            appScope,
            io = dispatchers.io,
            clock = clock,
            reread = { repository.rereadSavedActivities(clock.today()) },
        )
    }

    /** What the screens show of it. */
    open val profilePicture: ProfilePicture get() = profilePictureStore

    /** Parsed runs, laps and device of each opened activity's FIT file (inside [cacheDir]). */
    private val fitExtrasDir: File get() = File(cacheDir, "fit-runs")

    /** The FIT extras of opened activities (Activity detail and Share). */
    val activityRuns: ActivityRunsStore by lazy {
        ActivityRunsStore(
            repository,
            fitExtrasDir,
            sessionFence,
            io = dispatchers.io,
            compute = dispatchers.compute,
        )
    }

    /** The local type/year index of all activities (Activities and its filtered lists; Me). */
    val activityIndex: ActivityIndexStore by lazy {
        ActivityIndexStore(
            repository,
            File(cacheDir, "activity-index.json"),
            sessionFence,
            io = dispatchers.io,
            clock = clock,
        )
    }

    /** Tells whether joined sessions that were set aside belong to the account (ADR 0026). */
    open val accountCodes: AccountCodes by lazy { KeystoreAccountCodes() }

    /** The sessions the user joined; outside [cacheDir], which "Clear saved data" empties. */
    val outings: OutingStore by lazy {
        OutingStore(
            File(appContext.filesDir, "outings.json"),
            sessionFence,
            accountCodes,
            clock = clock,
            io = dispatchers.io,
            reread = { enough -> repository.rereadSavedActivities(clock.today(), enough) },
        )
    }

    /** Saves or shares the Share screen's image (Pictures, or the share sheet). */
    val shareExporter: ShareExporter by lazy { AndroidShareExporter(appContext, dispatchers.io) }

    /** The Share screen's choices per sport. */
    open val shareOptions: ShareOptionsStore by lazy {
        DataStoreShareOptionsStore(appContext, sessionFence)
    }

    /** How far back the VO2max history was read on request. */
    val vo2HistoryDepth: Vo2HistoryDepth by lazy {
        StoredVo2HistoryDepth(preferences, sessionFence)
    }

    /**
     * Bounded cache size policy (architecture.md section 3, "Cache pruning"): leftover range
     * responses, the size budgets and abandoned temp files, and the share images. Run once per app
     * start.
     */
    val cacheJanitor: CacheJanitor by lazy {
        CacheJanitor(
            cache = cache,
            responses = diskCache,
            fitExtrasDir = fitExtrasDir,
            leftovers = { CacheCuts.leftovers(clock.today()) },
            // Share images are handed over once; never keep them (docs/ux-activity-extras.md 3.4).
            emptyDirs = listOf(ShareFiles.directory(appContext.cacheDir)),
            clock = clock,
            io = dispatchers.io,
        )
    }

    /**
     * Prefetch around what the user looks at (android/docs/architecture.md section 10): one
     * low-priority request at a time on IO, gated by the executor's foreground requests and 429
     * cooldown.
     */
    val prefetcher: Prefetcher by lazy {
        val gate = object : PrefetchGate {
            override val foregroundInFlight get() = executor.foregroundInFlight

            override fun isCoolingDown() = executor.isCoolingDown()
        }
        Prefetcher(
            target = RepositoryPrefetchTarget(repository),
            gate = gate,
            rules = PrefetchRules.App,
            conditions = prefetchConditions,
            scope = appScope,
            dispatcher = dispatchers.io.limitedParallelism(1),
            clock = clock,
        )
    }

    /** Network, battery and thermal state for prefetch. */
    private val prefetchConditions: PrefetchConditions by lazy {
        AndroidPrefetchConditions(appContext)
    }

    /**
     * Force update and optional update check (ADR 0011, 0012; both off in dev builds): GitHub
     * only, its own client without the Garmin interceptors, its own DataStore file (kept on
     * sign-out: no personal data).
     */
    open val updates: UpdateChecker by lazy {
        UpdateChecker(
            store = DataStoreUpdateStore(appContext),
            http = OkHttpUpdateHttp(OkHttpUpdateHttp.client(userAgent), dispatchers.io),
            installedVersion = BuildConfig.VERSION_NAME,
            channel = BuildConfig.UPDATE_CHANNEL,
            scope = appScope,
            clock = clock,
            devBuild = BuildConfig.DEV_BUILD,
        )
    }

    /** The images made for sharing. */
    private val shareImages = LocalDataWiper {
        withContext(dispatchers.io) { ShareFiles.clean(appContext.cacheDir) }
        assertEmpty(ShareFiles.directory(appContext.cacheDir))
    }

    /** The map tiles. No MapLibre without its native library, so no tile cache either. */
    private val mapTiles = LocalDataWiper {
        if (mapEngine == MapEngine.MapLibre && !clearMapTileCache(appContext)) {
            throw IOException("The map tiles are still there")
        }
    }

    /**
     * Deleting a file reports no failure, so this does: throws when a file is left in one of
     * [dirs]. The temporary file of a running download does not count; the download deletes it.
     */
    private suspend fun assertEmpty(vararg dirs: File) = withContext(dispatchers.io) {
        val left = dirs.any { dir ->
            dir.walk().any { it.isFile && !CachePruning.isTemp(it.name) }
        }
        if (left) throw IOException("Saved data is still there")
    }

    /**
     * "Clear saved data": what Garmin sends again. The picture goes after the answers, so no saved
     * activity list can bring it back in between. [mapTiles] go after these ([AppReset]).
     */
    private val savedData: List<LocalDataWiper> = listOf(
        LocalDataWiper { repository.clearCache() },
        LocalDataWiper { profilePicture.clear() },
        LocalDataWiper { assertEmpty(cacheDir, pictureDir) },
    )

    /**
     * "Reset to defaults" and "Clear saved data". The first list is the one place that decides what
     * a reset puts back; a new store is added there, or named as kept in `ResetStoresTest`.
     */
    val reset: AppReset by lazy {
        val toDefaults = listOf(
            // First what loads or records something: off, also when the rest is cut short.
            LocalDataWiper { profilePicture.setShown(false) },
            LocalDataWiper { updates.reset() },
            LocalDataWiper { developerOptions.reset() },
        ) + savedData + listOf(
            // The index in memory; its file is gone with the saved data.
            activityIndex,
            shareImages,
            shareOptions,
            // Every other setting in one write, so all screens change in one step.
            LocalDataWiper { preferences.reset() },
        )
        AppReset(appScope, sessionFence, savedData, toDefaults, unfenced = listOf(mapTiles)) {
            resetLanguage(appLanguage)
        }
    }

    /**
     * Every place that holds the signed-in user's data on the device; sign-out empties each one. A
     * new on-disk store adds its wiper here. The joined sessions ([outings]) are not in the list:
     * they alone outlive a change of the key.
     */
    private val localDataWipers: List<LocalDataWiper> by lazy {
        listOf(
            // Raw responses, memory and disk (the whole cache folder).
            LocalDataWiper { cache.clear() },
            activityIndex,
            activityRuns,
            shareImages,
            mapTiles,
            shareOptions,
            vo2HistoryDepth,
            // The own profile picture and its setting.
            profilePictureStore,
            // The network log (memory only) and its extended level.
            developerOptions,
        )
    }

    val session: SessionManager by lazy {
        SessionManager(
            credentials,
            tokenManager,
            appScope,
            sessionFence,
            localDataWipers,
            // After the key: resetting the language recreates the activity, which then shows Login.
            afterKeyRemoved = listOf(languageWiper(appLanguage)),
            ownWork = outings,
        )
    }

    /** The hourly background refresh that `FreshDataWorker` runs. */
    val freshDataRefresher: FreshDataRefresher by lazy {
        FreshDataRefresher(
            credentials,
            repository,
            clock = clock,
            awaitAuthSignOut = session::awaitAuthSignOut,
            shownCards = { preferences.todayArrangement.first().shown },
        )
    }
}

/**
 * Sets the app language back to Automatic on sign-out (ADR 0014, AGENTS.md "Sign-out wipes
 * everything"). Not in the signed-out branch of the UI, which also runs on every start without a
 * key and would undo a language chosen in the system screen before signing in.
 */
internal fun languageWiper(language: AppLanguage): LocalDataWiper =
    LocalDataWiper { language.set(null) }

/**
 * Sets the app language back to Automatic ("Reset to defaults"). Returns the shipped tag of the
 * language on screen when Automatic shows another one: until the activity is created again, its
 * texts are still in that language.
 */
internal fun resetLanguage(language: AppLanguage): String? {
    val chosen = language.choice() ?: return null
    val phone = language.systemLocales()
    language.set(null)
    return AppLocale.stringsTag(listOf(Locale.forLanguageTag(chosen)) + phone)
        .takeIf { it != AppLocale.stringsTag(phone) }
}
