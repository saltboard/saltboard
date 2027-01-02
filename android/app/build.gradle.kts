// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

import io.github.saltboard.buildlogic.GenerateGarminProductCodes
import io.github.saltboard.buildlogic.TestPart
import io.github.saltboard.buildlogic.generatedKotlinClasses

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.kover)
    id("saltboard.garmin-product-codes")
}

// Version (docs/release-signing.md, .github/workflows/): versionName is VERSION_NAME from CI: the
// release ("0.1.0-beta.1", "1.0.0") or a build from tools/next-version.sh --build
// ("0.1.0-beta.1.nightly.<YYYYMMDD>", "….canary.<run>", "….dev.pr<N>.<k>"; docs/glossary.md).
// Without it (local builds, CI test builds) it is version.txt at the repository root (maintained by
// release-please) plus a "dev.local" identifier, so a build that is not a published APK never looks
// like a release and shows the DEV badge (BuildChannel.kt). The QA screenshots job makes no APK and
// shows what a public build shows, so it sets version.txt itself (qa-render.yml).
// versionCode: VERSION_CODE (the number of commits, so builds of later commits always install over
// earlier ones). The jobs that build an APK to install set these variables and GIT_SHA, the commit
// (signed-apk/action.yml, dev-build.yml). In every other build they stay unset and the version code
// is 1, the commit "local": a value that differs from run to run, such as GITHUB_SHA, would change
// BuildConfig and with it the key of everything compiled against it, so the build cache would never
// have a match.
val versionFile = rootProject.file("../version.txt")
val appVersionName: String =
    providers.environmentVariable("VERSION_NAME").orNull?.takeIf { it.isNotBlank() }
        ?: (versionFile.takeIf { it.exists() }?.readText()?.trim() ?: "0.0.0").let { base ->
            if ('-' in base) "$base.dev.local" else "$base-dev.local"
        }
val appVersionCode: Int =
    providers.environmentVariable("VERSION_CODE").orNull?.toIntOrNull() ?: 1

// Dev builds (-PprBuild=true, .github/workflows/dev-build.yml, on demand by a "/build" PR comment):
// an APK with the applicationId suffix ".dev" and launcher label "Saltboard Dev", so it installs
// next to the real app and never sees its data. BuildConfig.DEV_BUILD = true: no update check, no
// force update and no Updates setting (ADR 0012). "/build" makes assembleRelease -PprBuild=true:
// not debuggable and shrunk by R8, so it feels like the real app and `run-as` cannot read its data;
// "/build debug" makes assembleDebug -PprBuild=true, debuggable, for diagnosing problems
// (docs/glossary.md "Dev build"). Both are UNSIGNED: the job that runs PR code has no secrets, and
// a separate trusted job (dev-build-sign.yml) signs the APK with the stable dev key, so consecutive
// dev builds install over each other (docs/release-signing.md "Dev key").
val prBuild: Boolean = providers.gradleProperty("prBuild").orNull?.toBoolean() ?: false
val gitSha: String = providers.environmentVariable("GIT_SHA").orNull?.take(7) ?: "local"

// Release signing (docs/release-signing.md): the key lives only in GitHub Actions secrets. CI sets
// these four environment variables for the release build; no key and no password is ever committed.
// All four or none: a partial set is a configuration error. With none, the release APK is unsigned
// (local builds); debug builds use the machine's default Android debug key, dev builds (-PprBuild)
// are unsigned and fail to configure if any of the four is set.
val privateSigningKeys =
    listOf(
        "SIGNING_STORE_FILE",
        "SIGNING_STORE_PASSWORD",
        "SIGNING_KEY_ALIAS",
        "SIGNING_KEY_PASSWORD",
    )
val privateSigning: Map<String, String>? = run {
    val values = privateSigningKeys.associateWith {
        providers.environmentVariable(it).orNull.orEmpty()
    }
    val missing = values.filterValues { it.isEmpty() }.keys
    // A dev build is never signed with the release key, even by mistake.
    check(!prBuild || missing.size == values.size) {
        "Dev builds (-PprBuild) never use the release key; unset $privateSigningKeys"
    }
    when {
        missing.isEmpty() -> values
        missing.size == values.size -> null
        else -> error("Private signing needs all of $privateSigningKeys; missing: $missing")
    }
}

