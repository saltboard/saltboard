# Saltboard — Architecture

Read with `docs/product.md`, `design.md`, `docs/health.md`; how recurring things are written: `patterns.md`.

Saltboard is a single-module, single-user Android app (`io.github.saltboard`) that reads the user's own data from
Garmin's official **Personal API**. No backend, no analytics, no Google services.

## 1. Stack

| Area | Choice | Version |
|---|---|---|
| Build | Gradle (no wrapper jar; CI pins it), version catalog `gradle/libs.versions.toml`, SHA-256 dependency verification `gradle/verification-metadata.xml` (CONTRIBUTING.md) | Gradle 9.6.1 |
| Android Gradle Plugin | AGP with **built-in Kotlin** (no `org.jetbrains.kotlin.android` plugin) | 9.5.3 |
| Kotlin | via `org.jetbrains.kotlin.plugin.compose` / `.serialization` (KGP aligned to them) | 2.4.21 |
| SDK | minSdk 31 (Android 12, `docs/adr/0009-min-sdk.md`), arm64-v8a only, compileSdk 37.1 (required by Compose 1.13), targetSdk 37, Java 17 bytecode, JDK 21 in CI | |
| UI | Jetpack Compose BOM, Material 3 (Expressive theme), `material3-adaptive-navigation-suite` | BOM 2026.12.00 (material3 1.5.0) |
| Navigation | navigation-compose, type-safe `@Serializable` routes | 2.10.2 |
| State | lifecycle-viewmodel-compose, `StateFlow` + `collectAsStateWithLifecycle` | 2.11.1 |
| Network | Retrofit (raw `ResponseBody`) + OkHttp | 3.0.0 / 5.5.1 |
| JSON | kotlinx.serialization (`ignoreUnknownKeys`, lenient numbers) | 1.13.0 |
| Storage | DataStore Preferences (+ Android Keystore AES/GCM for secrets), file cache | 1.3.0 |
| Charts | Compose Canvas (`core/ui/chart`) | – |
| Map | MapLibre Native Android + OpenFreeMap styles (no API key) | 13.8.1 |
| Background | WorkManager (`work-runtime`, `FreshDataWorker`) | 2.12.0 |
| DI | manual (`AppContainer`), no Hilt/KSP | |
| Tests | JUnit 4 + kotlinx-coroutines-test, JVM unit tests | 4.13.2 |

Why no Room/Hilt: both need KSP, which adds a version-coupled compiler plugin to a build that can only be
verified in CI. The file cache (raw JSON per request) gives the same offline behaviour for this app with
no schema to migrate. Revisit if queries over many days become slow.

## 2. Packages

```text
io.github.saltboard
├── SaltboardApplication, MainActivity          app entry; edge-to-edge; draws navigation/SaltboardRoot
├── di/                                  manual DI: AppContainer (one instance of everything per process),
│                                        SaltboardViewModel (LocalAppContainer, saltboardViewModel { container -> VM })
├── navigation/                          Routes.kt (routes + TopLevelDestination), SaltboardRoot.kt (AppContainer, settings and theme
│                                        around UpdateGate + SaltboardApp), SaltboardApp.kt (the tab bar of either look), TabBarShell.kt (the bar over the pages),
│                                        SaltboardNavHost.kt (NavHost)
├── core/
│   ├── clipboard/                       SensitiveClipboard: the one clipboard access for sensitive text (Login's key, the copied log)
│   ├── time/                            DateRange (inclusive range, ISO week, month, alignedChunks(size), clipTo(today)),
│   │                                    AppClock (today, now, zone; SystemAppClock is the only reader of the system time)
│   ├── stats/TrendMath                  pure statistics (baselines, slopes)
│   ├── stats/ComparableDays             which days of two periods are compared
│   ├── metric/                          pure health rules: activity groups, activity totals, the sessions of an outing
│   │                                    and their totals, body composition, fitness, Sleep Coach, DetailMetric
│   ├── units/                           UnitSystem, ClockFormat
│   ├── coroutines/                      suspendRunCatching (cancellation-safe runCatching), AppDispatchers (io, compute)
│   ├── legal/OpenSourceNotices          the in-app licence screen's data
│   └── ui/                              shared UI only (no data access)
│       ├── theme/                       Color (fallback schemes), SaltboardColors (trend + activity group colors), LookColors (one bundle per
│       │                                color style and theme) with CalmColors, Type, Spacing,
│       │                                Theme, ActivityIcons
│       ├── components/                  SaltboardMainTopBar, SaltboardSubPage, SegmentedGroup, DataSourceLine, SaltboardStateView, SaltboardCard, numbers
│       ├── translucent/                 experimental translucent bars look: backdrop blur, SaltboardScreenContent, policies (translucent-bars.md)
│       ├── chart/SaltboardCharts               SaltboardLineChart, SaltboardColumnChart, SaltboardRangeBars, SaltboardStackedBar (Compose Canvas)
│       ├── session/                     what the list, Today, the detail, the joined view and Share have in common for
│       │                                joined sessions: metrics and their glyphs, the offer, the notice with Undo, the picker
│       ├── map/TrackMap                 MapLibre track map (one track, or one per part), map tile cache, MapLibreSetup (MapLibre start, its HTTP client)
│       ├── art/                         illustrations: sport art, scenes, metric icons (generated data in app/src/generated/kotlin)
│       ├── UiState, Format, Browser
│       ├── AppLocale (formatting locale), AppLanguage (per-app language: the only LocaleManager caller, ADR 0014),
│       │   AppNightMode (theme: the only caller of setApplicationNightMode, ADR 0025)
├── data/
│   ├── auth/                            CredentialStore (encrypted DataStore), KeystoreCipher, AccessToken/TokenParser,
│   │                                    TokenManager (+HttpTokenExchanger), SessionManager (auth state, sign in/out),
│   │                                    SessionFence + LocalDataWiper (sign-out wipe, no late writes)
│   ├── reset/                           AppReset: "Reset to defaults" and "Clear saved data" for a person who stays signed in
│   ├── network/                         GarminApi (Retrofit, all endpoints), GarminApiExecutor (auth, 204, 401, 429, cache),
│   │                                    HttpClients, GarminEndpoints,
│   │                                    NetworkLogInterceptor (the one way requests reach the NetworkLog)
│   ├── devlog/                          NetworkLog (in-memory ring buffer, developer options, #224), LogMasking,
│   │                                    NetworkLogText (copy text), DeveloperOptions (on/off, basic/extended)
│   ├── request/                         how a request runs, set by the caller and read by the executor: CacheOnlyRequest,
│   │                                    PrefetchRequest, QuietRequest; what it reports back: DataAgeCollector, SyncStatus
│   ├── error/                           GarminException, the one error type of the data layer, mapped to messages by core.ui
│   │                                    and features; SafePath (redacted request paths)
│   ├── json/GarminJson                  Json config, decodeGarmin(), GInt/GLong lenient number types
│   ├── model/                           @Serializable models: Daily, Sleep, Wellness (HRV, HR, Body Battery, SpO2),
│   │                                    Profile (VO2max, fitness age, weight, HR zones, settings), Activity (+details, polyline),
│   │                                    ActivityExtras (the FIT extras: runs, laps, streams, HR zones; FitFileResult), FitDevice
│   ├── cache/                           ResponseCache (memory LRU + disk files), CachePolicy (freshness), CacheJanitor + CachePruning,
│   │                                    replaceFile (a cache file replaced in one step)
│   ├── activities/                      ActivityIndex + ActivityIndexStore (local index of all activities, for filters),
│   │                                    OutingStore (the sessions the user joined, ADR 0018)
│   ├── picture/                         the own profile picture (ADR 0022): PictureAddress, PictureHttp (its own client,
│   │                                    the only one without a fixed host) with PublicDns, PictureDecoder, ProfilePictureStore
│   ├── fit/                             FitParser and the parsers of the FIT extras (FitRuns, FitLaps, FitStreams,
│   │                                    FitHrZones, FitDevices); ActivityRunsStore (the ActivityExtrasRepository)
│   ├── prefetch/                        PrefetchRules, PrefetchPlanner (pure), Prefetcher, AndroidPrefetchConditions (§10)
│   ├── prefs/                           AppPreferences (non-secret settings; LookSettings, the look settings read together), ShareOptionsStore (share choices per sport),
│   │                                    Vo2HistoryDepth (oldest day read by "Show earlier")
│   ├── share/                           ShareFiles (share PNG, FileProvider chooser, Pictures copy), AndroidShareExporter
│   ├── sync/                            FreshDataWorker (hourly, WorkManager) runs FreshDataRefresher
│   │                                    (today + yesterday, today's 28-day context)
│   ├── update/                          force update + opt-in update check (ADR 0011): SemVer, AppVersionsParser,
│   │                                    GitHubReleases, UpdatePolicy (pure), UpdateStore, OkHttpUpdateHttp, UpdateChecker
│   └── repository/                      GarminRepository (interface), DefaultGarminRepository, RangeCalls, DayCalls, PeriodCalls,
│                                        Part, PageParts and PartLoader (how a screen holds and loads its parts), GarminLimits (days of the long requests, activity page sizes), the interfaces features
│                                        use for the rest of the data layer: ActivityExtrasRepository (FIT extras),
│                                        ShareExporter (share image), OutingRepository (joined sessions); SessionGroup
│                                        (the parts of an outing, each loading on its own), SessionEdits (join, keep
│                                        separate, separate, undo)
└── feature/                             one package per screen: <Name>Screen.kt + <Name>ViewModel.kt
    ├── login/        key entry and sign-in
    ├── today/        the day: cards, insights, steps sync check
    ├── arrange/      "Arrange Today": move and hide its cards
    ├── trends/       Week + Month (TrendsPeriod), aggregation
    ├── activities/   paging list with filters and the activity index
    ├── me/           VO2max over the years, fitness age, the last weeks, the own months, weight, the first weeks, the list
    │                 of all metrics
    ├── activitydetail/ map, stats, charts, laps, runs and other FIT extras
    ├── joined/       joined sessions as one: numbers, map, heart rate and a table of the parts
    ├── metricdetail/ one metric over a day / week / month / year, fitness and weight details
    ├── share/        share image of an activity: the screen renders it, ShareViewModel.export hands it
    │                 to the ShareExporter (progress, success and failure as state)
    ├── settings/     settings, licences, the app language picker (+ Updates: UpdateCheckGroup)
    ├── devoptions/   the hidden developer options, the network log and one entry of it (#224)
    └── update/       UpdateGate (updateGateContent, pure) + "Update required" screen (wraps the app in
                      SaltboardRoot), Today's update card
```

