# Saltboard for Android — rules

Android-specific rules on top of the project rules in the repository root `AGENTS.md`. This folder is the
Gradle root (`settings.gradle.kts`, `gradle/`, `app/`, `docs/`). Paths in this file are relative to the
repository root, except `app/…` and `gradle/…`, which are inside this folder.

## Stack and structure

- Kotlin + Jetpack Compose, single module `:app`, package `io.github.saltboard`, manual DI (`AppContainer`),
  no Hilt/KSP/Room. Architecture, packages, data flow, cache policy and the prefetch spec:
  `android/docs/architecture.md`. Layering: `feature.*` → `core.*`, `data.repository`/`data.model`/
  `data.error` and the public types listed in §2, never `data.network` internals or another feature; `core.ui` touches no data package but
  `data.model` and `data.error`, and its packages are layers (`android/docs/patterns.md` "Shared UI").
- Versions only in `gradle/libs.versions.toml`. A new dependency needs a reason in the PR, a licence entry
  (`NOTICE` + `core/legal/OpenSourceNotices.kt`) and a security-audit pass (no tracking/analytics/ads).

## Kotlin style

- Follow the official **Android Kotlin style guide**: <https://developer.android.com/kotlin/style-guide>
  (4-space indent, 100-column limit, trailing commas, no wildcard imports, `lowerCamelCase` functions,
  `UpperCamelCase` composables, constants `SCREAMING_SNAKE_CASE`), enforced by Spotless + ktlint
  (`android_studio` code style, `.editorconfig`) in CI: `gradle spotlessCheck` must pass; fix with
  `gradle spotlessApply`, never by hand against the tool (`android/docs/code-quality-tooling.md`). The
  limit holds for comments, KDoc and string literals too: detekt reports those, and you wrap them by hand (1.1 there).
- A Kotlin compiler warning fails the build, except deprecations; a result ignored on purpose goes to `val _`
  (`android/docs/code-quality-tooling.md` 1.2).
- **KDoc** on every public and internal declaration that is not self-evident, per the guide's
  "Documentation" section: a summary fragment first, `[Symbol]` links, units and ranges for numbers, and
  *why* for non-obvious decisions. Composables document their parameters when they are not obvious.
- Pure logic (models, aggregation, formatting, policies) stays out of composables, in testable functions.
- Screens: `XScreen` wires the ViewModel and passes its state to a stateless `XScreenContent`; settings are
  read and written through the ViewModel or composition locals, and `LocalAppContainer` is read only in
  `di/SaltboardViewModel.kt` and `navigation/` (`ArchitectureRulesTest`; `android/docs/architecture.md` §5).
  A file past ~400 lines is split by section or card; ~600 lines is the upper limit (§8). Generated files
  (`app/src/generated/`) are exempt: they are regenerated, not edited.
- ViewModels load, refresh and fail per card, never awaiting all parts before the first state
  (`android/docs/architecture.md` §3 "Per-card loading").
- Time only through `core.time.AppClock` (`AppContainer.clock`, `LocalAppClock` in composables, `FakeClock` in
  tests): never `LocalDate.now()`, `System.currentTimeMillis()` or `ZoneId.systemDefault()` elsewhere.

## Material 3 Expressive

- Use M3 Expressive everywhere: M3E components, shapes (`MaterialShapes` via `saltboardShape`), motion
  (`MaterialTheme.motionScheme`) and emphasized typography — no plain M3 or custom look-alikes.
- Rounded corners come only from `MaterialTheme.shapes` or `SaltboardTheme.corners` (`SaltboardCorners`), so they follow
  the corner style (`android/docs/design.md` §2.3); `ArchitectureRulesTest` enforces it.
- Fully rounded elements (buttons, toggles, pills, bars with round ends) always have round ends; only rounded rectangles
  follow "Smooth corners". Buttons and toggles take their shapes from `ComponentShapes.kt`, a pill is
  `SaltboardCorners.Full` (`android/docs/design.md` §2.3; `ButtonShapeRulesTest`).
- Experimental M3E APIs are opted into **only** in `core/ui/components/SaltboardExpressive.kt` and, for the type scale,
  `core/ui/theme/TypeRoles.kt` (`ArchitectureRulesTest`); everything else calls the wrappers there. Design rules: `android/docs/design.md`; verified API names:
  `android/docs/design.md` §12.
- Cards in the new look: colour by topic from `SaltboardTheme.topics`, within the colour budget (one strong hero, at
  most three topic blocks in one viewport, a third of the cards neutral, heart never a red block), always with the
  topic's name and badge shape; built from `TopicBadge`, `CardHeader`, `MetricTileRow`/`MetricTile` and `StatusLine`,
  never a tile of your own; laid out by effective width (`CompactLayout.tileForm`), heights only as minimums
  (`android/docs/design.md` §1, §2.1, §4.1).
- Haptics: a tap that leads elsewhere clicks, a choice ticks, everything else is silent (`android/docs/design.md` §8).
  Open a page with `TapNavigator.open` and a link with `linkOut`, use `ChoiceChip`, `choosing`, `switching`, `opening` and
  `periodTap`; a card never plays its own. `HapticRulesTest` checks pages, links and feedback types.
- Colours from `MaterialTheme.colorScheme` / `SaltboardTheme.colors`, spacing from `SaltboardSpacing`, charts only through
  `core/ui/chart`, maps only through `core/ui/map`. Light and dark, dynamic colour on and off.
  The colour styles Calm and Vivid differ only in the bundle the theme picks (`LookColors`): never ask which one is on,
  add a token (`android/docs/design.md` §2.1).