// An APK with the release key is an update on people's phones, so it never ships with the default
// values above: the build fails when CI did not pass one of them (a git command that failed, a
// shallow checkout).
val hasOwnVersion = gitSha.matches(Regex("[0-9a-f]{7}")) &&
    appVersionCode > 1 &&
    !appVersionName.endsWith(".local")
check(privateSigning == null || hasOwnVersion) {
    "A build with the release key needs GIT_SHA, VERSION_CODE and VERSION_NAME, not " +
        "commit '$gitSha', version code $appVersionCode and version '$appVersionName'"
}

// Build time (epoch millis, UTC), set once per CI job (nightly, canary, release and dev builds).
// Read from the environment instead of the clock, so it stays the same across configurations: a
// value that changes on every configuration would invalidate the configuration cache and recompile
// BuildConfig. Local builds show 0 (1970) next to the "local" commit.
// Distribution channel (ADR 0011): which update page app-versions.json points this build at, and
// whether the optional GitHub update check exists. "github" (the default) for the APKs on GitHub
// Releases; a future store build passes -PdistributionChannel=play or =fdroid (or becomes a
// flavour), and then ships without the update check: the store updates the app itself.
val distributionChannel: String =
    providers.gradleProperty("distributionChannel").orNull?.takeIf { it.isNotBlank() } ?: "github"
check(distributionChannel in setOf("github", "play", "fdroid")) {
    "distributionChannel must be github, play or fdroid, not '$distributionChannel'"
}

val buildTimeMillis: Long =
    providers.environmentVariable("BUILD_TIME_MILLIS").orNull?.toLongOrNull() ?: 0L

// Generated art and tables (tools/, design/) live in src/generated/kotlin, apart from the
// hand-written code: Spotless and detekt leave that folder out and Kover leaves its classes out
// (generatedKotlinClasses), so each tool has one exclude that never drifts from the files.
// Regenerate those files instead of editing them. GarminProductCodes is generated into build/ by
// generateGarminProductCodes (saltboard.garmin-product-codes in build-logic/: Garmin model names,
// opt-in with -PfitProductNames=true, see NOTICE and
// docs/adr/0003-fit-product-names-at-build-time.md).
val generatedKotlinDir = "src/generated/kotlin"
val generateGarminProductCodes = tasks.named<GenerateGarminProductCodes>(
    "generateGarminProductCodes",
)

androidComponents {
    onVariants { variant ->
        val sources = variant.sources.kotlin ?: variant.sources.java
        checkNotNull(sources) { "no Kotlin/Java sources for ${variant.name}" }.run {
            addStaticSourceDirectory(generatedKotlinDir)
            addGeneratedSourceDirectory(
                generateGarminProductCodes,
                GenerateGarminProductCodes::outputDir,
            )
        }
    }
}