Rules:

- `feature.*` may depend on `core.*`, `data.repository`, `data.model`, `data.error` and these public types,
  never on `data.network` internals or another feature:
  - `di.saltboardViewModel`, the ViewModel factory every `XScreen` uses (§5);
  - the session API: `data.auth.SessionManager` with its `SignOutReason`, `SessionEnd` and `CREATE_KEY_URL`;
  - the settings: `data.prefs.AppPreferences` (Settings reads and writes them; other screens get their flows as
    ViewModel parameters), `data.prefs.ShareOptionsStore` (Share's choices per sport) and
    `data.prefs.Vo2HistoryDepth` (how far back the VO2max history was read on request);
  - `data.cache.CachePolicy`, the freshness rules a screen's auto-refresh follows;
  - `data.fit.GarminProducts` (a `data.model.GarminProductNames`), the device model names of the attribution line.
  `feature.update` and `feature.settings` also use the public API of `data.update`, and `feature.activities` that
  of `data.activities` (the activity index behind its filters), as does `feature.me`, which only reads the index that is on the
  phone; `feature.settings` and `feature.devoptions` use
  the public API of `data.devlog` (the developer options and their network log), and `feature.settings` that of
  `data.reset`; Today gets its update card and the message of a reset as slots from `navigation`.
- `core.*` never depends on `di`, `feature` or `navigation`. `core.ui` uses no `data` package except
  `data.model` and `data.error`; the pure packages `core.time`, `core.stats`, `core.metric` and `core.units`
  never use `core.ui`.
- Inside `core.ui` the packages are layers: each uses only those before it ([patterns.md](patterns.md) "Shared UI").
- `data.*` never depends on `core.ui`, `feature` or `navigation`; `di` never on `feature` or `navigation`.
- Inside `data`, `data.network` and `data.request` never use `data.repository`, which is built on them, and
  `data.model` and `data.error` use no other `data` package except `data.json` ([patterns.md](patterns.md)
  "The data layer").

`ArchitectureRulesTest` checks these rules on every import and fully qualified reference in `app/src/main`.
The code follows them: `app/src/test/resources/architecture-allowlist.txt` lists no break. A break that cannot be
removed in the same change is listed there, one line per file and referenced declaration, with the issue that
removes it; the test fails on a break that is not listed and on a line that no longer matches a break.

## 3. Data flow

```text
Compose screen ──collectAsStateWithLifecycle── ViewModel(StateFlow<UiState>)
                                                   │  suspend calls
                                            GarminRepository  ── cuts ranges (RangeCalls), clips to today,
                                                   │                merges + sorts
                                            GarminApiExecutor ── cache lookup (CachePolicy) → token → call → decode
                                              │          │
                                      ResponseCache   GarminApi (Retrofit) ── OkHttp: Accept */*, User-Agent, Bearer
                                                         │
                                               TokenManager ── memory → encrypted DataStore → POST token (ApiKey)
```

- **Auth.** `TokenManager.validToken()` returns a JWT valid for at least 5 more minutes: from memory, then
  from the encrypted store, otherwise it exchanges the stored key (`POST …/personal-api-key/token`,
  `Authorization: ApiKey <key>`; body is plain-text JWT, JSON handled too; expiry from the `exp` claim).
  On a 401 the executor invalidates the token, re-exchanges once and retries; a second 401 throws
  `Unauthorized`. 401/403 on the token call throws `InvalidApiKey`.
- **Network.** The Garmin clients (`HttpClients`) reach only `GarminEndpoints.HOST`: any other host fails
  before a connection, redirects are not followed (a 3xx is an HTTP error), and the bearer token is added
  only to requests for that host. The map and update clients are as closed; the one client without a fixed host is that
  of the profile picture, below.
- **Profile picture** (`data/picture/`, ADR 0022; "Show my Garmin profile picture", off by default). The first page of every
  activity list, from Garmin or from the cache, names the owner's picture (`ownerProfileImageUrlLarge`, else `…Medium`, else
  `…Small`). `ActivityPageSerializer` reads it beside the rows, so the address is in no model, and `DefaultGarminRepository`
  passes it with the time Garmin sent the list, and the session in which it was asked for, to `ProfilePictureStore.offer`, which returns at once. A list whose rows
  name several owners says nothing, and an activity's own answer is never asked.
  - *When it loads:* only with the setting on. The newest list decides, since the saved lists of settled days keep naming
    earlier pictures. An address already kept costs nothing; another one is loaded; none deletes the kept picture.
    After any request the next one waits an hour, and a week for an address whose server said no (404, not a picture, too
    large, a refused redirect), counted across starts. Turning the setting on reads the saved lists again, without a
    request to Garmin (`rereadSavedActivities`).
    Only one load runs at a time, and nothing is asked for when the time of the request cannot be saved.
  - *How:* `PictureHttp`, its own OkHttp client without interceptors, cookies or cache: HTTPS on port 443, at most 3
    redirects that pass the same check as the first address, 2 MB counted while streaming, 20 s in total. `PublicDns`
    refuses a name with any address that is not public; OkHttp connects to exactly what it returns.
    `PictureDecoder` takes PNG, JPEG and WebP by their first bytes, reads the sides first (at most 4096 px), refuses a file that is cut off and makes a square
    of at most 192 px.
  - *What is kept:* `filesDir/profile-picture/` with that square, encoded anew, and `record.json` (hashes of addresses and
    two times). The setting, "Clear saved data" (`ProfilePicture.clear`), "Reset to defaults" and sign-out (`LocalDataWiper`) delete it under the
    store's lock and cancel a running load, whose result is written only while its job is active and through `SessionFence`.
  - *What shows it:* `SaltboardRoot` provides `LocalProfilePicture`; `PersonPicture` and the Me tab's icon draw it or the glyph
    in the same size, so no screen waits or moves. `OpenHostRulesTest` checks that nothing else uses any of this.
- **Secrets.** Key and token are encrypted with AES-256/GCM using a non-exportable Android Keystore key
  (`KeystoreCipher`, alias `saltboard_secrets_v2`, StrongBox-backed when the phone has one, otherwise the TEE; no
  unlocked-device requirement because the background refresh runs while locked) and stored as `v2:`+Base64 in
  DataStore `saltboard_secure`. Backups and device transfer
  are disabled. `AccessToken.toString()` is redacted; the HTTP logger prints only method, path, status and time
  (debug builds). Exception messages carry only redacted path templates (`SafePath`), never a cause's message.
  `network_security_config.xml`: HTTPS only, system CAs only, no pins.
- **Damaged files.** Every DataStore file is made by `appDataStore` (`data/prefs`), which replaces a file that cannot be read
  (a power loss during a write) with an empty one, so the app starts with its defaults instead of failing on every start:
  the settings, Share's choices and the update check. A damaged `saltboard_secure` becomes a key that does not decrypt: the
  first request ends the session (`NoApiKey`) as a rejected key does, which wipes the person's data, and Login asks for the
  key. Nothing of a damaged file is kept or logged. The files outside DataStore need no handler: a damaged activity index,
  joined sessions, FIT extras or profile picture reads as missing, and a damaged cached response is an error of its own
  card until a pull asks Garmin again (`DamagedStoresTest`).
- **No data.** HTTP 204, an empty body or `null` → `null`/empty list. Sleep nights with no sleep time are dropped.
  Where Garmin answers 404 for "nothing here" (a day without a fitness age, an empty weigh-in search block) the
  404 is cached like a 204 (`GarminApiExecutor.getOrEmpty`), under the same data-age rules: a settled day is
  never asked again and a cache-only peek finds it. The activity details (`activity/{id}/details`) are read the
  same way (`getOrEmptyKeepingData`): Garmin can answer 404 for them for every activity of an account (#225), so
  their 404 is cached as "no details" under the activity max age (7 days) like an empty answer, and asked again
  only when that entry is stale, on a pull-to-refresh or on the reload of an activity whose day is still live,
  the occasions on which the app reads the summary again and could learn that the activity changed. A 404 never
  replaces cached details that have data: they are kept and stored again with the new time. The summary's
  `metadataDTO.lastUpdateDate` is not used for this: it carries no time zone, and the summary loads in parallel
  with the details and is itself re-read only on those occasions. The activity's own 404 (`activity/{id}`)
  stays an error ("Not available for this account").
- **Rate limits.** HTTP 429 → wait `Retry-After` (else 2, 4, 8 s; max 60 s), up to 3 retries, then `RateLimited`
  (at once when `Retry-After` is over 60 s: never retry before Garmin allows it) and a shared cooldown
  (Retry-After, else 5 min; 1–15 min) during which requests serve the cache or fail fast. One request waits at
  most 60 s in total (shared cooldowns plus its own backoffs), then gives up with `RateLimited`.
  A prefetch request or a quiet read (§10.2 rule 5) never retries: its 429 fails at once and starts the same
  shared cooldown (Retry-After, else 60 s; 1 s–15 min) without touching the sync status, so prefetch stops and
  the screens keep working.
  The parts of a range are fetched sequentially; parts of a snapshot run in parallel. Concurrent requests for the same
  cache key are deduplicated (one lock per key, `KeyedLocks`, kept only while a request holds or waits for it; the
  waiter reuses the response). Every request handles the status codes in one place; only the 429 policy and the
  sync status differ between a screen's request and a prefetch request or quiet read.
- **Time.** Today's date, now and the time zone come only from `core.time.AppClock`: `AppContainer.clock`
  (`SystemAppClock`, the one place that reads the system time) is handed to every class that needs it, and
  composables read `LocalAppClock`. Tests pass a `FakeClock` (`testing/`) and move it, for example past
  midnight; tests of the whole app with synthetic data and the QA renders stand still at one time of day (`QaClock`).
- **Ranges.** `DefaultGarminRepository.requestRanges` cuts the range of every `RangeCall` into buckets of at most 28 days,
  the smallest limit of Garmin's range requests (HRV/maxmet 28 d, sleep summaries and Body Battery 31 d,
  dailysummaries v2 and weight 365 d). Only the pages of daily summaries and the weigh-in search ask for up to 365 days at
  once (`GarminLimits`). Activity sweeps (`activitiesIn`, the
  activity index) ask for 100 rows a page but only stop at a page with fewer than 40 (the verified `limit`), so a
  silent cap cannot lose activities; rows without an id are dropped.
