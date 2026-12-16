---
name: security-audit
description: Security and privacy audit of the Saltboard app in two modes - whole repository, or a single pull request. The pr-review skill runs it in PR mode on every PR: the full audit when the PR touches a trigger path (section 1), otherwise a quick check; the whole-repository mode is always full. Use before merging any change to auth, key/token handling, storage, networking, dependencies, permissions, manifests/entitlements, intents/deep links, sharing or WebViews, and before every public release. Checks key/token leaks (logs, crash reports, analytics, URLs, backups, clipboard, screenshots), Keystore/Keychain storage, network hosts and TLS, tracking/analytics/ads SDKs, permissions, exported components, WebViews and deep links, and reports findings by severity. Includes explicit anti-tracking checks (analytics/ads/crash/telemetry SDKs, new hosts, permissions, dependency allowlist).
---

# Security audit (Saltboard)

Saltboard holds one secret (the user's Garmin **Personal API key**, plus a 24 h access **token**) and a lot of
personal health and location data. The rules being enforced are in the root `AGENTS.md` ("Privacy and
security"). This skill finds violations; it does not fix large things — it reports them.

Paths below are relative to the **Gradle root** `android/`, except `.github/…`, `tools/…`, `PRIVACY.md`
and `docs/…`, which are relative to the repository root. Source root:
`app/src/main/kotlin/io/github/saltboard` (`$SRC` below).

## 1. Pick the mode

### Mode A: single pull request (`security-audit pr <n>`)

Run by the `pr-review` skill on **every** PR, every time. The level follows from the changed files and lines
alone, never from judgement: the **full** audit when a trigger below matches, otherwise the **quick check**.
The triggers are listed only here; `pr-review` and `AGENTS.md` refer to this section.

**Trigger paths.** The full audit runs when a changed file (added, modified, renamed or deleted) matches:

```sh
gh pr diff <n> --name-only | grep -E \
  -e '(^|/)AndroidManifest\.xml$' \
  -e '^android/app/src/main/res/xml/' \
  -e '^android/app/src/main/kotlin/io/github/saltboard/(MainActivity|SaltboardApplication)\.kt$' \
  -e '^android/app/src/main/kotlin/io/github/saltboard/data/(auth|network|cache|prefs|sync|prefetch|update)/' \
  -e '^android/app/src/main/kotlin/io/github/saltboard/(feature/(login|share|update)|core/ui/map|di)/' \
  -e '^android/app/src/main/kotlin/io/github/saltboard/core/ui/Browser\.kt$' \
  -e 'Store\.kt$' \
  -e '(^|/)(build|settings)\.gradle\.kts$' -e '^android/gradle/' -e '^android/gradle\.properties$' \
  -e '^android/build-logic/' \
  -e '^\.github/(workflows|actions)/' -e '^\.github/dependabot\.yml$' -e '^tools/' -e '\.(sh|py)$' \
  -e '^privacy/' -e '^PRIVACY\.md$' \
  -e '\.(jks|keystore|p12|pem|key)$'
```

They cover, in that order: the manifest, permissions, backup, network and sharing configuration; app and
activity start-up; the key and token, networking, storage, caches, preferences, background work, prefetch and
the update check; login, sharing, the map (tile and style hosts) and wiring; links opened in the browser; every
file that persists data; dependencies, repositories and build settings; CI workflows, scripts and tools;
hosts and the privacy lists; signing keys.

**Trigger lines.** The full audit also runs when a line added to the app's code
(`android/app/src/main/`) matches:

```sh
gh pr diff <n> | awk '/^diff --git /{app=($NF ~ /^b\/android\/app\/src\/main\//)} app && /^\+[^+]/' | grep -nE \
  'https?://|Log\.[vdiwe]\(|println|printStackTrace|Timber|System\.(out|err)|Intent\(|PendingIntent|Uri\.parse|startActivity|ClipData|setPrimaryClip|LocalClipboard|WebView|FileProvider|ACTION_SEND|FLAG_SECURE|SharedPreferences|DataStore|openFileOutput|getExternal|MediaStore|uses-permission|<queries|signingConfig|ANDROID_ID|AdvertisingId|UUID\.randomUUID|rememberSaveable|SavedStateHandle'
```

These are hosts, logging, intents and deep links, the clipboard, WebViews, sharing, screenshots, storage,
permissions, signing, identifiers and saved state.

**Quick check** (no trigger matched). Always run, on the added lines of every changed file except `*.md`:

```sh
gh pr diff <n> | awk '/^diff --git /{md=($NF ~ /\.md$/)} !md && /^\+[^+]/' > /tmp/added.txt
grep -niE 'firebase|play-services-(ads|analytics|measurement|ads-identifier|appset)|gms\.(ads|measurement)|google\.ads|crashlytics|io\.fabric|io\.sentry|bugsnag|instabug|newrelic|datadoghq|appcenter|ch\.acra|com\.facebook|appsflyer|adjust\.sdk|io\.branch|mixpanel|amplitude|segment\.analytics|heapanalytics|posthog|smartlook|uxcam|fullstory|flurry|appmetrica|yandex\.metrica|hianalytics|onesignal|braze|appboy|clevertap|leanplum|airship|applovin|unity3d\.ads|ironsource|matomo|countly|ly\.count|telemetry' /tmp/added.txt
grep -nE 'eyJ[A-Za-z0-9_-]{10,}\.|ApiKey [A-Za-z0-9]|storePassword|BEGIN (RSA|EC|PRIVATE)' /tmp/added.txt
```

It confirms, and the report says so: no new host, permission or dependency (no trigger matched, and the CI
check "Network hosts and tracking SDKs (allowlist)" is green); no tracking, analytics or crash-reporting SDK
(first grep, the main prefixes of section 2.4); no logging of data (no trigger line matched); no secret or real
personal data (second grep, and changed fixtures are synthetic). Read every hit in context: a hit that is a
real SDK, secret or personal data, or that cannot be ruled out, turns the run into the full audit with the hit
as its trigger; a hit that is only a word in a comment or a test name is noted and the quick check stands.

**Full audit** (a trigger matched):

1. Get the diff: `gh pr diff <n>` (or `git diff --merge-base origin/main`), the file list
   (`gh pr diff <n> --name-only`) and the PR description.
2. Audit the changed lines **and** what they touch (a new call to `Log.d` in an unchanged helper still
   counts). Always run section 2.9 (anti-tracking) in full; run the other sections for the areas the diff
   touches (auth, storage, network, manifest, dependencies, sharing, CI workflows, signing).
3. Compare with `main`: new hosts, permissions, dependencies, exported components, workflow permissions.
4. Read the CI result of the "Allowlist" check (`tools/check-allowlist.sh`); if the PR changes a list in
   `privacy/`, it must answer the questions in `privacy/README.md` and update `PRIVACY.md` in the same PR. A PR
   that changes the content of `PRIVACY.md` sets its `Last updated:` date to the merge day (UTC); CI checks the
   line.

**Both levels**: hand the report (section 4) to `pr-review`: its verdict and level go on the audit line of the
review comment and the report into the comment's collapsed full review (`pr-review` section 5). Verdict
**Block** stops the merge. A Critical/High that already exists on `main` without this PR does not count toward
the verdict: it goes through a private security advisory (`SECURITY.md`), as in Mode B, and stays out of the
comment. One that the PR reaches through new code is this PR's finding.

### Mode B: whole repository (`security-audit repo`)

Before every stable release, after big refactors, or when asked. Always the full audit: the triggers and
the quick check of Mode A apply only to pull requests.

1. Every section of 2 over the whole tree at a named commit, plus the CI workflows (`.github/workflows/`).
2. Needs CI artefacts for the merged manifest and the resolved runtime dependency list (the `reports`
   artifact of the "CI" workflow, `android/build/deps/`); if they are not available, mark those checks "needs CI".
3. Follow the audit process in `audits/README.md`: open an audit issue (`type: chore`) for the run and give
   the results to the owner first. High/Critical findings go through a private GitHub security advisory
   (`SECURITY.md`) and stay out of every public issue, comment and file until they are fixed. Each Medium/Low
   finding becomes its own issue. Save the report as `audits/security/YYYY-MM-DD.md` (template in
   `audits/README.md`) in the pull request that closes the audit issue, add its row to the index there, and
   post the summary as a comment on the audit issue.

Builds run only in CI. If you need the merged manifest or the resolved dependency tree, say which CI step
would produce it (`gradle :app:processReleaseMainManifest`, `gradle :app:dependencies
--configuration releaseRuntimeClasspath`) and mark the check "needs CI" instead of guessing.

## 2. Checklist

Run the greps, then **read** every hit in context — a grep hit is a lead, not a finding.

### 2.1 Key and token leaks

- Logging: `grep -rnE 'Log\.[vdiwe]|println|printStackTrace|Timber|System\.out' $SRC`. Only
  `SafeLoggingInterceptor` (debug builds, redacted path templates) may log. Nothing may log a value that
  could contain the key, token, `Authorization` header, request/response bodies, query strings, dates of
  health data, activity ids or coordinates.
- Exceptions: messages must not contain secrets or response bodies (`grep -rn 'Exception(' $SRC/data`);
  check `cause.message` pass-through (serialization errors can quote the JSON).
- `toString()`/data classes: any class holding the key/token must redact `toString()` (`AccessToken` does).
  `grep -rnE 'data class .*(key|token|secret)' -i $SRC`.
- URLs: the key/token never in a URL, path or query (`grep -rnE 'ApiKey|Bearer|apiKey|token' $SRC`); only
  in the `Authorization` header, only to the Garmin host. Check `@Url` in Retrofit interfaces (a dynamic URL
  would send the bearer token anywhere) and that the bearer interceptor sits only on the Garmin client.
- Crash reports / analytics: must not exist at all (2.4).
- Backups: `android:allowBackup="false"`, `fullBackupContent="false"`, `dataExtractionRules` excluding all
  domains (cloud **and** device transfer).
- Clipboard: `grep -rnE 'setPrimaryClip|ClipData|clearPrimaryClip|LocalClipboard' $SRC`. The app may read
  the clipboard only on an explicit paste tap; it must never copy the key; after a successful sign-in from a
  pasted key the clipboard should be cleared. Any copy of sensitive text sets
  `ClipDescription.EXTRA_IS_SENSITIVE`.
- Screenshots / recents: the key entry screen sets `WindowManager.LayoutParams.FLAG_SECURE` (or Compose
  equivalent via the window) at least while the key is visible; `grep -rn 'FLAG_SECURE\|setRecentsScreenshotEnabled' $SRC`.
- Saved state / intents: the key must not be in `rememberSaveable`, `SavedStateHandle`, `Bundle`,
  `Intent` extras, navigation arguments or WorkManager `Data`.
- Keyboard: key field uses `KeyboardType.Password` (no learning/suggestions), autocorrect off.
- Repo: no secrets committed — `git grep -nE 'eyJ[A-Za-z0-9_-]{10,}\.|ApiKey [A-Za-z0-9]|storePassword|BEGIN (RSA|EC|PRIVATE)'`
  and no real personal data in fixtures (dates, GPS, ids must be synthetic).

### 2.2 Storage

- Secrets only via `SecretCipher`/`KeystoreCipher` + `CredentialStore`: AES-256-GCM, random IV per
  encryption, non-exportable Keystore key. Check for `setIsStrongBoxBacked(true)` with a fallback on
  `StrongBoxUnavailableException`. Note trade-offs of `setUnlockedDeviceRequired(true)` (breaks the
  background refresh worker while the phone is locked).
- No `SharedPreferences`/DataStore/files holding plaintext secrets; no `MODE_WORLD_*`; nothing on external
  storage (`getExternal*`, `MediaStore`, `Environment.getExternal`).
- Caches: health data only under `filesDir`/`cacheDir`; everything wiped on sign-out (`clearCache()`,
  `garmin-cache/` recursive delete), including third-party caches (MapLibre ambient/tile cache).
- Sign-out: key, token, caches, in-memory state, scheduled work cancelled; optionally the Keystore entry
  deleted (`KeyStore.deleteEntry`).

### 2.3 Network

- Allowed hosts: `personal.connectapi.garmin.com` (API), `tiles.openfreemap.org` (map style, tiles, fonts,
  sprites), `raw.githubusercontent.com` (only `saltboard/saltboard/main/app-versions.json`) and `api.github.com`
  (only `repos/saltboard/saltboard/releases…`, only with the update check on), both through
  `data/update/OkHttpUpdateHttp` (no cookies, no redirects, minimal User-Agent; ADR 0011). Browser-only links (not fetched by the app): `connect.garmin.com`, the project's GitHub.
  `grep -rnoE 'https?://[A-Za-z0-9.-]+' $SRC app/src/main/res | sort -u` — any new host is a finding
  (Medium) until reviewed and named in the privacy text.
- TLS: no `http://` fetches, no `usesCleartextTraffic="true"`, no `network_security_config` allowing
  cleartext or user CAs in release, no custom `X509TrustManager`, `HostnameVerifier`, `ALLOW_ALL`,
  `sslSocketFactory(`, `CertificatePinner` with stale pins.
  `grep -rnE 'TrustManager|HostnameVerifier|sslSocketFactory|cleartext|http://' $SRC app/src/main`.
- Redirects: the `Authorization` header must not follow cross-host redirects (OkHttp strips it; custom
  redirect handling must too).
- Background traffic: only `FreshDataWorker` and the prefetch queue (`android/docs/architecture.md` §10); both respect the
  429 cooldown and battery/metered rules.

### 2.4 Dependencies: tracking, analytics, ads, crash reporting

Any of these, direct or transitive, is **Critical** (forbidden by `AGENTS.md`). Grep
`gradle/libs.versions.toml`, `app/build.gradle.kts`, the resolved runtime classpath (CI) and imports in
`$SRC`:

```text
com.google.firebase            com.google.android.gms:play-services-(ads|analytics|measurement|ads-identifier|appset)
com.google.android.gms.ads     com.google.android.gms.measurement   com.google.ads   com.google.android.ump
com.crashlytics  io.fabric     io.sentry       com.bugsnag      com.instabug     com.newrelic
com.datadoghq    com.microsoft.appcenter       com.embrace      com.raygun      ch.acra (ACRA)
com.facebook.android  com.facebook.sdk  com.facebook.ads (audience-network)  com.appsflyer  com.adjust.sdk
io.branch        com.kochava     com.singular    com.tenjin       com.mixpanel     com.amplitude
com.segment.analytics  com.heapanalytics  com.posthog  com.smartlook  com.uxcam  com.fullstory
com.flurry       com.yandex.metrica  io.appmetrica  com.huawei.hms:hianalytics  com.onesignal
com.braze  com.appboy  com.clevertap  com.leanplum  com.urbanairship  com.airship
com.applovin     com.unity3d.ads  com.ironsource  com.chartboost  com.vungle  com.inmobi  com.mopub
com.startapp     com.mbridge  com.bytedance.sdk (pangle)  com.mapbox.mapboxsdk:mapbox-android-telemetry
com.mapbox.common (telemetry)  org.matomo  com.countly  ly.count
```

For anything unknown check the
Exodus Privacy tracker list (<https://reports.exodus-privacy.eu.org/en/trackers/>).
Also flag: any new dependency without a licence entry in `NOTICE`/`OpenSourceNotices.kt` (Low), any
library that phones home by default (map SDKs, font loaders, update checkers) (Medium).

### 2.5 Permissions

- Manifest (and merged manifest in CI): today `INTERNET`, `ACCESS_NETWORK_STATE`, plus WorkManager's
  merged ones (`WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED`, `FOREGROUND_SERVICE`). Every new permission is a
  finding until justified; location, contacts, storage, `QUERY_ALL_PACKAGES`, `READ_PHONE_STATE`,
  `AD_ID` (`com.google.android.gms.permission.AD_ID`) are High.

### 2.6 Exported components, intents, deep links

- Only `MainActivity` (launcher) is exported. `grep -n 'exported\|intent-filter\|<data ' app/src/main/AndroidManifest.xml`.
- Deep links / app links: any `<data android:scheme>` must validate every parameter, never accept a key
  or a URL to load, and use `autoVerify` for https links.
- `PendingIntent` must be `FLAG_IMMUTABLE`; implicit intents must not carry personal data; outgoing intents
  (`openInGarminConnect`, browser) use constant/https URLs only.
- `<queries>` entries justified (today: Custom Tabs, and the one Garmin Connect package for "Open Garmin
  Connect"; no broad `QUERY_ALL_PACKAGES`).

### 2.7 WebViews

- Not used and not allowed without review. If present: no `setJavaScriptEnabled(true)` unless required,
  no `addJavascriptInterface`, `setAllowFileAccess(false)`, `setAllowContentAccess(false)`, only https
  allow-listed URLs, no loading of user-controlled URLs. Prefer Custom Tabs / `SFSafariViewController`.

### 2.8 Build, CI and supply chain

- Release build not debuggable; no secrets in `BuildConfig`, resources or `gradle.properties`.
- Signing: the release key must be private (Actions secret). A committed key with a public password lets
  anyone ship an APK that installs as an update and reads the app's data and Keystore entries.
- CI: third-party actions pinned to a commit SHA, default `permissions: contents: read`, write scopes only
  per job; no secrets echoed; signing secrets only in jobs that use the `release` environment.
- `pull_request_target` workflows never check out or run PR code; fork PR workflows need approval.

### 2.9 Anti-tracking (every full audit, in both modes)

The promise in `PRIVACY.md` is "nothing is collected". Any of these is at least **High**; a tracking SDK
or data sent to a third party is **Critical**.

- **SDKs**: the list in 2.4 against `gradle/libs.versions.toml`, `app/build.gradle.kts`, `settings.gradle.kts`
  (new repositories) and the resolved runtime classpath.
- **Dependency allowlist**: every runtime module group must be in `privacy/dependencies.txt`
  (checked by `tools/check-allowlist.sh` in CI). A new group needs: why, licence, does it open network
  connections, does it collect anything. Never approve a group "because CI needs it".
- **Network hosts**: every `https://` host in `app/src/main` must be in `privacy/hosts.txt` and in
  `PRIVACY.md` (what it learns: IP, time, User-Agent, content). Also look for hosts built at runtime
  (string concatenation, `HttpUrl.Builder`, `URL(`, `Uri.parse(`, `@Url`, WorkManager jobs, map styles and
  font/sprite URLs inside downloaded styles).
- **Identifiers and fingerprinting**: `grep -rnE 'ANDROID_ID|AdvertisingIdClient|AD_ID|getSerial|Build\.SERIAL|UUID\.randomUUID|installationId|deviceId|TelephonyManager|WifiInfo|getMacAddress|BluetoothAdapter' $SRC`
  — a generated or read identifier that leaves the device is Critical; one used only locally (file
  names, request de-duplication) is Info.
- **Telemetry-like code**: counters or events sent anywhere ("usage", "stats", "metrics", "ping",
  "heartbeat", "beacon", "track", "event" in network code), extra headers or query parameters with device,
  locale, app or user details beyond the documented User-Agent, `Referer`, remote config or feature-flag
  fetches, crash/ANR upload, log upload.
- **Permissions**: any new `<uses-permission>` (also merged from libraries) and any new `<queries>` entry.
- **Outgoing links**: links opened in the browser carry no personal data in the URL (ids, dates, values).
- **Update check** (when it exists): default Off, once a day at most, no identifiers, only the GitHub
  releases endpoint of `saltboard/saltboard`.

## 3. Severity

| Severity | Meaning | Merge |
|---|---|---|
| **Critical** | Key/token or personal data leaves the device or is readable by other apps/people now (logged in release, sent to a third party, tracking SDK, plaintext secret, exported component leaking data) | Blocks |
| **High** | A realistic attack or accident exposes the key/data (public signing key on release builds, cleartext allowed, new unreviewed data host, dangerous permission, WebView with JS + interface) | Blocks |
| **Medium** | Defence-in-depth gap with a plausible path (no FLAG_SECURE on the key field, key left on the clipboard, cache not wiped on sign-out, exception messages that would leak if ever logged) | Fix before the next release |
| **Low** | Hardening or hygiene (no StrongBox, unpinned CI actions, missing explicit network config, privacy text incomplete) | Backlog (issues) |
| **Info** | Checked and OK, or a note | — |

## 4. Output format

Start with one line: mode and scope (repo at `<commit>` / PR #n `<base>..<head>`), date, verdict
(**Block** if any Critical/High, else **Approve with notes** if any Medium/Low, else **Approve**). In PR mode
the second line names the level and the reason: `Level: full. Trigger: <path or line that matched> (<area>).`
or `Level: quick. Trigger: none matched.`, followed for a quick check by its four results.

Then a summary table, most severe first (left out when there are no findings):

| ID | Severity | Area | Finding | Location |
|---|---|---|---|---|
| F1 | High | <area> | <one line> | `<file:line>` |

Then one block per finding:

```text
### F1 (High) — <title>
Where: <file:line, or "needs CI: merged manifest">
Evidence: <the code or config, a few lines>
Impact: <who can do what, under which conditions>
Fix: <the smallest change that removes the risk; who/when>
```

A quick check ends there. A full audit ends with "Anti-tracking: OK" or the 2.9 findings (always present, also
when nothing was found), "Checked and OK" (one line per area from section 2 with nothing found) and "Not
checked" (with the reason, e.g. "needs CI"). Whole-app runs become `audits/security/YYYY-MM-DD.md` and a comment on their audit issue
(section 1, Mode B); PR runs go into the full review of the `pr-review` comment, under its
`### Security audit` heading, so the finding blocks there use `####`. Do not fix large issues inside the
audit. Each Medium/Low finding becomes its own issue; in PR mode, only one the PR does not fix (`pr-review`
section 5).
