// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

import java.lang.reflect.Modifier
import java.net.URLClassLoader

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.kover)
}

// Version (docs/release-signing.md, .github/workflows/): versionName is VERSION_NAME from CI: the release
// ("0.1.0-beta.1", "1.0.0") or a build from tools/next-version.sh --build ("0.1.0-beta.1.nightly.<YYYYMMDD>",
// "….canary.<run>", "….dev.pr<N>.<k>"; docs/glossary.md). Without it (local builds, CI test builds) it is
// version.txt at the repository root (maintained by release-please) plus a "dev.local" identifier, so a
// build that is not a published APK never looks like a release and shows the DEV badge (BuildChannel.kt).
// versionCode: VERSION_CODE from CI (the number of commits, so builds of later commits always install
// over earlier ones), else the run number, else 1 for local builds.
val versionFile = rootProject.file("../version.txt")
val appVersionName: String =
    providers.environmentVariable("VERSION_NAME").orNull?.takeIf { it.isNotBlank() }
        ?: (versionFile.takeIf { it.exists() }?.readText()?.trim() ?: "0.0.0").let { base ->
            if ('-' in base) "$base.dev.local" else "$base-dev.local"
        }
val appVersionCode: Int =
    providers.environmentVariable("VERSION_CODE").orNull?.toIntOrNull()
        ?: providers.environmentVariable("GITHUB_RUN_NUMBER").orNull?.toIntOrNull()
        ?: 1

// Dev builds (-PprBuild=true, .github/workflows/dev-build.yml, on demand by a "/build" PR comment): an
// APK with the applicationId suffix ".dev" and launcher label "Saltboard Dev", so it installs next to
// the real app and never sees its data. BuildConfig.DEV_BUILD = true: no update check, no force update
// and no Updates setting (ADR 0012). "/build" makes assembleRelease -PprBuild=true: not debuggable and
// shrunk by R8, so it feels like the real app and `run-as` cannot read its data; "/build debug" makes
// assembleDebug -PprBuild=true, debuggable, for diagnosing problems (docs/glossary.md "Dev build").
// Both are UNSIGNED: the job that runs PR code has no secrets, and a separate trusted job
// (dev-build-sign.yml) signs the APK with the stable dev key, so consecutive dev builds install over
// each other (docs/release-signing.md "Dev key").
val prBuild: Boolean = providers.gradleProperty("prBuild").orNull?.toBoolean() ?: false
val gitSha: String = providers.environmentVariable("GITHUB_SHA").orNull?.take(7) ?: "local"

// Release signing (docs/release-signing.md): the key lives only in GitHub Actions secrets. CI sets these
// four environment variables for the release build; no key and no password is ever committed.
// All four or none: a partial set is a configuration error. With none, the release APK is unsigned
// (local builds); debug builds use the machine's default Android debug key, dev builds (-PprBuild) are
// unsigned and fail to configure if any of the four is set.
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

// Build time (epoch millis, UTC), set once per CI job (nightly, canary, release and dev builds). Read from
// the environment instead of the clock, so it stays the same across configurations: a value that
// changes on every configuration would invalidate the configuration cache and recompile BuildConfig.
// Local builds show 0 (1970) next to the "local" commit.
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

// Garmin model names ("Data from Garmin fenix 8 Solar"), opt-in, see NOTICE:
// opt in with -PfitProductNames=true, only for a local build for a maintainer's own device. Such an APK
// is never released, uploaded as an artifact or shared (FIT Protocol License Agreement §2(c),
// docs/adr/0003-fit-product-names-at-build-time.md), and no workflow sets the property.
// Then generateGarminProductCodes reads the product ids and code names from Garmin's FIT SDK
// (com.garmin:fit, FIT Protocol License Agreement) at build time. Off by default: nothing is
// downloaded, the table is empty and the app shows plain "Data from Garmin". The SDK is never a
// runtime dependency and no table is committed.
val fitProductNames: Boolean =
    providers.gradleProperty("fitProductNames").orNull?.toBoolean() ?: false
val fitSdk: Configuration by configurations.creating {
    isCanBeConsumed = false
    isTransitive = false
}