- **Cache.** Raw response bodies keyed by a logical key (e.g. `sleep/day/2026-12-01`), in memory (LRU, at most 4 M chars ≈ 8 MB of bodies and 200 entries)
  and on disk (`filesDir/garmin-cache`). Staleness by data age (`CachePolicy`, `Freshness.Days(lastDate)`):
  today (and ranges ending today or later) is fresh for 5 min; yesterday for 30 min until noon local time; a day
  is final from noon of the next day — a response stored after that is never refetched, one stored before is
  fetched once more. Activities 7 days, the open-ended activity list 5 min. `refresh = true`
  (pull-to-refresh) skips the lookup. Range calls use epoch-aligned 28-day buckets; the bucket holding today is
  split into its settled days and a live tail (yesterday + today), so refreshing the current week/month costs
  two days per endpoint. When Garmin is unreachable (offline, rate limited) the stale body is served
  (stale-while-revalidate) and `GarminRepository.syncStatus` says offline. Logout clears it.
  The joined sessions (`filesDir/outings.json`) are the user's own data, not a cache: "Clear saved data", "Reset to defaults" and the
  pruning below never touch them (ADR 0018). After a change of the key they are set aside until their account is confirmed
  ("Auth and session" below).
- **Cache pruning (bounded size).** `data/cache/CacheJanitor` runs once per app start (5 s after launch, in
  `appScope`, best effort): (1) drops the range responses no request will use again
  (`CacheCuts`: while today is inside a 28-day bucket its settled part and live tail
  move every day, so yesterday's keys are orphaned; listed for the current bucket and the two before it, never a
  key today's requests use; the weigh-in search's newest block is cut at the day before today's bucket, so its
  earlier cuts are listed too, `WeighInSearch.leftoverKeys`); the cuts of the last 7 days go only once all of today's
  is stored, because they are what the first opening of a day shows ("The first opening of a day" below); (2) trims
  `garmin-cache/` (raw responses) above 64 MiB down to 48 MiB and `garmin-cache/fit-runs/` (parsed FIT extras) above
  16 MiB down to 12 MiB, oldest stored first, and deletes temp files (`*.tmp`) older than an hour; (3) empties
  `cacheDir/share/`. The policy is pure (`CachePruning.trimPlan`, `CachePruningTest`, `LeftoverKeysTest`). Evicting
  a settled day only costs one request if it is opened again; the activity index is never evicted.
- **The first opening of a day.** A range that ends today has another key every day, so after midnight a cache-only read
  finds nothing, although the numbers of the evening before are on the phone. Me and the list of all metrics therefore
  read with `GarminRepository.newestCached`: for today, else as of the newest of the last 7 days that has everything the
  request needs (`CacheOnlyRequest.asOf` stands for today in every range, so the keys are those of that day). The value
  keeps its own fetch time, so it is stale and dated, and the requests of today run as if nothing had been found. Every
  other cache-only read stays strict (`cachedOnly`): Trends, the pager and prefetch take a hit for "nothing to fetch"
  (`MeAfterMidnightTest`).
- **Smart auto-refresh.** `AutoRefreshEffect` (`core/ui/Freshness.kt`) calls the ViewModel's `refreshIfStale()`
  whenever the screen is RESUMED (foreground, screen on, tab switch) and every 10 min while Today is visible.
  ViewModels load inside `repository.withDataAge { }`, which reports the fetch time of the oldest live (not yet
  final) response used; `repository.isStale(updatedAt, lastDate)` decides whether to reload (no spinner over
  content: the wavy `SaltboardRefreshBar`; a failed automatic refresh keeps the shown numbers silently). The attribution
  line shows "as of 14:05" once the data is older than 30 minutes, or "Offline · saved 14:05" (tap = refresh). The same refresh-on-return runs
  on Activities (the loaded list's data age: a range ending today after 5 min, open-ended list after 5 min,
  settled ranges never; new activities are merged at the top), metric detail (each history chunk, fitness-age
  sample and the Day chart keep their age; only stale or failed parts are refetched) and activity detail (a
  failed first load, details download or FIT download is retried; an activity of a live day is reloaded once
  its fetch time, `Fetched.fetchedAtMillis`, is stale by the same day rule). All of them refresh behind the content: the wavy
  bar, never a spinner, and a failure keeps what is shown. `data/sync/FreshDataWorker`
  (WorkManager, hourly, network + battery not low, scheduled while signed in from `SaltboardApplication`)
  runs `FreshDataRefresher`, which refreshes today + yesterday and Today's 28-day context so the app opens
  fresh. Garmin only has new data after the watch synced to Garmin Connect.
- **Steps catching up with a new activity.** The API can list an activity while the day's summary
  still ends before it. When today's newest activity ends after the summary's `wellnessEndTimeGmt` (`StepsSyncCheck`), Today
  fetches only `usersummary/daily` again after 1, 3 and 10 min (at most 3 requests per activity, skipped while
  hidden, offline or in the 429 cool-down) and shows "Steps still syncing" meanwhile (`docs/ux-home.md` §5.9).
- **Per-card loading.** A screen is a set of cards, and each card has its own state: loading (its own
  placeholder, or its cached value while it refreshes), shown, empty (hidden, or shown with `—`/`0` as
  `docs/ux-empty-states.md` says) or failed (its cached value, else an inline Retry). The ViewModel launches
  each part (one endpoint or range) on its own and publishes it as soon as it returns; a card updates once its
  own parts have arrived, and the screen state is rebuilt on each arrival, off the main thread. No screen
  awaits all its parts before the first render. Today, Trends and Me hold their parts in one way (`PageParts`, `PartSlot`),
  and Today and Trends load them through one `PartLoader` ([patterns.md](patterns.md) "Parts"). The cache peek (`cachedOnly`, §10.2 rule 9) shows every card
  that is cached; only the uncached ones show their placeholder. An automatic refresh replaces the parts that
  succeeded and keeps the cached value of the parts that failed (a pull-to-refresh also reports the error).
  A slow or failing request holds only its own card; the other cards stay rendered and usable. A 429 never
  holds a card that is cached or has already arrived; other uncached cards may wait out the shared
  cooldown ("Rate limits" above), then each loads or shows its own rate-limited state, never a
  whole-screen state.
