#!/bin/sh
# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

# Writes the SHA-256 checksums of every plugin and library the CI and release builds resolve into
# android/gradle/verification-metadata.xml (Gradle dependency verification, CONTRIBUTING.md "Dependency
# verification"), without building anything: the build, release runtime, test, lint, detekt, Kover and Robolectric
# classpaths. "resolveDependencies" (tools/resolve-dependencies.init.gradle) downloads every configuration of every
# project and fails when a file is missing, so a run that succeeds has them all; build-logic's come with its jar, which
# every run builds. Only dependencies that a plugin declares while its task runs need that task: ktlint (the Spotless
# tasks, which format into build/ and accept findings) and aapt2 (processDebugResources). If "Android" still fails for
# an artifact that this script did not add, a plugin declares it in the same way: add the task that needs it below.
# Gradle only adds entries: existing ones and the <configuration> block stay as they are. Verification is off during
# this run, so review the diff before committing it. The "Dependency verification" job of ci.yml runs this script with
# an empty Gradle User Home.
# Usage (repo root, Gradle 9.6.1, JDK 21, Android SDK): tools/write-verification-metadata.sh [<Gradle arguments>]
set -eu
cd "$(dirname "$0")/../android"

gradle --no-daemon --no-build-cache --continue --init-script ../tools/resolve-dependencies.init.gradle \
  --write-verification-metadata sha256 \
  resolveDependencies spotlessKotlin spotlessKotlinGradle :app:processDebugResources "$@"