/**
 * Writes `GarminProductCodes.kt`: `<id>=<CODE_NAME>` lines from the FIT SDK's
 * `com.garmin.fit.GarminProduct` constants, or an empty table when [includeNames] is false. The app
 * names the codes itself (GarminProductNaming).
 */
abstract class GenerateGarminProductCodes : DefaultTask() {
    @get:Input abstract val includeNames: Property<Boolean>

    @get:Input abstract val sdkVersion: Property<String>

    @get:Classpath abstract val sdk: ConfigurableFileCollection

    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    @TaskAction
    fun generate() {
        val include = includeNames.get()
        val rows = if (include) readProducts() else emptyList()
        check(!include || rows.size > 100) { "FIT SDK GarminProduct: only ${rows.size} products" }
        // String constants are limited to 64 KB in a class file: one literal per 300 products.
        val literals = rows.chunked(300).map { chunk ->
            chunk.joinToString("", "        \"", "\",") { (id, code) -> "$id=$code\\n" }
        }
        val table = when {
            literals.isEmpty() -> "\"\""
            else -> literals.joinToString("\n", "listOf(\n", "\n    ).joinToString(\"\")")
        }
        val source = if (include) "com.garmin:fit:${sdkVersion.get()}" else "nothing (flag off)"
        val dir = outputDir.get().asFile.resolve("io/github/saltboard/data/fit")
        dir.deleteRecursively()
        dir.mkdirs()
        dir.resolve("GarminProductCodes.kt").writeText(
            """
            |package io.github.saltboard.data.fit
            |
            |// GENERATED by the Gradle task generateGarminProductCodes from $source.
            |// Not in the source tree, not covered by the Apache License: FIT SDK content is
            |// under Garmin's FIT Protocol License Agreement (NOTICE).
            |internal object GarminProductCodes {
            |    const val INCLUDED: Boolean = $include
            |    val TABLE: String = $table
            |}
            |
            """.trimMargin(),
        )
    }

    /** (id, constant name) of every `public static final int` in `GarminProduct` except INVALID. */
    private fun readProducts(): List<Pair<Int, String>> {
        val urls = sdk.files.map { it.toURI().toURL() }.toTypedArray()
        val code = Regex("[A-Z0-9_]+")
        return URLClassLoader(urls, null).use { loader ->
            loader.loadClass("com.garmin.fit.GarminProduct").fields
                .filter {
                    Modifier.isStatic(it.modifiers) &&
                        Modifier.isFinal(it.modifiers) &&
                        it.type == Int::class.javaPrimitiveType &&
                        it.name != "INVALID" &&
                        code.matches(it.name)
                }
                .map { it.getInt(null) to it.name }
                .sortedBy { it.first }
        }
    }
}

val generateGarminProductCodes =
    tasks.register<GenerateGarminProductCodes>("generateGarminProductCodes") {
        includeNames.set(fitProductNames)
        sdkVersion.set(libs.versions.garminFit)
        if (fitProductNames) sdk.from(fitSdk)
        outputDir.set(layout.buildDirectory.dir("generated/garminProducts/kotlin"))
    }