- **Errors.** Everything is a `GarminException` (sealed). Each part captures its own failure (`Part.Failed`),
  so one failing endpoint never blanks or freezes the other cards ("Per-card loading").
  UI messages: `GarminException.messageRes()` (strings.xml). The FIT file of an activity (waves, laps, watch
  model) is never silently missing: `FitExtrasState` + `FitNotice` (`feature/activitydetail/FitExtras.kt`)
  show a hint card with Retry for offline / 429 / other download failures and a quiet note when Garmin has no
  file (404, 204) or it cannot be read. The activity details (track and series) load on their own after the
  summary: `DetailsState` (loading / loaded / failed) + `DetailsNotice` (`DetailsState.kt`). A failure leaves the
  stats on screen and, once the FIT file has loaded, names in a hint card only what the summary promises and
  neither the details nor the FIT file brought ("Map and charts didn't load", "Map didn't load" or "Charts didn't
  load"; no card when the FIT file stood in for all of it); its Retry asks only for the details, and is disabled
  while any details request runs. A failed pull keeps shown details and reports the error in the snackbar. No details on
  Garmin (404, cached as no details, "No data" above) is not a failure and shows nothing, not even on a pull:
  the map then draws the FIT file's positions, and the heart-rate and speed charts, the run and lap windows of
  them and the run bands on the session charts use the FIT streams.
- **Auth and session** (ADR 0013). A lost login is routed once, by the data layer, never by a screen.
  `GarminApiExecutor` (the only caller of `TokenManager.validToken()`, foreground and prefetch alike) passes
  every error with `requiresLogin` — `InvalidApiKey` (the token exchange answered 401/403), `Unauthorized`
  (a data call still 401 after one re-exchange) and `NoApiKey` — to `SessionManager.reportAuthFailure()` and
  then throws it as usual, with the session the request began in: an error of an earlier
  session is ignored. A data call's 403 or any other status is an ordinary `Http` error and keeps the
  login. `reportAuthFailure` returns at once and signs out in `appScope`: deduplicated (parallel failures
  cause one sign-out), ignored when no key is stored (a request that outlived a sign-out), and it sets
  `signOutReason = KeyRejected` before the wipe. The wipe is the same as Settings → Log out but for the
  joined sessions: every `LocalDataWiper` listed in `AppContainer` (response cache, activity index, FIT extras, share
  images, map tiles, share choices, the profile picture; each one runs even when another fails), then key and token, always; serialized with
  a user sign-out. It runs inside `SessionFence.end`: every cache and store write (`GarminApiExecutor`,
  `TwoLevelResponseCache`, `ActivityIndexStore`, `ActivityRunsStore`, `OutingStore`) captures the session generation when
  its work starts and is dropped when the session ended meanwhile, so a request still in flight cannot
  bring the old account's data back. Wiping the key
  turns `authState` to `SignedOut`; `SaltboardApp` observes it, navigates to Login clearing the back stack,
  and Login shows "Your key was rejected or expired. Sign in again." (`login_error_session_expired`).
  ViewModels take no `SessionManager` for errors and never sign out: most stop a load that failed with a
  `requiresLogin` error without an error card (Login replaces the screen); other errors show their normal
  error state. `FreshDataWorker`
  never navigates: its failed request has already been reported, and its `FreshDataRefresher` waits for the
  sign-out (`awaitAuthSignOut()`) so the next app start opens Login. The reason is kept in memory only: after a
  background sign-out and a process restart, Login opens without the explanation.
- **Joined sessions after a change of the key** (ADR 0026). A rejected key and "Replace key" end the session with
  `SessionEnd.KeyChange`: `OutingStore` (the one `OwnWork`) moves the joins to the field `aside` of its file instead of
  deleting them, inside `SessionFence.end` and before the key goes; "Log out" (`SessionEnd.LogOut`) deletes the file and the
  key of the codes, also when it waited for an automatic sign-out.
  - *The account* is the one owner of all rows of an activity list (`ActivityPage.owner`). `activities()` reports it
    (`OutingStore.accountReport`) and waits for the store before it returns the list. The report holds the session from
    before the request, so a late list of the old account is dropped; a store that fails never fails the list.
  - *The code* of the account comes from `AccountCodes` (HMAC-SHA256 in the Android Keystore). While sessions wait, no new
    key is made, as its codes would match nobody. Joins without a code get it from the saved lists
    (`prepareSetAside`) before the fence is entered: reading the cache takes the fence's lock.
  - *The question* of "Replace key" follows `onKeyChange`, which learns a missing code in the same way: the sessions come
    back, they go, or there are none to name.
  - *The flow* `outings` has only the sessions in use; Login follows `isSetAside`. `MainActivity.onStart` deletes sessions
    that have waited for more than 30 days.
- **Reset to defaults** (`data/reset/AppReset`; what goes and what stays: `docs/product.md` §3 Settings). Two lists of
  `LocalDataWiper`s in `AppContainer` decide it: the saved data, which "Clear saved data" uses alone, and all steps of a
  reset around it.
  - *Order:* profile picture, update check and developer options off; the saved data; the other settings in one
    DataStore write, so the look changes in one step (another theme creates the activity again); the map tiles; the app language last, because it creates the
    activity again.
    Every step runs even when another fails, and can be repeated. A deletion that leaves a file counts as failed
    (`assertEmpty`), and so do map tiles that MapLibre does not confirm.
  - *Fence:* all but the last two run in `SessionFence.clear`, which drops the writes of everything asked for before, like the end of a
    session. The joined sessions are written through `writeOwn`, which only a sign-out drops, so a join made meanwhile
    is kept. The map tiles stay outside: no fenced write brings them back, and MapLibre may take up to 5 s, in which
    no new answer could be stored. The key and the token are in neither list.
  - *Then:* `AppReset.outcome` holds how it ended until its message was shown; it lives in the process, so it outlives
    the activity. `SaltboardApp` opens Today as the only screen and forgets the saved tabs (`startOver`, also used at
    sign-out), the filter and the length of Trends in memory. `ResetMessage` says "done" on Today, and that something
    is left on Settings or, when the person has gone there, on Today; it waits while the texts are still in the language that goes.
  - *A new key or store* fails `ResetStoresTest` until it is named there as reset or kept.

## 4. Repository API (what features call)

All `suspend`, main-safe, cached; `refresh: Boolean = false` everywhere.

| Function | Endpoint | Returns |
|---|---|---|
| `dailySummary(date)` | `usersummary/daily` | `DailySummary?` |
| `sleep(date)` | `sleep/dailySleep` (flat) | `DailySleep?` |
| `hrv(date)` | `hrv/{date}` | `HrvDay?` |
| `heartRate(date)` | `wellness/dailyHeartRate` | `HeartRateDay?` (`samples()`) |
| `fitnessAge(date)` | fitnessage v2 (a 404 is cached as no data, §3 "No data") | `FitnessAge?` |
| `dailySummaries(range)` | `v2/dailysummaries` (unwrapped from `data`) | `List<DailySummaryV2>` |
| `sleepSummaries(range)` | `dailySleepSummariesByDate` | `List<DailySleep>` |
| `hrvSummaries(range)` | `hrv/daily/{s}/{e}` | `List<HrvSummary>` |
| `bodyBattery(range)` | `bodyBattery/reports/daily` | `List<BodyBatteryDay>` (`samples()`, `highest`, `lowest`) |
| `maxMetrics(range)` | `maxmet/daily` | `List<MaxMetDay>` |
| `weighIns(range)` | `weight/range?includeAll=true` | `List<WeightEntry>` (grams; `weightKg`) |
| `weightHistory(range)` | the same requests as `weighIns` (no extra call) | `WeightHistory`: the weigh-ins plus `previous`, the latest real weigh-in before the range (an earlier one of the first bucket, else Garmin's `previousDateWeight` of any part; placeholders with a null or 0 weight are none). `LatestWeighIn.of(history, day)` is the one "latest weigh-in" rule (Weight detail hero). `previousDateWeight` reaches only ~31 days before the range |
| `weighInBlock(block)` | `weight/range?includeAll=true`, one call for an aligned block of ≤ 365 days (key `weight/block/…` through `GarminApiExecutor.getOrEmpty`: a 404 is cached like a 204, so a settled block, empty or not, is fetched once ever, also not again on a pull-to-refresh) | `List<WeightEntry>`; used by `WeighInSearch.latestUpTo(end, coverFrom, today)` (epoch-aligned 364-day blocks, newest first, until they cover `LOOK_BACK_YEARS` = 5 full years, ≤ 6, stops at the first hit or failure; each block is the whole aligned block cut only at the day before today's 28-day bucket, so every search of a day asks for the same keys whatever its end): `WeighInLookup.Found` / `None` / `Failed` |
| `activities(start, limit, range?, type?)` | activity search, one page | `List<ActivityListItem>` |
| `activitiesIn(range)` | activity search, all pages | `List<ActivityListItem>` |
| `activity(id)` / `activityDetails(id)` | activity / details (a details 404 is cached as no details, §3 "No data") | `Activity?` / `ActivityDetails?` (`series(key)`, `xy()`, `track()`) |
| `downloadActivityFile(id, file)` | FIT zip | `ActivityFileDownload`: `Saved`, `NoFile` or `TooLarge` |
| `clearCache()` | — | |

`DayCalls` (`data/repository`) defines a day's requests once: summary, sleep, HRV, HR, Body Battery, activities,
weigh-ins (as `weightHistory`: the day's weigh-ins and the one before them) and the 28-day context (daily and sleep summaries). Today, prefetch and `FreshDataRefresher` load each one
on its own, so they ask for the same cache keys, and only what the shown cards read: `DayCalls.forCards` is the one place that
says which card needs which request (`docs/ux-home.md` §4.1). `PeriodCalls` does the same for a week or month: the period's own
parts (daily summaries, sleep, HRV, activities, maxmet, weigh-ins with the weigh-in before the period), loaded for
the shown period and its comparison period, plus the 28-day baseline and the fitness age at the period's end; Week,
Month and prefetch load each one on its own (§3 "Per-card loading").

Model rules: every field nullable with a default; integers use `GInt`/`GLong` (accept `12` and `12.0`);
a model holds only the fields the app reads — unknown keys are ignored, so a field is added when something needs it.
Field names must come from `fixtures/personal-api`, which documents the answers of the API, also the endpoints and
fields the app does not use.
Activity series are looked up **by key** (`ActivityDetails.KEY_*`), never by position.

## 5. How a feature plugs in

1. Route: add a `@Serializable` route in `navigation/Routes.kt` and a `composable<Route>` in `SaltboardNavHost`
   (`navigation/SaltboardNavHost.kt`). Top-level tabs go into `TopLevelDestination`. A tap opens the route with
   `TapNavigator.open`, which plays its haptic (`design.md` §8).
2. ViewModel: `class XViewModel(repository, …) : ViewModel()` exposing `StateFlow<XUiState>`;
   load in `init`, `refresh()` for pull-to-refresh, cancel the previous load job when inputs change.
   Load, refresh and fail per card: each part is launched on its own and published when it returns (§3
   "Per-card loading").
   Never sign out on an error: a `requiresLogin` error is already routed to the session (§3, "Auth and
   session"); just stop that load without an error card.
3. Screen: `XScreen(args, callbacks)` wires the ViewModel:
   `val vm = saltboardViewModel { XViewModel(it.repository) }` (use `key =` when the VM has arguments),
   `collectAsStateWithLifecycle()`, then a stateless `XScreenContent(state, callbacks)` draws it
   (`Scaffold` + `SaltboardMainTopBar` and `PullToRefreshBox`, or `SaltboardSubPage`), so previews and Compose tests
   need no container (Login, Share and Activity detail). App settings reach the screen through
   composition locals (`LocalSurfArt`, `LocalUnitSystem`, …) or the ViewModel, which gets their flows and
   setters from the container (`it.preferences.surfMode`, `it.preferences::setSurfMode`); a composable never
   writes a setting itself. `LocalAppContainer` is read only in `di/SaltboardViewModel.kt` and
   `navigation/` (`ArchitectureRulesTest`).
4. Text: all in `res/values/strings.xml` (English) plus the same key in every shipped language
   (`docs/ux-i18n.md`). Numbers/dates via `core/ui/Format` (the formatting locale, `AppLocale`).
   Measured values (distance, pace, speed, weight, volume, temperature, elevation) only through `Format` with
   the user's `UnitSystem` (`core/units`, `LocalUnitSystem`; spoken units via `spokenMeasure`), never ad-hoc
   conversions (`docs/ux-units.md`).
5. Look: tokens from `core/ui/theme` (`MaterialTheme.colorScheme`, `SaltboardTheme.colors`, `SaltboardSpacing`,
   `tabularNumbers()`/`metricNumber()`); charts only through `core/ui/chart`, maps only through `core/ui/map`.
   Experimental APIs: wrap them in one `core/ui` file each.

Planned structural changes are tracked as GitHub issues.

## 6. Testing

- JVM unit tests (`app/src/test`), run in CI before every build: `gradle testDebugUnitTest`.
- `ModelParsingTest`: every model against trimmed Personal API responses in
  `app/src/test/resources/fixtures/` (cut from `fixtures/personal-api`). The fixtures are **fully synthetic**
  (marker file `.synthetic`): only the response *shapes* come from Garmin (keys, nesting, types, nulls, list
  lengths, enum strings, type ids, unit keys and factors); every value is made up by
  `tools/generate_fixtures.py` from a fixed seed, and a second run gives the same bytes:
  - **Time**: an invented period in March 2031 (capture day Tuesday 11 March 2031, weeks, 28 days and a year of
    weigh-ins ending on it), time zone `Indian/Mauritius` (UTC+4, no DST), random times of day.
  - **Person and ids**: an invented adult (`Alex Example`, profile id `10000001`, watch id `3000000001`) with
    plausible values drawn per day (steps, resting HR, sleep window and stages, stress, Body Battery, HRV,
    SpO2, weight); fake activity ids and UUIDs. Files that describe the same day or activity agree.
  - **Activities**: 40 activities over five weeks with an invented sport mix; the five with summary/details
    files are among them.
  - **GPS**: smooth made-up loops around "Lagoon Bay" (33.05° S, 68.25° E, open sea far from any coast), as
    long as the activity's distance.
  - Fields without a specific rule get a random value in a plausible range (or of the same order of magnitude);
    `sleep_coach_day.json` is a hand-written edge-case fixture whose dates the script moves into the period.
  - Trimmed test copies keep their own (shorter) shape and are regenerated by the same script; run
    `python3 tools/generate_fixtures.py` and update the assertions it prints values for.

  Add a fixture + test when you add a model or field. A new endpoint shape may be taken from a response of
  your own account, but only its structure: replace every value with the generator (add the file to it),
  never commit captured values, ids, timestamps or positions.
- `DateRangeTest` (aligned buckets, ISO week, month, clipping), `TokenParserTest`, `CachePolicyTest` (staleness policy),
  `RequestRangesTest` (buckets + live tail), `FreshnessLabelTest`.
- ViewModels take the `GarminRepository` interface and the other `data.repository` interfaces, so they can be
  tested with fakes (`testing/FakeGarminRepository`, `FakeActivityExtras`, `FakeShareExporter`, `FakeSession`)
  and a `FakeClock`. Rules and builders for the setup: `patterns.md` "Tests".
- A few Robolectric tests render Compose (compact navigation, CJK text) and, only on request, the RTL
  previews (`-PrtlPreviews`) and the QA screenshots (`-PqaScreenshots`; `docs/code-quality-tooling.md`).
- No instrumented tests yet (no emulator in CI).

## 7. Build and release

- `.github/workflows/ci.yml` (pull requests and `main`): Spotless, detekt, Android Lint (`lintRelease`, with
  baselines), unit tests (with Kover on `main`), `assembleDebug`, the privacy allowlist (hosts, runtime dependency groups,
  merged manifest permissions and components, tracking SDKs), plus actionlint, yamllint, and markdownlint. JDK 21, Gradle 9.6.1 via
  `gradle/actions/setup-gradle`, which also restores the local Gradle build cache saved on `main` (what one run on
  `main` built; the unit tests are never taken from it and always run). The Gradle
  checks run as parallel jobs, "Android lint", "Android build" and the parts of "Android tests", behind the required
  "Android" check, which passes only when all of them succeed and every test class ran in exactly one part.
- Build channels (`docs/adr/0012-build-channels.md`, `docs/glossary.md`):
  - `dev-build-command.yml` → `dev-build.yml` → `dev-build-sign.yml`: on a `/build` PR comment from a repository
    admin, a "Saltboard Dev" APK (`-PprBuild=true`: applicationId suffix `.dev`, `BuildConfig.DEV_BUILD`,
    no update checks, unsigned): `assembleRelease` (not debuggable) by default, `assembleDebug` (debuggable)
    with `/build debug`. A trusted job signs it with the dev key (environment `dev`) and links it, kept as a
    90-day artifact, in a sticky PR comment.
  - `nightly.yml` (23:00 UTC if `main` changed, or on demand) and `canary.yml` (every push to `main`):
    `assembleRelease` (R8 code and resource shrinking, keep rules in `app/proguard-rules.pro`; a check that
    `GarminApi` and the app's serializers survive), signed and verified by `.github/actions/signed-apk`. Nightly:
    pre-release `nightly/<next>-nightly.<YYYYMMDD>` (kept) and the moving `nightly-latest`
    (`Saltboard-nightly.apk`). Canary: the one moving pre-release `canary` (`Saltboard-canary.apk`).
- `release.yml`: release-please (version in `version.txt`, `CHANGELOG.md`); a merged release PR tags `vX.Y.Z[-beta.N]`
  and the signed APK is attached to the release.
- `versionName` from CI: the release (`0.1.0-beta.1`) or `tools/next-version.sh --build` (nightly
  `0.1.0-beta.1.nightly.<YYYYMMDD>[.N]`, canary `….canary.<run>`, dev `….dev.pr<N>.<k>`; local builds
  `<version.txt>.dev.local`); the channel badge reads it (`core/platform/BuildChannel.kt`); `versionCode` = number of commits on
  `main` (`VERSION_CODE`), so later builds always install over earlier ones. Only the jobs that build an APK to
  install set these variables and `GIT_SHA`, the commit in Settings → About; other builds have version code 1 and the
  commit "local", so the build cache can reuse what they compile. A build with the release key fails without them.
- Signing: the private release key from Actions secrets (`docs/release-signing.md`); no keystore is
  committed. Without the secrets the release APK is unsigned; debug builds use the default debug key.
- Generated Kotlin (art and tables written by `tools/` and `design/`) lives in `app/src/generated/kotlin`, in the
  same packages as the code that uses it; `app/build.gradle.kts` adds the folder to every variant. Spotless and
  detekt leave the folder out and Kover leaves its classes out, so a new generated file needs no exclude. Run
  the generator instead of editing the file. `GarminProductCodes.kt` is generated into `build/` at build time
  (`-PfitProductNames=true`, ADR 0003) and never committed.
- Build logic: `build-logic/` is an included build (`settings.gradle.kts`) with the task classes and plugins
  that would otherwise sit inline in the build scripts: the plugin `saltboard.garmin-product-codes` (the
  `fitSdk` configuration and the task `generateGarminProductCodes`) and `generatedKotlinClasses` (Kover's
  exclude for the generated folder).
- Local builds (Android Studio) work the same way; there is no `gradlew` (use Android Studio's Gradle or a local
  Gradle 9.6.1).

## 8. Conventions

- Android Kotlin style guide, enforced by ktlint (`android_studio` style) through Spotless in CI: 4-space
  indent, 100 columns, trailing commas (`.editorconfig`, `docs/code-quality-tooling.md`). Run
  `gradle spotlessApply` before pushing.
- Everything in English (code, comments, commits, the source UI strings); translations in `values-<lang>/`.
- Never log the API key or the token; never put them in exceptions or `toString()`.
- One screen (`XScreen`, with its stateless `XScreenContent` where it has one, §5) + one ViewModel per
  feature package; sub-composables in the same file until a file passes ~400 lines, then split by section or
  card (`TodaySleepCard.kt`, `ScopeBar.kt`, `HistoryFrame.kt`, …); ~600 lines is the upper limit;
  a declaration used by another file of the package becomes `internal`. Generated files
  (`app/src/generated/`) are exempt.
- Prefer computing display values in the ViewModel (pure functions, testable) over logic in composables.

## 9. Feature notes

- **Shared UI** (`core/ui/components/Components.kt`): `SaltboardCard` (`surfaceContainerLow`), `SkeletonCards`,
  `ListSkeleton`, `SaltboardStateView` (icon + text + button), `HrvStatus`, `ChangeIndicator`,
  `numberWithUnit`/`durationText` (unit sized relative to the number) and `AutoSizeNumber` (hero numbers never clip).
  Units live in one `unit_*` string set.
- **Errors:** `GarminException.Unexpected` wraps everything that is not a Garmin error (Keystore, disk);
  `fullScreenMessageRes()` never promises saved data when there is none. Sign-out wipes the local data first, in a
  `NonCancellable` block, so it cannot stop halfway.
- **Requests:** range calls use epoch-aligned 28-day buckets (stable cache keys); Today debounces swipes (300 ms);
  parallel 401s cause one token exchange; decoding and aggregation run on the compute dispatcher; Activities paging
  bypasses the cache after a refresh. With a type filter one load asks for up to 10 pages of 20 until a page's worth
  of rows matches; each page's matches show as it arrives, with the loading row below them, a new filter cancels the
  rest, and a failure or 429 keeps the pages loaded so far, so the next load continues after them.
- **Coroutines:** a block that suspends is wrapped in `suspendRunCatching`, never `runCatching` (which also catches
  the cancellation, so a closed screen's load would carry on); clean-up in `finally` that suspends runs in
  `withContext(NonCancellable)`, because a cancelled coroutine cannot enter `withContext` otherwise. Every class that
  switches threads takes a `CoroutineDispatcher`; `AppContainer.dispatchers` (`AppDispatchers`: `io`, `compute`) passes
  the real ones, tests pass a test dispatcher.
- **Today** (`feature/today`): `TodayViewModel` launches each part of the day (`TodayRequests` over `DayCalls`,
  with the two requests of the 28-day context for baselines, weekly intensity minutes and insights) on its own and merges each arrival
  into one `TodayParts` per day in memory (a failure keeps the cached value; a cache peek only fills gaps); a
  conflated builder turns them into `Section`s (Loading → the card's own skeleton / Hidden / Failed → inline Retry /
  Shown) with `TodayModelBuilder` (pure) on the compute dispatcher. A card loads until every part it reads has
  settled; the hint card, and the sleep slot until then, wait for summary, sleep, context and activities. On a day
  without watch data the hero waits for those parts too, so its calories caption never changes after it appears. A card
  that failed with nothing cached is retried by the next automatic refresh. `TodayInsights` applies `docs/health.md` §4.
  The VO2max of the day is one of the parts, for the row of a new estimate alone: nothing waits for it, and its failure is
  not reported (`TodayParts.SILENT`). The order of the cards and the hidden ones are a setting (`TodayArrangement`, a flow of
  `AppPreferences`): no request goes out before it is read, and only the parts of shown cards are asked for, waited for and count for
  the age of the data (`TodayParts.wanted`). A card that is shown again takes what is saved at once and asks for the rest when Today
  is seen again.
- **Arrange Today** (`feature/arrange`): one list over the same setting, each change stored at once. `RowDrag` holds the order while
  a finger has a row, drawn where the finger is; the list does not follow its first row when that moves (`requestScrollToItem`).
- **Me** (`feature/me`): `MeViewModel` launches each request of `MeRequests` (over `MeLoader`, `DayCalls` and `Vo2Blocks`)
  on its own and merges each arrival into one `MeParts`; `MeModelBuilder` (pure) builds the cards on the compute
  dispatcher. The cache answers first, a failure keeps the value, and a part that failed is asked again by the next
  automatic refresh. The weight has a job of its own, which exists only while "Show weight" is on. The older years of
  VO2max are read from the cache alone, newest block first up to the first that is missing. The activity index is only
  read (`MePast`), never synced; `pastSports` adds the cached lists of the days since it was read. `AllMetricsViewModel` peeks the same requests in the cache and asks Garmin nothing.
  What each opening costs: §10.1.
- **Activity detail** (`feature/activitydetail`): `ActivityDetailViewModel` loads the summary, the details and the FIT
  file each on its own. `buildActivityDetailUi` (pure) makes the whole model, with the numbers, the chips, the charts and the
  tables of every lap or wave, on the compute dispatcher before it is published, so choosing a lap only picks a part of
  it. For a pool swim and a water sport the parsed FIT file on the phone is read before the first draw, as the unit of
  the pool and the waves decide what the strong card says. The page (`core/ui/session/SessionPage`) is shared with the
  joined view.
- **Share** (`feature/share`): `ShareViewModel` loads the opened activity and, each on its own, the sessions it is joined
  with (`loadSession`: summary, details, FIT file; `ActivityRunsStore` locks per activity, so a slow download holds up
  only its own part) and rebuilds the image on each arrival (`buildShareContent`, `joinedShareContent`, both pure over
  `core.metric.SessionNumbers`). Rules: `docs/ux-activity-extras.md` 3.5.
- **Joined sessions** (`docs/ux-activity-extras.md` 3.6, ADR 0018): `OutingRepository.outings` is one flow. The list,
  Today, the activity detail, the joined view (`feature/joined`) and Share all follow it, so an edit on one screen shows
  on every other. `core.metric.sessionRows` turns loaded activities into rows (single, joined, offer) on the compute
  dispatcher, after paging, filters and totals, which only ever see Garmin's activities: a join changes no count.
  `SessionGroup` loads the parts for the joined view and for Share, each on its own; `SessionEdits` makes the edits and
  leaves a notice in the repository, which the screen that comes next shows with "Undo". The sessions an activity can be
  joined with come from what is on the phone (`cachedActivitiesOn`: the day's list, else the pages of the activity
  index), so people who join nothing cause no request; only an opened joined view and Share ask for the day's list, by
  the usual cache rules.
- **Language** (ADR 0014, `docs/ux-i18n.md` §1.1, §3.1): the platform per-app language is the only store of the
  choice. `AppContainer.appLanguage` (`core/ui/AppLanguage`, `PlatformAppLanguage`) reads and sets it through
  `LocaleManager` on Android 13+ and reads the system locales (`LocaleManager.systemLocales`, `Resources.getSystem()`
  on 31–32), which give the formatting region and the default units' region. `MainActivity` loads both into
  `AppLocale` and `FormatSymbols` on every start; a new choice recreates the activity. Sign-out resets it through a
  `LocalDataWiper` that `SessionManager` runs after the key is removed (`afterKeyRemoved`), so the recreated screen
  is Login; "Reset to defaults" resets it as its last step. Tests use `FakeAppLanguage`.
- **Theme** (ADR 0025): `AppPreferences.theme` is the one stored choice. `SaltboardApplication` collects it and hands it to
  `UiModeManager.setApplicationNightMode` (`core/ui/AppNightMode`), at the start and after each change; the ViewModel and a
  reset only write the key. The system then changes the app's configuration and creates the activity again, and everything
  dark follows the configuration. `AppNightModeTest` fails when a second place calls the system.
- **Trends** (`feature/trends`): one route and one `TrendsViewModel` for both lengths (ADR 0020): its state holds the shown
  `TrendsPeriod` and range, and its memory the pages of weeks and months side by side, so `showLength` is a move to
  another range like a swipe (`TrendsPeriod.counterpart` says to which). The length the tab opens with comes from
  `AppPreferences.trendsLength` through `SaltboardApp`. The ViewModel launches each part of the page (`TrendsRequests` over
  `PeriodCalls`: the period's own five parts, the comparison period's four and the 28-day baseline: ten requests) on its own
  and merges each arrival into one `TrendsParts` per period in memory, by the same rules as Today (a failure keeps the
  cached value; a cache peek only fills gaps; a part that failed with nothing cached is retried by the next automatic
  refresh). A conflated builder runs `TrendsAggregator`/`TrendMath` (pure, per `docs/health.md`) on the compute
  dispatcher: a pending part counts as no data and is listed in `TrendsSummary.pending`, so a card whose own parts are
  pending shows its own skeleton; the comparison sentence of the steps and the words about the usual keep their place unseen
  while they wait (`changePending`, `usualPending`, only where a value is known). Every average reads only completed days
  (`PeriodDays.headline`), as do the comparisons (`PeriodComparison` over `core.stats.comparableDays`, `docs/health.md` §2);
  the comparison card is built once all parts it reads have settled (`changesPending`). The hint card, the empty frames and
  the "partial data" note wait for the parts that decide emptiness: the period's own and the baseline (`hintReady`). The cards
  are the items of a lazy list (`TrendsCard`, `docs/ux-trends.md`), so only those in view are composed, and what is derived
  from the summary is remembered. Each skeleton is its card with usual values, unseen and unread, so it has the size of the
  loaded card (`TrendsUsual`, `TrendsSkeletonRenderTest`); a page of which nothing has arrived is built from
  `TrendsAggregator.loading` (every part pending), so it shows the same per-card skeletons. A part that failed with nothing
  cached is unknown, not empty (`FailedParts`): its cards show their own failure with Retry (`TrendsCardOf`, `FailedCard`) and
  nothing compares with a failed comparison part; under an offline / failed / rate-limited hint card the failed cards are left
  out (docs/ux-empty-states.md §5).
- **Charts:** Compose Canvas only (`core/ui/chart/`): line (area fill, gaps, band, reference lines), column (highlight,
  dashed goal), range bars, stacked bar, diverging bars; ≤ 3 gridlines, right Y axis with clean ticks, tap/drag marker
  with tooltip and haptics; frames measured from the label sizes.
- **Map** (`core/ui/map/TrackMap.kt`, driven by `TrackMapController.kt`): MapLibre in TextureView mode (clippable), OpenFreeMap styles, cased line, start
  dot vs checkered finish, fit to bounds (max zoom 17), a lifecycle observer that pauses and destroys the MapView, a
  plain-background fallback when the basemap fails. Its pure parts (`core/ui/map/TrackGeometry.kt`, JVM-tested):
  `TrackGeometry` drops invalid and (0,0) points, `cameraBounds` picks the track or the selected run,
  `trackSelection` tells a selected run or lap with GPS points from one without any, and `lapMapLook`
  (`LapMapLook.kt`) says what a map with laps draws for it (the track plain or dimmed, the lap, the ends), `runMapLook`
  beside it what a map with waves draws (the way between them, the waves, which one is accented, the numbers, the ends),
  `spreadNumbers` sets the numbers of joined sessions at the same spot apart (`TrackMapParts.kt` draws them; the
  line style of each part is `PartLines` in `core/ui/theme`),
  `fitInset` keeps the camera above the credit and its padding from eating a small map, `fallbackStyleJson` builds the fallback style.
  `CreditedMap` (`MapCredit.kt`) measures the credit before it composes the map of either engine and gives the map that
  inset, so the first fit already has the room.
  Every MapLibre use starts with `MapLibreSetup.ensure`, which routes MapLibre's HTTP through
  `HttpClients.map`: only `tiles.openfreemap.org` (style, sprites, glyphs, relief and vector tiles all come from
  it), no redirects, the app's User-Agent instead of MapLibre's, and MapLibre's HTTP log (tile URLs) off.
  **Map engine** (`core/ui/map/MapEngine.kt`): `AppContainer.mapEngine`, provided to the UI as `LocalMapEngine`
  by `SaltboardRoot`, decides what draws a map. `MapLibre` on a phone; `StandIn` in the QA renders (`QaContainer`)
  and wherever the root is not drawn (Robolectric tests, previews: the local's default), because MapLibre's native
  library does not load on the JVM. With `StandIn`, `TrackMap` draws `TrackMapStandIn` in the same space: a
  tonal surface (the map's fallback colour) with the track as a cased line and the start dot, projected with Web
  Mercator inside the same inset (`standInPoints`, pure), with the `lapMapLook` or `runMapLook` of the
  selection, the map's number markers and its camera, no network, and no basemap unless a test provides a drawn one
  (`LocalStandInBasemap`: the README's invented town). The QA renders also provide their own words for the credit
  (`LocalStandInCredit`), as their maps hold no map data; the app provides neither, and the real map ignores both; on the full-screen map two
  fingers turn it, so the compass can be tested. `MapTurn` carries the bearing from whichever map is drawn to the compass, and its tap back. The Share map card gets
  a plain image of the snapshot's size and camera (`standInMapImage`), and sign-out, "Clear saved data" and "Reset to defaults" skip the tile cache wipe.
  MapLibre is used only in the files `ArchitectureRulesTest` lists, each behind this switch.
- **FIT files** (`data/fit/`): `FitParser` is a minimal FIT reader (header, definitions, compressed timestamps,
  developer fields skipped; no FIT SDK dependency at runtime). `ActivityRunsStore`, the app's
  `ActivityExtrasRepository`, downloads an activity's original file once, parses it into the `data.model` types
  (`ActivityRuns` and its parts) and caches the result as JSON (cleared on sign-out); the cache format has a
  `FORMAT_VERSION`. A file of version 8, which lacks the pool's unit, is complete for any activity but a pool swim; a
  pool swim shows it until its new download is in, and keeps it when that fails. Activity detail and Share take the interface, and their tests a fake.
  The download and its unzipped `.fit` entry are read within `FitLimits` (32 MiB of FIT content, 16 zip entries,
  no entry name that leaves its folder); a file over a limit is shown as unreadable.
  One parse yields:
  - **Runs** (`FitRuns`), which the app calls waves for a water sport: Garmin's wakesurf "runs" are FIT `split` messages (`split_type` surf_active 11, also
    windsurf_active 23, ski_run_split 30) plus a `split_summary`; the Personal API JSON lacks them.
  - **Laps and streams** (`FitLaps`, `FitStreams`): timer pauses from `event`, 1 s speed spikes removed by a
    Hampel filter, resampled to ≤ 500 points and smoothed (`docs/ux-activity-extras.md` §2, §5).
  - **HR zones** (`FitHrZones`): `time_in_zone`, else `hr_zone`, else Garmin's default %-of-max zones.
  - **Recording device** (`FitDevice`): `file_id` manufacturer/product, else the creator `device_info`, named by
    `GarminProducts` for the "Data from Garmin fenix 8" attribution (`docs/adr/0003-fit-product-names-at-build-time.md`).
- **Fixtures:** parsers are tested on synthetic Personal API responses (`fixtures/personal-api/`) and synthetic FIT
  files made by `fixtures/fit/make_synthetic_fit.py` (never a real activity).

## 10. Prefetch and data loading (spec)

Built in `data/prefetch/` (`PrefetchPlanner`, `Prefetcher`, `AndroidPrefetchConditions`) and the executor's prefetch
mode (`PrefetchRequest`: no 429 retry, no sync-status change) with its foreground in-flight counter.
This section is platform-neutral. Why: `docs/adr/0016-prefetch-metric-detail-neighbours.md`.

Goal: opening the app loads what the user is about to look at before they swipe: swiping to the next day, or opening
Trends, shows data at once. Today warms the neighbouring days, the current and previous week and the current and
previous month; Trends prefetches the neighbours of the shown period and the period of its other length; Me the usual
years of VO2max behind its chart; a metric detail its one request of the neighbouring
days. Today, Trends, Me and the metric details report focus after their load and clear it when hidden; focus counts
only from a visible screen. There is **no request budget** (a 429 is the throttle); on metered networks only the
previous period; a 404 part completes its item. The scope is a configuration
in code (`PrefetchRules`, §10.1).

**Coding and review rule ("Feels instant", `AGENTS.md`)**: every card shows its cached data or its own placeholder
immediately and refreshes in the background without blanking (§3 "Per-card loading"); every screen prefetches what
the user is likely to open next (neighbouring periods, the next tab's data, details of visible list items when
cheap) by adding its neighbours to `PrefetchRules`, or the PR says why there are none; skeletons keep the real
layout (no jumps); no network on the main thread and no request the cache or an in-flight request already covers;
the prefetch/caching policy has a unit test. The `pr-review` skill checks this
("Performance & caching").

### 10.1 What is prefetched

| Focus (what the user looks at) | Prefetch, in this order | Requests per item (cache misses only) |
|---|---|---|
| Day `D` (Today pager) | `D−1`, `D+1`, `D−2`, `D+2`, `D−3`, `D+3` — nearest first, the past before the future at equal distance, **never after today** | the parts of `DayCalls` that the shown cards of Today read (`PrefetchFocus.Day.calls`), at most all: summary, sleep, HRV, HR, Body Battery, activities, VO2max (≤ 7), plus the 28-day context (daily + sleep summaries, shared buckets, usually cached) |
| Day `D`, after the days: **warm-up** | the current ISO week, the previous week, the current month, the previous month (each with its comparison period), so Trends opens from the cache in both lengths and one swipe back is ready | per period: the `PeriodCalls` parts of the period and its previous period + the 28-day baseline; most 28-day buckets are shared, so a few requests each, and settled periods only once |
| Week `W` / Month `M` (Trends) | `W−1` (+ its comparison `W−2`), then `W+1` (if it has started), then the month a tap on "Month" opens (+ its comparison month); months alike, with their week last. Which one that is: `docs/ux-period-navigation.md` §7 | as for the warm-up; a month spans 2 buckets per endpoint |
| Day `D` of a metric detail (`MetricDay`) | `D−1`, `D+1` — the past first, **never after today**; no warm-up | one: the request the page needs beyond its history (`MetricDetailViewModel.dayCall`): the Day card's (HR, HRV, Body Battery, the summary for stress, sleep) or the fitness age of the day; none for metrics drawn from their history alone. The history chunks are loaded by the screen and shared by the neighbouring days; their missing chunks are read from the cache only |
| Me, once a VO2max estimate is known (`Vo2Years`) | the 28-day blocks of VO2max between those Me has read and the start of the usual three years, newest first, a year (13 blocks) per item. Me asks for the next year when one is done, and stops once a year without an estimate lies before the first one; the chart grows once, when all are there | one per block, **once**: 13 for an account of a few months, 26 for one of about a year, about 33 for more; settled blocks are final. Never on a metered network |
| Me, after the VO2max years (`MeHistory`), one part after the other, each only when it is not on the phone | 1. the 90 days and nights before Today's context (`ScreenRequests.comparedBefore`); 2. the daily summaries of the own months (`SummaryPages`); 3. the fitness ages of half a year, one every four weeks (`FitnessMath.comparedSampleDates`, Sundays that the detail reads as well), only for a person who has one | 1. up to 4 per endpoint, 28-day blocks shared with Trends and the details; 2. at most 4, one per page; 3. 6 or 7, one per day asked for. All **once**; settled days are final. Never on a metered network |
| Activity list/detail | nothing (FIT files and activity details are large and opened rarely) | — |

The 28-day context ranges Today needs are already shared, epoch-aligned buckets (§3), so day prefetch only
fetches the per-day endpoints. An item prefetches **everything its page is built from** (the ranges are defined once, in
`DayCalls`, `PeriodCalls` and `ScreenRequests`, for the screens and prefetch), so the page can be built from the cache alone.

**Me is not warmed up** from Today: it loads when it is opened. What it asks Garmin for, beyond the cache:

| Me | Opened after Today | The first time ever | A pull |
|---|---|---|---|
| Daily summaries and nights of 28 days (Today's context) | 0 | 0 after Today, else 2 to 4 | 2 (yesterday and today) |
| HRV of the same days | 0 once the last night has a status | 1 or 2 | 0, or 1 without a status of the last night |
| VO2max of 180 days | 0 or 1 (yesterday and today) | 7 or 8 blocks; without any estimate 7 more, once | 1 |
| Fitness age | 1 | 1, up to 8 when Garmin has none for the last days | 1 |
| Weigh-in, only with "Show weight" | 1 | 1 or 2, and up to 6 search blocks when the last one is old | 1 |

So an ordinary opening costs 2 or 3 requests. The list of all metrics costs none.

The cards further down need more of the past. Each reads its own when it comes into view (`MeViewModel.onNear`), on any
network, and on Wi-Fi prefetch has mostly read it before:

| Card | The first time | Later | A pull |
|---|---|---|---|
| "Over the last months" and "Below the reference" | 6 to 8: the 90 days before, days and nights | 0; every 28 days one new block per endpoint, which Today's context reads anyway | 0 |
| The fitness age in it | 0: from the phone only. 6 or 7 by prefetch on Wi-Fi, or by the detail; without them the row is absent | 1 every four weeks, by prefetch | 0 |
| The own months | 1 to 4 pages of 365 days, newest first, no further than a page without a worn day (prefetch reads all four); none for an account that started in the last four months | 0; **one or two after each month** (the newest page ends with the last completed month) | 0 |

`SummaryPages` aligns the pages to fixed days, so a settled page keeps its key and is never read again; the cuts of the newest
page at earlier months are pruned once the new one is stored (`SummaryPages.leftoverKeys`, §3 "Cache pruning"). A page is about 1 MB, so it stays on disk and out of the
memory cache (`MemoryResponseCache.MAX_ENTRY_CHARS`), and is parsed once per opening of the app, when its card comes near.
The running distance costs nothing: it comes from the activity index, once Activities has read it after the month's end
(`ActivityIndex.covers`). A 429 for one of these requests is the failure of its own card.

The years are read behind Me and not only when the detail is opened, because its card is made of them: the change of the
typical value per year and a line per year need at least two calendar years, and half a year shows neither. They are the
same blocks and cache keys that the VO2max detail reads by itself on its range All, so a person who opens it pays for
them once. For comparison, the first warm-up behind Today is 54 requests for the days alone (§10.2 rule 6). They follow
the same rules: one at a time after the screen's own requests, ended by a 429, by leaving Me or by the app going to the
background, and continued from the first missing block at the next opening.

**The rules are a configuration in code, not a setting**: `PrefetchRules` (`data/prefetch/`) holds every
knob, and `PrefetchRules.App` is what the app runs with. To change the scope, change the
defaults there and this table, together:

| Knob | Default | Meaning |
|---|---|---|
| `dayRadius` / `meteredDayRadius` | 3 / 1 | days on each side of the shown day (on a metered network) |
| `metricDayRadius` / `meteredMetricDayRadius` | 1 / 1 | days on each side of a metric detail's day whose one request is prefetched |
| `warmPeriods` / `warmPreviousPeriods` | `{Week, Month}` / 1 | periods warmed after Today's days (weeks first): the current one and this many before it |
| `meteredWarmPeriods` / `meteredWarmPreviousPeriods` | `{Week, Month}` / 0 | the same on a metered network: the current week and month only |
| `periodNeighbours` / `meteredPeriodNeighbours` | `{Week, Month}` / `{Week, Month}` | lengths of Trends that prefetch their previous/next period (on metered: the previous one only) |
| `otherLength` / `meteredOtherLength` | yes / no | whether Trends prefetches the period of its other length, after the neighbours. For the current week and month it is a cache hit: they are warmed on every network |
| `vo2Years` / `meteredVo2Years` | yes / no | whether the usual years of VO2max are read behind Me, one after the other |
| `meHistory` / `meteredMeHistory` | yes / no | whether the past that the lower cards of Me need is read behind it, after the VO2max years |
| `quietMillis` | 500 ms | quiet period before prefetch starts (rule 2) |
| `historyYears` | 3 | no day older than this is prefetched |

Why no budget: the key is the user's own Personal API key, no rate limits are known,
and settled data is cached for good, so the warm-up costs its requests once (later sessions mostly hit the
cache). Garmin's HTTP 429 is the signal: any 429 stops all prefetch until the shared cooldown ends (rule 5).
Prefetch stays strictly sequential (one request at a time), behind foreground requests and after a quiet period.
Metered networks get a smaller scope by default (days ±1, the current week and month, the previous period on
Trends), because mobile data costs the user money.

### 10.2 Rules

1. **Cache first, immutable days forever.** Before an item is queued, its cache keys are checked with
   `CachePolicy`; a fresh or final (settled, §3: final from noon of the next day) entry is skipped. A settled day
   is fetched at most once in the app's lifetime, so prefetching it is a one-time cost. Prefetch never passes
   `refresh = true` and never re-validates a final day.
2. **Low priority, one at a time.** One app-scoped `Prefetcher` with a single worker coroutine
   (`Dispatchers.IO.limitedParallelism(1)`): at most **one prefetch request in flight**. It starts only after
   the focused screen's own load finished (foreground idle) plus a 500 ms quiet period, and it pauses while any
   foreground request is running (the executor keeps a foreground in-flight counter). The quiet period runs once
   after a focus change or foreground traffic, not before every part. **Quiet reads** count as foreground:
   a quiet read (`GarminRepository.quietly`, marked by `QuietRequest`) is a screen's own background search that
   fills one line, such as the VO2max detail's last change (`ux-fitness-metrics.md` §3) or the older weigh-in
   of the Weight detail hero and Me's weight row (`ux-metric-detail.md` "Weight", `ux-me.md` §2), the
   days just before the range that the Weight detail's average line counts (at most 13 days and one request: the
   aligned bucket that the block before uses as well, so neither asks for it twice), or
   the earlier years the user asks for there with "Show earlier" (`ux-fitness-metrics.md` §3). It
   reads the cache first like any request; a request
   that goes to Garmin is counted in the foreground counter, so prefetch yields to it, and it shares prefetch's
   429 and visibility rules (rules 5 and 8).
3. **Cancellable; fast scrolling is the limit.** A swiped-to page loads only after it has stayed for
   `PrefetchFocusSink.SETTLE_MILLIS` (300 ms), so swiping quickly through days, weeks or months loads none of the pages passed
   over: only the page the user stops on, and only then does the focus move there (its neighbours and, on
   Today, the warm-up). Navigation starts by dropping the queue at once (`PrefetchFocusSink.pause()`). Screens
   report focus changes (`PrefetchFocusReporter.report(PrefetchFocus.Day(date))`) after the settled page's own
   load. A new focus **drops
   the queue** and plans again; items still wanted keep their place.
   The single in-flight request is allowed to finish (its response is cached; cancelling it saves Garmin
   nothing), the rest of that item's parts are dropped. Leaving the screen or the app (ON_STOP) clears the
   focus that screen reported (never another screen's), and only a **visible** screen reports focus: a load
   that finishes after the user left the tab must not take the focus of the screen now shown.
4. **Deduplicated.** Prefetch goes through the normal `GarminApiExecutor`, so its per-key lock joins a running
   foreground request for the same key instead of sending a second one, and a foreground request for a key that
   prefetch is fetching waits for that response. Queue items are unique by cache key.
5. **Respects 429.** Prefetch requests and quiet reads never retry: a 429, or a shared cooldown that is already
   running, fails them at once (a 429 starts the cooldown), and a quiet read's search stops there. Any HTTP 429
   (foreground, quiet or prefetch) or an active shared cooldown stops all prefetch until the cooldown ends; the
   queue is dropped and nothing restarts by itself: the next focus after the cooldown plans again. With no
   request budget (rule 6) this is the only throttle. Network errors drop the item, no retry.
   401 goes through the normal re-exchange once; `requiresLogin` stops prefetch. A 404 (Garmin has nothing for
   that part, e.g. no fitness age for a date) is a final answer: the item goes on and is reported done.
6. **No request budget.** The app runs without a request cap (§10.1: a 429 is the throttle). A first warm-up with
   nothing cached: ±3 days are 6 × 9 = 54 requests; each period a few, more for a month; later sessions mostly hit
   the cache, which costs nothing.
7. **Battery and network.** Re-checked before every request:
   - off when offline, in **Battery Saver** (`PowerManager.isPowerSaveMode`), with **Data Saver** on
     (`ConnectivityManager.restrictBackgroundStatus == ENABLED`), battery ≤ 15 % and not charging, or thermal
     status ≥ `THERMAL_STATUS_SEVERE`;
   - on a **metered** network (neither `NET_CAPABILITY_NOT_METERED` nor `NET_CAPABILITY_TEMPORARILY_NOT_METERED`):
     days ±1 (`meteredDayRadius`), the current week and month (`meteredWarmPeriods`, no previous ones), and on
     Trends only the previous period (`meteredPeriodNeighbours`; a closed period is settled: a one-time
     cost, cached for good);
   - only while a screen is visible: no prefetch from the background (the hourly `FreshDataWorker` stays the only
     background traffic).
8. **Invisible.** Prefetch never shows spinners, errors or "Updated" labels and never changes `syncStatus`;
   a failed prefetch is silent. Quiet reads never change `syncStatus` either; their screen decides what a
   failure shows (the VO2max hero and Weight's average line keep what they have; Me's weight row shows its inline
   Retry card; the Weight hero says "Couldn't load weigh-ins" with Retry). Prefetch reuses the same parsing,
   so the pager shows the cached snapshot immediately.
9. **Shown without a skeleton.** After a page loads, and when prefetch reports an item done
   (`PrefetchFocusSink.completed`), the screen builds the neighbouring pages from the cache alone
   (`GarminRepository.cachedOnly`: stale entries included, never the network, null on a miss). Each part is read
   from the cache on its own, so the peek shows every cached part, and only a part missing from the cache
   shows its own placeholder (§3 "Per-card loading"); a fitness age Garmin has none for (404) is cached as no
   data (§3 "No data"), so it never holds a card back. The pager draws the pages during the swipe and the
   swiped-to page starts with that content, not Loading; a page not in memory reads the cache before the
   300 ms debounce. Stale cached data is shown at once and refreshed behind the wavy bar; fresh data shows no
   indicator.
10. **Privacy.** Prefetch fetches only the user's own data from the Garmin host; nothing new leaves the device.

### 10.3 Shape (Android)

- `data/prefetch/PrefetchRules` — the scope as data (§10.1); `PrefetchRules.App` is the app's.
- `data/prefetch/PrefetchPlanner` — **pure**: `plan(focus, today, metered, rules): List<PrefetchItem>` (order,
  radius, future clipping, metered reduction, warming, neighbours as configured). Unit-tested
  (`PrefetchPlannerTest`, with the app's rules and custom ones).
- `data/prefetch/PrefetchConditions` — reads power/network/thermal state (Android APIs behind an interface, so the
  planner and queue are testable with a fake).
- `data/prefetch/Prefetcher` — app-scoped queue in `AppContainer`: focus handling, cooldown checks,
  foreground-idle gate; calls `GarminRepository` per-part functions (one `DayCalls` or `PeriodCalls` call per part, so items can stop
  between parts). Tested with a fake repository and virtual time (`PrefetcherTest`: order, cancellation on
  focus change, dedupe, 429 stop; the ViewModel
  tests run the real `Prefetcher` over the fake repository).
- `data/repository/PrefetchFocus` — the public side features use: `PrefetchFocus`, `PrefetchItem`, `PeriodKind`
  and `PrefetchFocusSink` (focus, clear, pause, completed items, `SETTLE_MILLIS`), which `Prefetcher` implements;
  `PrefetchFocusReporter` holds a screen's visibility and last focus (only a visible screen reports, leaving
  clears only its own focus; `PrefetchFocusReporterTest`). Features never import `data.prefetch`.
- Callers: `TodayViewModel` (day focus), `TrendsViewModel` (week/month focus), `MetricDetailViewModel` (metric
  day focus: `PrefetchFocus.MetricDay`, items `PrefetchItem.DayPart`), `MeViewModel` (`PrefetchFocus.Vo2Years`, then `PrefetchFocus.MeHistory`), each with a `PrefetchFocusReporter` and a
  `core.ui.PageCache` of the pages it has built (bounded, newest last) for the pager's neighbours (Me has no pager). ViewModels
  only report focus; they never prefetch themselves.
