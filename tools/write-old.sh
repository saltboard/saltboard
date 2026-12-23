#!/bin/sh
# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

# Writes the SHA-256 checksums of every plugin and library the CI and release builds resolve into
# android/gradle/verification-metadata.xml (Gradle dependency verification, CONTRIBUTING.md "Dependency
# verification"). It runs the tasks of ci.yml and of the release builds, so the build, release runtime, test,
# lint, detekt and Spotless classpaths are all resolved. Gradle only adds entries: existing ones and the
# <configuration> block stay as they are. Verification is off during this run, so review the diff before
# committing it. The "Dependency verification" job of ci.yml runs this script with an empty Gradle User Home.
# Usage (repo root, Gradle 9.6.1, JDK 21, Android SDK): tools/write-verification-metadata.sh [<Gradle arguments>]
set -eu
cd "$(dirname "$0")/../android"

gradle --no-daemon --no-build-cache --continue --write-verification-metadata sha256 \
  spotlessCheck detekt lintRelease koverXmlReportDebug koverHtmlReportDebug assembleDebug assembleRelease "$@"