androidComponents {
    onVariants { variant ->
        val sources = variant.sources.kotlin ?: variant.sources.java
        checkNotNull(sources) { "no Kotlin/Java sources for ${variant.name}" }
            .addGeneratedSourceDirectory(
                generateGarminProductCodes,
                GenerateGarminProductCodes::outputDir,
            )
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
        // Android 12+ (ADR 0009): dynamic colour, RenderEffect blur and the splash screen are all API 31.
        // Anything newer needs a version check; Android Lint's NewApi (never baselined, ci.yml) guards it.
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
        // Build time as epoch milliseconds (UTC); Settings → About shows it in the phone's time zone.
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
        // en-rXA (long accented text) and ar-rXB (right-to-left) are the debug pseudo-locales. aapt2
        // compares scripts: "zh" (implied Hans) keeps values-b+zh+Hans and zh-rCN; "b+zh+Hant" keeps
        // values-b+zh+Hant and the libraries' zh-rTW/zh-rHK strings (CjkResourcesTest checks both).
        // "pt" keeps values-b+pt+BR (Portugal falls back to it) and the libraries' pt-rPT strings.
        // "in" is Android's legacy resource code for Indonesian (id): values-in, in the app and in
        // the libraries.
        localeFilters += listOf(
            "en", "pl", "ar", "ru", "de", "es", "fr", "zh", "b+zh+Hant", "ja", "pt", "in",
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
            // Default Android debug key (per machine / per CI run) for local debug builds. Dev builds
            // (-PprBuild) are never updates of the release app: own applicationId suffix, and no signing
            // config here, so the APK comes out unsigned (app-debug-unsigned.apk) and only the trusted
            // dev-build-sign.yml job signs it with the dev key.
            // Pseudo-locales en-XA and ar-XB (docs/ux-i18n.md 6): Developer options → Languages.
            isPseudoLocalesEnabled = true
            if (prBuild) {
                signingConfig = null
            }
        }
        getByName("release") {
            // Nightly and stable releases ship this build: not debuggable, no HTTP logging
            // (BuildConfig.DEBUG = false). Signed with the release key from the Actions secrets, unsigned
            // without it (docs/release-signing.md). R8 shrinks code and resources;
            // keep rules and why: proguard-rules.pro. The mapping file is a CI
            // artifact, to read stack traces from the phone.
            // With -PprBuild this is the default dev build: the same build with the ".dev" id and label,
            // unsigned (the release signing config never exists then, see privateSigning).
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
        // Lint runs as its own CI check (`gradle lintRelease`, .github/workflows/ci.yml), not inside
        // assembleRelease. Accepted existing issues are listed in the baseline; every new warning
        // fails. The baseline is created by the first run (AGP writes it and fails once).
        checkReleaseBuilds = false
        baseline = file("lint-baseline.xml")
        warningsAsErrors = true
        abortOnError = true
        // "A newer version is available" checks would fail PRs whenever a library releases; Dependabot
        // handles versions.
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

    // Build time only (generateGarminProductCodes, -PfitProductNames=true): never in the APK.
    fitSdk(libs.garmin.fit)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    // Share-image previews (SharePreviewRenderTest): the real ShareCard rendered on the JVM with
    // Robolectric's native graphics. Test classpath only, nothing ships (code-quality-tooling.md 6).
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
}

// The share-image previews render 85 full-size PNGs, and the RTL previews render every chart in the
// ar-XB pseudo-locale: only on request (`gradle :app:testDebugUnitTest --tests '*SharePreviewRenderTest*'
// -PsharePreviews`, the "Share previews" and "RTL previews" workflows), never in the normal unit-test run.
tasks.withType<Test>().configureEach {
    if (project.hasProperty("sharePreviews")) {
        systemProperty(
            "sharePreviews.out",
            layout.buildDirectory.dir("share-previews").get().asFile.path,
        )
        systemProperty("robolectric.graphicsMode", "NATIVE")
        systemProperty("robolectric.pixelCopyRenderMode", "hardware")
        maxHeapSize = "4g"
    } else {
        exclude("**/SharePreviewRenderTest*", "**/RtlPreviewRenderTest*")
    }
}

// Line coverage of the JVM unit tests (Kover runs testDebugUnitTest itself). Measured only, no gate yet:
// docs/code-quality-tooling.md section 2 and 4.
kover {
    reports {
        filters {
            excludes {
                // UI is not unit-tested (no instrumented tests in CI); logic lives in models/ViewModels.
                annotatedBy(
                    "androidx.compose.runtime.Composable",
                    "androidx.compose.ui.tooling.preview.Preview",
                )
                classes(
                    "*.BuildConfig",
                    "*.R",
                    "*.R\$*",
                    "*ComposableSingletons*",
                    // Generated tables and art (tools/, design/).
                    "io.github.saltboard.data.fit.GarminProductCodes*",
                    "io.github.saltboard.core.ui.vibe.ComparisonIcons*",
                    "io.github.saltboard.core.ui.vibe.CrossedBoardsIcon*",
                    "io.github.saltboard.core.ui.vibe.MetricIcons*",
                    "io.github.saltboard.core.ui.vibe.SportArtData*",
                    "io.github.saltboard.core.ui.vibe.SurfSceneData*",
                )
                packages("io.github.saltboard.core.ui.theme")
            }
        }
    }
}

// Builds run only in CI: print why a unit test failed (message and stack trace) in the job log.
tasks.withType<Test>().configureEach {
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}
