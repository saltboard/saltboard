# Code-quality tooling — Kotlin style (Spotless + ktlint) and coverage (Kover)

How the code style and coverage tools are set up and why. The commands for every check (also Android Lint, detekt,
actionlint, yamllint and markdownlint) are in `CONTRIBUTING.md`.

| Tool | Version | Source |
|---|---|---|
| Spotless Gradle plugin `com.diffplug.spotless` | 8.12.0 | plugins.gradle.org |
| ktlint (engine used by Spotless) | 1.8.0 (latest stable; 2.0.0 is still alpha) | github.com/pinterest/ktlint |
| Kover `org.jetbrains.kotlinx.kover` | 0.9.11 | plugins.gradle.org |

Versions live in `gradle/libs.versions.toml` (`spotless`, `ktlint`, `kover`).

## 1. Style: Spotless + ktlint (`android_studio` code style)

The `android_studio` code style of ktlint implements the Android Kotlin style guide
(<https://developer.android.com/kotlin/style-guide>): 4-space indent, **100 columns**, trailing commas, no
wildcard imports. Unused imports are detekt's (`UnusedImports` in `config/detekt/detekt.yml`). Spotless was chosen
over the ktlint-gradle plugin because one plugin can also format `*.gradle.kts` (done) and later XML/Markdown.

- **Settings**: `.editorconfig` in the Gradle root (`max_line_length = 100`, `ktlint_code_style =
  android_studio`, trailing commas, `@Composable` functions exempt from function naming). Android Studio
  honours the same file.
- **Config**: root `build.gradle.kts`, `spotless { kotlin { … } kotlinGradle { … } }`. Targets
  `app/src/**/*.kt`, `build-logic/src/**/*.kt` and the Gradle scripts. **Excluded**: the generated Kotlin in
  `app/src/generated/kotlin` (one exclude for the whole folder) — change its generators in `tools/` or
  `design/` instead. `GarminProductCodes.kt` is generated into `build/` and never formatted.
- **Use**: `gradle spotlessApply` formats; CI runs `gradle spotlessCheck` (blocking, before the tests).
- **Before a push**: `tools/check-style.sh` (repository root) runs the same ktlint and detekt versions without Gradle on
  the changed files (`CONTRIBUTING.md`).
- **Formatting-only commits** are listed in `.git-blame-ignore-revs` at the repository root (GitHub uses it
  in blame; locally `git config blame.ignoreRevsFile .git-blame-ignore-revs`). With no local Android toolchain,
  a whole-tree reformat is produced by CI (`spotlessApply`) and committed from its output.

### 1.1 Long lines

No Kotlin line is longer than 100 columns. Two rules hold this together:

- **ktlint** (`standard:max-line-length`) wraps code where it can and reports the rest, but accepts comments on lines of
  their own and a string literal alone on its line. A finding also stops Spotless and `tools/check-style.sh` from
  comparing the rest of that file's formatting, so it is fixed first.
- **detekt** (`MaxLineLength` in `config/detekt/detekt.yml`) reports what ktlint accepts: comments, KDoc and string
  literals.

Wrap a finding by hand: code at arguments, operators and call chains, a long literal as `"…" +` with the rest on the next
line, and a comment behind code goes above it.

**Not checked**, so keep these within 100 columns yourself where it is possible:

- comments and lone string literals in `*.gradle.kts` files and in the tests of `build-logic`, which detekt does not
  read (ktlint checks their code);
- a comment line that ends with a URL;
- the lines of a multi-line raw string, except its last one;
- `import` and `package` lines.

### 1.2 Kotlin compiler warnings

A warning of the Kotlin compiler fails the build: `allWarningsAsErrors` in `app/build.gradle.kts`, one setting for the
app and its tests, debug and release, locally and in CI. **Deprecations stay warnings**
(`-Xwarning-level=DEPRECATION:warning` and `OVERRIDE_DEPRECATION`), because the updates of Compose and Kotlin bring new
ones while the old function still works. They are listed in the job log ("w: ") whenever the code is compiled and not
taken from the build cache.

- **A result that is ignored on purpose** goes to `_`: `val _ = runCatching { … }`. First check that it is not a
  forgotten assertion or an error nobody handles. A lambda that is only there for its side effects belongs in
  `forEach` or a loop, not into `map`, `zipWithNext` or `fold`.
- **`@Suppress`** only where there is no other way, on the smallest declaration, with the reason in the same line. An
  opt-in goes on the function or class that needs it, never on the whole module.
- **An update brings a new kind of warning** and its pull request turns red: fix the places in that pull request. When
  they are too many for it, add `-Xwarning-level=<NAME>:warning` for that one kind next to the two for deprecations and
  open an issue that removes it again. The compiler shows the name with `-Xrender-internal-diagnostic-names`. Never
  switch `allWarningsAsErrors` off.
- **An update brings deprecations**: they do not block it. Replace them in a pull request of their own, before the
  library removes the old function.

## 2. Coverage: Kover

Kover 0.9.11 works with AGP 9.5 and its built-in Kotlin (Kover 0.9.4/0.9.5 added the AGP 9 support): the
debug variant tasks `koverXmlReportDebug` / `koverHtmlReportDebug` run `testDebugUnitTest` themselves. The
JaCoCo fallback (AGP's `enableUnitTestCoverage`) is not needed.

- **Config**: `app/build.gradle.kts`, `kover { reports { filters { excludes { … } } } }`. Excluded:
  `@Composable` and `@Preview` functions (UI is not unit-tested; no instrumented tests in CI),
  `BuildConfig`, `R`, `ComposableSingletons`, `GarminProductCodes`, every class compiled from
  `app/src/generated/kotlin` (`generatedKotlinClasses` in `build-logic/` lists them from the folder). Plain
  functions and classes in UI packages (`core.ui.theme`, `core.ui.components`, `core.ui.map`) are measured like
  any other code.
- **CI**: only `main` measures coverage, because Kover makes the tests about a third slower; pull requests run them with
  `-Pcoverage=false`. Each part of the tests (§2.3) writes its own XML report, and the "Android" job
  (`tools/summarize-tests.py`) adds them up line by line: a line is covered when any part ran it, and
  each source line counts once (Kover's own total counts a line again for every class compiled from it). The total and a
  per-package table are in the job summary (and the log), the XML reports in the `tests-part-<n>` artifacts. The HTML
  report is made locally: `gradle koverHtmlReportDebug`.
- **No gate** (no `verify` rule): coverage is a review aid (§2.2).

### 2.1 Measured

The total and a per-package table are in the job summary of each CI run on `main`. Logic layers (`core.metric`, `core.stats`,
`core.time`, `data.*`, the feature models) are at or above 80 % lines; Keystore, DataStore and WorkManager code
needs a device and is covered less.

### 2.2 What counts

Coverage is a review aid, not a goal: the rule "new features need tests" is checked in review; a gate would
only stop the total from falling. Targets for the logic layers (models, aggregation, `CachePolicy`, executor,
prefetch planner): ≥ 80 % lines; composables are excluded.

### 2.3 The parts of the tests

CI runs the unit tests in three parallel jobs, "Android tests (part 1)" to "(part 3)", each on its own machine with four
test processes. Each compiles the app itself, mostly from the cache: handing the compiled classes over would make the
tests wait for one more job.

- **Which class runs where**: `-PtestPart=<number>/<count>` (`app/build.gradle.kts`) runs one part, and `TestPart` in
  `build-logic/` decides from the name of the class alone, so a new class needs no entry anywhere. Without the
  property all classes run, as locally and in "Focused tests".
- **No class is lost**: the "Android" job compares the results of all parts with the test classes in the sources
  (`tools/summarize-tests.py`, tests: `tools/test-summarize-tests.py`). It fails when a class ran in no part or in two,
  and when a class ran whose name does not end in `Test`, because the sources are searched for that name.
- **The JVM of the test processes** uses only the quick compiler, C1 (`app/build.gradle.kts` says why). When
  the tests get slow, look in the log for the warning "CodeCache is full".
- **To change the number of parts**, change the `part` list of the matrix in `ci.yml`.

## 3. Rendering the app in tests (Robolectric)

Tests render the app's own composables on the JVM with Robolectric's native graphics and Compose's `captureToImage`:
the charts, whole screens and the share image (`ShareCard`). This needs `org.robolectric:robolectric` and
`androidx.compose.ui:ui-test-junit4` on the **test classpath** and `ui-test-manifest` in **debug** builds (it declares
the `ComponentActivity` that hosts the composable; release builds, the nightly APK, do not contain it). Nothing ships,
so no `NOTICE` or licences-screen entry. Roborazzi and Paparazzi were considered: Roborazzi is built on exactly this
Robolectric path and adds image diffing, which images for people to look at do not need; Paparazzi needs its own Gradle
plugin and layoutlib. Two tests make images only on request and are excluded from the normal `testDebugUnitTest` run:

- `ScreenshotRenderTest` (`-PqaScreenshots`, the **QA screenshots** workflow): whole screens and the share image with
  synthetic data ([qa-screenshots.md](qa-screenshots.md)).
- `RtlPreviewRenderTest` (`-PrtlPreviews`, the **RTL previews** workflow): every chart in the `ar-XB` pseudo-locale.

**Android framework jars.** Robolectric runs the tests on its instrumented Android framework jars
(`org.robolectric:android-all-instrumented`, one per SDK level in `@Config(sdk = …)`: 31, 33 and 35). Gradle
resolves them, one configuration per level (`robolectricAndroidAll<level>` in `app/build.gradle.kts`, since one
configuration keeps only the highest version of a module; versions in `gradle/libs.versions.toml`), so dependency
verification checks their SHA-256 like every other artifact (CONTRIBUTING.md "Dependency verification"). The
`robolectricJars` task copies them into `app/build/robolectric-android-all`, which every test task hands to
Robolectric as `robolectric.dependency.dir`, so Robolectric never downloads a jar itself (#209). With `-PqaScreenshots`
only the level of `ScreenshotRenderTest` is resolved, which keeps the renders' downloads small. `RobolectricJarsTest`
fails when the property is missing or an SDK level used in the tests has no jar. The jar versions belong to the
Robolectric version (its `AndroidSdk.kt`): a Robolectric update that changes them updates the catalog entries and
their checksums in the same pull request; Dependabot leaves the jars alone.
