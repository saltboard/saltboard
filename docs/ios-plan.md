# If we build an iOS app

Saltboard is an Android app today. There is no iOS app and no iOS work is planned yet, so nothing in this repository
asks for an iOS counterpart. This page holds the maintainer's rules for the day an iOS app is started, so the
decisions are not made again under time pressure. When that happens, these rules move into `AGENTS.md`, the review
skill and the PR template.

## 1. Same features, native look

- **Features are 1:1 by default.** Both apps show the same screens, metrics, rules, numbers and copy, from the same
  platform-neutral specs in `docs/` (product, health, `ux-*.md`, units, i18n, empty states).
- **The UI may differ** where the platforms' own guidelines differ: Material 3 Expressive on Android
  (`android/docs/design.md`), Apple's Human Interface Guidelines on iOS (system tab bar, navigation, sheets, SF fonts,
  Dynamic Type, materials).
- **Differences should be system-level, not functional.** Example: the update path. The Android app may be installed
  from a GitHub APK download or Google Play, the iOS app from the App Store (or TestFlight); the update check and
  force update send each platform, and where needed each distribution channel, to its own place through that
  platform's entry in `app-versions.json` (a per-platform `url`, optionally one per channel).
- **Functional exceptions are allowed** when a platform's limits or guidelines require them, for example home-screen
  widgets, background refresh limits (iOS schedules background work itself), or store policies (Google Play forbids
  an app that updates itself outside Play, so an in-app APK update may exist only in the GitHub build). Each exception
  is:
  - **documented**: what differs, where (screen or feature), why (the limit or guideline), on which platform, and
    what the other platform does instead; in the feature's spec and in one exceptions table;
  - **marked**: the label `platform: android-only` or `platform: ios-only` on its issues and PRs, and the same tag in
    the spec (for example "Translucent bars (experimental) — `platform: android-only`").
- Known exception today: the "Translucent bars (experimental)" look (ADR 0008, `android/docs/translucent-bars.md`) is
  an Android look on top of Material 3 Expressive; iOS would use the system tab bar and materials and need no switch.

## 2. Every PR changes both platforms

Once the iOS app exists, a user-facing change lands on **both platforms in the same PR** (or a PR pair merged
together), with the spec in `docs/` updated once. A PR that touches only one platform is either platform-specific by
nature (build, CI, a platform bug) or a documented exception (§1). The pr-review skill checks this; there are no
"iOS later" follow-up issues.

## 3. Shared logic: evaluate Kotlin Multiplatform

Evaluate **Kotlin Multiplatform (KMP)** for the business logic, with native UIs: Jetpack Compose on Android, SwiftUI
on iOS.

Candidates for a shared module: the Personal API client and models (`data/network`, `data/model`), cache and prefetch
rules (`data/cache`, `data/prefetch`), aggregation (`feature/*` models such as Trends, Laps), health rules
(`core/metric`, `core/stats`), units and formatting rules (`core/units`, the pure parts of `core/ui/Format`).

| | Kotlin Multiplatform (shared logic, native UI) | Two native codebases |
|---|---|---|
| Pros | One implementation of the rules and numbers, so the apps cannot drift; the existing JVM unit tests and fixtures run for both; Kotlin skills reused; much of the code is already pure Kotlin (kotlinx-serialization, coroutines, `java.time` → kotlinx-datetime). | Fully native tooling on each side; no Kotlin/Swift interop; simplest iOS build. |
| Cons | Swift interop friction (suspend functions, sealed classes, generics; SKIE helps); a Kotlin/Native toolchain in the Xcode build and macOS CI; replacing JVM-only APIs (`java.time`, OkHttp/Retrofit → Ktor, `android.icu` formatting → an `expect`/`actual` formatter); bigger iOS binary; debugging across the boundary. | Every rule written and tested twice; the platform-neutral specs are the only thing keeping numbers identical; drift is likely. |

Migration path from today's single Android module:

1. Keep moving pure logic out of composables and Android APIs (already a rule in `android/AGENTS.md`).
2. Split a `:shared` Gradle module (JVM/Android first) for models, aggregation, health and units; no behaviour change.
3. Replace JVM-only dependencies in `:shared`: kotlinx-datetime, Ktor client, an `expect`/`actual` formatter on ICU
   (Android) and Foundation (iOS); keep Keystore/Keychain storage platform-specific behind an interface.
4. Add the iOS targets to `:shared`, publish an XCFramework, run the shared tests on iOS in CI.
5. Build the SwiftUI app on the framework. Decide KMP vs. native after step 2 with a small spike (one screen end to
   end), and record it as an ADR (template and date: `docs/adr/README.md`).

## 4. Folder, CI and versions file

- A separate **`ios/`** folder next to `android/`, with its own `AGENTS.md` (Swift style, HIG, Keychain rules) and
  `docs/`; shared specs, fixtures and design sources stay where they are.
- **Its own CI**, triggered by `ios/**` (and `fixtures/**`, `docs/**` where they feed tests): build, unit tests,
  lint/format (SwiftLint or swift-format), PR builds through TestFlight (or a similar ad-hoc distribution), a nightly
  build, and the same privacy checks (host allowlist, no tracking SDKs, the privacy manifest `PrivacyInfo.xcprivacy`
  saying "no tracking").
- An **`ios` entry in `app-versions.json`** next to the Android one: latest version, minimum (force update) version
  and the update `url` per channel (§1).
- The security-audit skill gets its iOS checks: Keychain items `…ThisDeviceOnly` and not synchronizable, the key
  field hidden when the scene resigns active, `isSecureTextEntry`, every `Info.plist` usage string and entitlement,
  URL schemes and universal links, no tracking SDKs (Firebase, GoogleMobileAds, Crashlytics, Sentry and similar).

## 5. One product version across platforms

The iOS app **continues the shared app version**: it starts at whatever version Android has then (for example, if
Android is at 0.9.0, the first iOS release is 0.9.0 too) and both platforms release the same version numbers from
then on. Build numbers stay per platform (Android `versionCode`, iOS `CFBundleVersion`).

This is common practice for apps that ship the same product on several platforms, because:

- **One changelog and one release.** release-please keeps a single `CHANGELOG.md` and tag per version; a version
  means the same features everywhere, so release notes, docs and support answers ("fixed in 1.4.0") hold for both.
- **Simpler force update.** `app-versions.json` compares one version scheme; a minimum version for a data or API
  change is the same number on both platforms.
- **Clear bug reports.** "1.4.0 on iOS" and "1.4.0 on Android" are the same code and specs (§2).
- **No separate history to explain.** Starting iOS at 1.0.0 while Android is at 1.6.0 would make users and the
  changelog ask which features "1.0" has.

If a platform needs a fix-only release, it ships the next patch version (1.4.1) on that platform alone and the
changelog says which platform it concerns.