- MapLibre is called only behind the map engine (`LocalMapEngine` / `AppContainer.mapEngine`): a screen draws
  `TrackMap`, never a `MapView`, snapshotter or `MapLibreSetup.ensure` of its own. The JVM renders and tests
  draw the stand-in, since MapLibre's native library does not load there; `ArchitectureRulesTest` lists the
  files allowed to use MapLibre (`docs/architecture.md` §9 "Map").
- The "Translucent bars" look, marked experimental, is on by default and changes only the tab bar and the fixed top and bottom bars;
  the standard M3E bars stay complete and tested as the other choice, and M3E is the reference design for everything
  except the bars (`docs/translucent-bars.md`). Visual state that draws a screen's content into shared chrome is keyed to its
  NavHost destination (`LocalTranslucentScope`), never kept across navigation (`docs/design.md` §11).

## Security on Android

- Secrets only through `SecretCipher`/`KeystoreCipher` (Android Keystore AES-256-GCM; StrongBox when
  available) and `CredentialStore`. `allowBackup="false"` and the data-extraction rules stay.
- Logging: only `SafeLoggingInterceptor` in debug builds (redacted path templates). No `Log` calls with
  data values in release code; no `printStackTrace`.
- The own profile picture (ADR 0022) is the only request without a fixed host: `PictureHttp` and `PictureAddress` stay
  inside `data/picture`, and an HTTP client is built only in the three files `OpenHostRulesTest` lists. The picture is
  drawn by `PersonPicture` and the Me tab's icon only, never in a shared image; its address is never logged, and
  `data/picture` keeps only a hash of it.
- The developer options' network log (#224) is memory only (`data.devlog.NetworkLog`): requests reach it only
  through `NetworkLogInterceptor` and cache decisions only through `GarminApiExecutor`; every entry and the
  copied text go through `LogMasking`. Never write it to disk, logcat, saved state or a navigation argument.
- Manifest: the launcher activity is the only component the app itself exports. WorkManager and
  ProfileInstaller add exported ones, each guarded by a system permission; `privacy/components.txt` lists all
  of them, every provider and the `<queries>`, and CI compares it with the merged manifest. Any new exported
  component, provider, deep link, permission, `PendingIntent` (must be `FLAG_IMMUTABLE`), WebView or
  `<queries>` entry needs a security review.

## Build and tests

- **CI builds**: `.github/workflows/ci.yml` (JDK 21, pinned Gradle, no wrapper jar) runs `spotlessCheck`,
  `detekt`, `lintRelease` ("Android lint" job) in parallel with `assembleDebug` and the privacy allowlist
  ("Android build" job) and the unit tests, split over several "Android tests" jobs (coverage on `main` only:
  `android/docs/code-quality-tooling.md` 2); the required "Android" check passes only when all of them succeed and every
  test class ran in exactly one part, so a test class is named `…Test`; `nightly.yml`, `canary.yml`
  and `release.yml` build the signed release APK; `dev-build.yml` builds a PR's dev APK on a `/build` comment
  (not debuggable; `/build debug` makes a debuggable one) (build channels: `docs/glossary.md`; commands for
  local runs: `CONTRIBUTING.md`).
  Do not commit a Gradle wrapper jar or `local.properties`.
- JVM unit tests in `app/src/test` (JUnit 4, kotlinx-coroutines-test, fake repository), set up with the rules and
  builders of `testing/` (`android/docs/patterns.md` "Tests", `TestSetupRulesTest`); fixtures are
  synthetic (`fixtures/`, copied into `app/src/test/resources/fixtures/`). Test classes run in up to four parallel
  processes (`app/build.gradle.kts`): no fixed ports or shared files, and a class that takes over half a minute
  holds up the whole run. A test that draws the whole app waits with `testing/Settle.kt` for what it expects to
  see, never with a `Thread.sleep` long enough to be safe. Every test takes the
  compose rule of `junit4.v2`, which queues coroutines and draws only on the test's thread
  (`SettleTest`, `TestSetupRulesTest`). Line coverage is measured by
  Kover (job summary of the CI runs on `main`); no gate yet
  (`android/docs/code-quality-tooling.md`).
- UI text only in `res/values/strings*.xml` (+ the same key in every shipped `values-<lang>/`, today
  `pl`, `ar`, `ru`, `de`, `es`, `fr`, `b+zh+Hans`, `b+zh+Hant`, `ja`, `pt`, `in`, `it`, `nl`, `ko`, `si`, `ta`;
  `b+pt+PT` holds only the European Portuguese overrides of `pt`, `docs/ux-i18n.md` §1.2); numbers, dates and
  unit symbols through `core/ui/Format` (`Format.locale()`, `DateSkeleton`, `Format.dateRange` for ranges,
  never `Locale.getDefault()` or a fixed `"d MMM"`), digits inside strings as placeholders:
  `docs/ux-i18n.md`.
  Debug builds have the `en-XA`/`ar-XB` pseudo-locales.
- Right to left (Arabic): start/end only, directional icons from `Icons.AutoMirrored`, charts map x through
  `PlotSpan`, composite values through `Format` (bidi isolates); checked by `RtlRulesTest` and the
  "RTL previews" workflow (`ux-i18n.md` 2.2, 6).
