// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.buildlogic

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalogsExtension

/**
 * Garmin model names ("Data from Garmin fenix 8 Solar"), opt-in, see NOTICE: registers the
 * `fitSdk` configuration and the task `generateGarminProductCodes` ([GenerateGarminProductCodes]).
 * app/build.gradle.kts adds the task's output to every variant's sources.
 *
 * Opt in with -PfitProductNames=true, only for a local build for a maintainer's own device. Such an
 * APK is never released, uploaded as an artifact or shared (FIT Protocol License Agreement §2(c),
 * docs/adr/0003-fit-product-names-at-build-time.md), and no workflow sets the property. Then the
 * task reads the product ids and code names from Garmin's FIT SDK (com.garmin:fit, FIT Protocol
 * License Agreement) at build time. Off by default: nothing is downloaded, the table is empty and
 * the app shows plain "Data from Garmin". The SDK is never a runtime dependency and no table is
 * committed.
 */
class GarminProductCodesPlugin : Plugin<Project> {
    override fun apply(project: Project) {
        val fitProductNames =
            project.providers.gradleProperty("fitProductNames").orNull?.toBoolean() ?: false
        val libs = project.extensions.getByType(VersionCatalogsExtension::class.java).named("libs")
        val fitSdk = project.configurations.create("fitSdk") {
            isCanBeConsumed = false
            isTransitive = false
        }
        // Build time only: never in the APK. Declared only with the flag on, so nothing resolves
        // the SDK without it: --write-verification-metadata (tools/write-verification-metadata.sh)
        // resolves every resolvable configuration, not only those the tasks use.
        if (fitProductNames) {
            project.dependencies.add(fitSdk.name, libs.findLibrary("garmin-fit").get())
        }
        project.tasks.register(
            "generateGarminProductCodes",
            GenerateGarminProductCodes::class.java,
        ) {
            includeNames.set(fitProductNames)
            sdkVersion.set(libs.findVersion("garminFit").get().requiredVersion)
            if (fitProductNames) sdk.from(fitSdk)
            outputDir.set(project.layout.buildDirectory.dir("generated/garminProducts/kotlin"))
        }
    }
}