android {
    namespace = "io.github.saltboard"
    // Compose 1.13 (BOM 2026.12) requires compiling against Android 17 QPR1 (API 37.1).
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "io.github.saltboard"
        // Android 12+ (ADR 0009): dynamic colour, RenderEffect blur and the splash screen are all
        // API 31. Anything newer needs a version check; Android Lint's NewApi (never baselined,
        // ci.yml) guards it.
        minSdk = 31
        targetSdk = 37
        versionCode = appVersionCode
        versionName = appVersionName
        manifestPlaceholders["appLabel"] = "@string/app_name"
        // Dev builds (both build types): own applicationId and label, next to the real app.
        if (prBuild) {
            applicationIdSuffix = ".dev"
            manifestPlaceholders["appLabel"] = "Saltboard Dev"
        }
        // Only arm64 phones are supported: keeps the APK small (MapLibre ships native libs).
        ndk {
            abiFilters += "arm64-v8a"
        }
        buildConfigField("String", "GIT_SHA", "\"$gitSha\"")
        // Build time as epoch milliseconds (UTC); Settings → About shows it in the phone's time
        // zone.
        buildConfigField("long", "BUILD_TIME_MILLIS", "${buildTimeMillis}L")
        // Update page and update check per distribution channel (ADR 0011).
        buildConfigField("String", "UPDATE_CHANNEL", "\"$distributionChannel\"")
        // Dev build (PR build): never checks for updates, never blocked (ADR 0012).
        buildConfigField("boolean", "DEV_BUILD", prBuild.toString())
    }

    androidResources {
        // Languages (docs/ux-i18n.md 5): only the shipped translations, so library strings in other
        // languages (Compose, Material) never mix into an English screen. Keep in sync with
        // AppLocale.SHIPPED and res/xml/locales_config.xml (StringResourcesTest checks all three).
        // Each translation is listed by its folder's qualifier ("b+pt+PT" for values-b+pt+PT):
        // aapt2 keeps a folder with a region only for a filter with that region, and a filter
        // with a script keeps only that script. A language-only folder of the same language and
        // script stays too, so "b+pt+PT" keeps the libraries' values-pt-rPT and values-pt.
        // Portuguese is the Brazilian base "pt" (values-pt, as CLDR's default content of pt)
        // plus the European overrides "b+pt+PT". AndroidX's values-pt is Brazilian too, so its
        // values-pt-rBR is not needed. MapLibre ships Portuguese only as values-pt-rPT, which
        // "b+pt+PT" keeps: the app's values-pt/library_maplibre.xml gives Brazil those strings
        // in Brazilian Portuguese (docs/ux-i18n.md 1.2, 5).
        // PackagedLanguagesTest checks every shipped language on the filtered resources.
        // "in" is Android's legacy resource code for Indonesian (id). en-rXA (long accented text)
        // and ar-rXB (right-to-left) are the debug pseudo-locales.
        // zh-rCN, zh-rTW and zh-rHK keep the libraries' Chinese strings: AndroidX ships Chinese
        // only in these regioned folders, which "b+zh+Hans" and "b+zh+Hant" do not keep. Every
        // other shipped language has a language-only library folder (PackagedLanguagesTest).
        localeFilters += listOf(
            "en", "pl", "ar", "ru", "de", "es", "fr", "b+zh+Hans", "b+zh+Hant", "ja", "pt",
            "b+pt+PT", "in", "it", "nl", "ko", "si", "ta", "zh-rCN", "zh-rTW", "zh-rHK",
            "en-rXA", "ar-rXB",
        )
    }

    signingConfigs {
        // Release key (docs/release-signing.md): only when CI passes all four values from the
        // Actions secrets. No committed keystore: anyone could sign an "update" with it.
        privateSigning?.let { values ->
            create("release") {
                storeFile = file(values.getValue("SIGNING_STORE_FILE"))
                storePassword = values.getValue("SIGNING_STORE_PASSWORD")
                keyAlias = values.getValue("SIGNING_KEY_ALIAS")
                keyPassword = values.getValue("SIGNING_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        getByName("debug") {
            // Default Android debug key (per machine / per CI run) for local debug builds. Dev
            // builds (-PprBuild) are never updates of the release app: own applicationId suffix,
            // and no signing config here, so the APK comes out unsigned (app-debug-unsigned.apk)
            // and only the trusted dev-build-sign.yml job signs it with the dev key.
            // Pseudo-locales en-XA and ar-XB (docs/ux-i18n.md 6): Developer options → Languages.
            isPseudoLocalesEnabled = true
            if (prBuild) {
                signingConfig = null
            }
        }
        getByName("release") {
            // Nightly and stable releases ship this build: not debuggable, no HTTP logging
            // (BuildConfig.DEBUG = false). Signed with the release key from the Actions secrets,
            // unsigned without it (docs/release-signing.md). R8 shrinks code and resources; keep
            // rules and why: proguard-rules.pro. The mapping file is a CI artifact, to read stack
            // traces from the phone.
            // With -PprBuild this is the default dev build: the same build with the ".dev" id and
            // label, unsigned (the release signing config never exists then, see privateSigning).
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.findByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    lint {
        // Lint runs as its own CI check (`gradle lintRelease`, .github/workflows/ci.yml), not
        // inside assembleRelease. Accepted existing issues are listed in the baseline; every new
        // warning fails. The baseline is created by the first run (AGP writes it and fails once).
        checkReleaseBuilds = false
        baseline = file("lint-baseline.xml")
        warningsAsErrors = true
        abortOnError = true
        // "A newer version is available" checks would fail PRs whenever a library releases;
        // Dependabot handles versions.
        disable += setOf(
            "GradleDependency",
            "NewerVersionAvailable",
            "AndroidGradlePluginVersion",
            "OldTargetApi",
        )
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
        // Robolectric (share-image previews) reads the merged resources and manifest.
        unitTests.isIncludeAndroidResources = true
    }
}

// A Kotlin warning fails every build of the app and its tests, locally as in CI. Deprecations stay
// warnings: an update of Compose or Kotlin brings new ones, and what they replace still works
// (docs/code-quality-tooling.md 1.2).
kotlin {
    compilerOptions {
        allWarningsAsErrors = true
        freeCompilerArgs.addAll(
            "-Xwarning-level=DEPRECATION:warning",
            "-Xwarning-level=OVERRIDE_DEPRECATION:warning",
        )
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.browser)
    implementation(libs.androidx.work.runtime)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material3.navigation.suite)
    implementation(libs.compose.material.icons.extended)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.okhttp)
    implementation(libs.retrofit)

    implementation(libs.maplibre.android)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    // The app's composables rendered on the JVM with Robolectric's native graphics. Test classpath
    // only, nothing ships (code-quality-tooling.md section 3).
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
}

// Robolectric's Android framework jars (#209): resolved by Gradle, so dependency verification
// checks their SHA-256 (CONTRIBUTING.md "Dependency verification"), and handed to Robolectric as a
// local directory (robolectric.dependency.dir), so it never downloads them itself. A test on an SDK
// level that is not listed here fails with "Path is not a file": add its jar to the version
// catalog. One configuration per SDK level: in one configuration Gradle would keep only the highest
// version of the module. The QA screenshots (-PqaScreenshots) run on one level only (QaWorkflowTest
// compares it with ScreenshotRenderTest), so a render downloads, and its dependency store holds, no
// other jar.
val qaScreenshotsSdk = 35
val robolectricAndroidAll: List<Configuration> =
    mapOf(
        31 to libs.android.all.instrumented.sdk31,
        33 to libs.android.all.instrumented.sdk33,
        35 to libs.android.all.instrumented.sdk35,
    ).filterKeys {
        it == qaScreenshotsSdk || !project.hasProperty("qaScreenshots")
    }.map { (sdk, jar) ->
        configurations.create("robolectricAndroidAll$sdk") { isTransitive = false }.also {
            dependencies.add(it.name, jar)
        }
    }
val robolectricJarDir = layout.buildDirectory.dir("robolectric-android-all")
val robolectricJars = tasks.register<Sync>("robolectricJars") {
    from(robolectricAndroidAll)
    into(robolectricJarDir)
}

// Line coverage of the JVM unit tests (Kover runs testDebugUnitTest itself). Measured only, no gate
// yet: docs/code-quality-tooling.md section 2 and 4. -Pcoverage=false runs the tests without Kover,
// which makes them about a quarter faster (CI on pull requests).
val coverage = providers.gradleProperty("coverage").orNull?.toBooleanStrict() ?: true
kover {
    currentProject {
        instrumentation {
            disabledForAll = !coverage
        }
    }
    reports {
        filters {
            excludes {
                // UI is not unit-tested (no instrumented tests in CI); logic lives in
                // models/ViewModels.
                annotatedBy(
                    "androidx.compose.runtime.Composable",
                    "androidx.compose.ui.tooling.preview.Preview",
                )
                classes(
                    "*.BuildConfig",
                    "*.R",
                    "*.R\$*",
                    "*ComposableSingletons*",
                    "io.github.saltboard.data.fit.GarminProductCodes*",
                )
                // Generated tables and art: every class compiled from src/generated/kotlin.
                classes(generatedKotlinClasses(file(generatedKotlinDir)))
            }
        }
    }
}

// Unit tests. Builds run only in CI: print why a test failed (message and stack trace) in the job
// log. The RTL previews render every chart in the ar-XB pseudo-locale only on request (`gradle
// :app:testDebugUnitTest --tests '*RtlPreviewRenderTest*' -PrtlPreviews`, the "RTL previews"
// workflow), never in the normal unit-test run. The QA screenshots (ScreenshotRenderTest,
// android/docs/qa-screenshots.md) render a chosen screen with synthetic data only with
// -PqaScreenshots, from the "QA screenshots" workflow; their choices come from the QA_SCREENSHOT_*
// environment variables (the workflow inputs) and are passed on as system properties.
val rtlPreviews = project.hasProperty("rtlPreviews")
val qaScreenshots = project.hasProperty("qaScreenshots")
// Screenshots show exactly what a public build shows: "Data from Garmin" without a watch model
// (docs/adr/0003-fit-product-names-at-build-time.md), so they never combine with fitProductNames.
check(!qaScreenshots || providers.gradleProperty("fitProductNames").orNull?.toBoolean() != true) {
    "-PqaScreenshots never runs with -PfitProductNames=true (ADR 0003): screenshots are public"
}
val qaScreenshotInputs = listOf(
    "SCREEN",
    "DATA_SET",
    "STATE",
    "APP_SETTINGS",
    "LANGUAGES",
    "SYSTEM",
    "SEED",
    "VALUES",
    "SCROLL_TO",
    "SETS",
)
// -PtestPart=2/4 runs the second of four parts of the test classes (the parallel jobs of ci.yml);
// without it all run.
val testPart = providers.gradleProperty("testPart").orNull?.let(TestPart::of)
tasks.withType<Test>().configureEach {
    // The tests always run: some read files that Gradle does not know as inputs (NOTICE,
    // PRIVACY.md, privacy/, the QA workflows), so a result from the build cache, or taken as up to
    // date, could hide a failure.
    outputs.upToDateWhen { false }
    outputs.doNotCacheIf("the tests read files that are not declared as inputs") { true }
    // The jars are an input: the tests depend on the sync and rerun when a jar changes.
    inputs.files(robolectricJars).withPropertyName("robolectricJars")
    systemProperty("robolectric.dependency.dir", robolectricJarDir.get().asFile.path)
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
    if (testPart != null) {
        exclude { !it.isDirectory && it.path !in testPart }
    }
    if (rtlPreviews) {
        systemProperty(
            "rtlPreviews.out",
            layout.buildDirectory.dir("rtl-previews").get().asFile.path,
        )
    } else {
        exclude("**/RtlPreviewRenderTest*")
    }
    if (qaScreenshots) {
        systemProperty(
            "qaScreenshots.out",
            layout.buildDirectory.dir("qa-screenshots").get().asFile.path,
        )
        qaScreenshotInputs.forEach { name ->
            val value = providers.environmentVariable("QA_SCREENSHOT_$name").orNull.orEmpty()
            systemProperty("qaScreenshots.${name.lowercase()}", value)
        }
    } else {
        exclude("**/ScreenshotRenderTest*")
    }
    // `gradle :app:testDebugUnitTest --tests '*SpokenTranscripts*' -PwriteSpokenTranscripts` writes
    // what TalkBack reads into app/src/test/spoken/ (android/docs/spoken-transcripts.md).
    if (project.hasProperty("writeSpokenTranscripts")) {
        systemProperty("spokenTranscripts.write", "true")
    }
    if (rtlPreviews || qaScreenshots) {
        systemProperty("robolectric.graphicsMode", "NATIVE")
        systemProperty("robolectric.pixelCopyRenderMode", "hardware")
        // The QA screenshots are split into four classes (ScreenshotRenderTest.PARTS), one process
        // each; a machine with fewer than four cores gets fewer processes, because Gradle never
        // starts more than it has workers. They share the 16 GB of a CI runner with the Gradle and
        // Kotlin daemons.
        maxParallelForks = if (qaScreenshots) 4 else 1
        maxHeapSize = if (qaScreenshots) "2g" else "4g"
    } else {
        // The test classes are spread over parallel processes, one per core. At most four: with the
        // Gradle and Kotlin daemons (gradle.properties) they fit into the 16 GB of a CI runner. A
        // class stays in one process, and each process loads Robolectric's Android framework
        // itself.
        maxParallelForks = Runtime.getRuntime().availableProcessors().coerceIn(1, 4)
        maxHeapSize = "512m"
        // A process lives for a few minutes and mostly runs new code, so the JVM's quick compiler
        // alone (C1) is about 30 % faster than with the optimizing one. Alone it gets a code cache
        // of only 48 MB by default, which Compose and Robolectric fill: the JVM then stops
        // compiling and the tests crawl.
        jvmArgs("-XX:TieredStopAtLevel=1", "-XX:ReservedCodeCacheSize=256m")
    }
}
