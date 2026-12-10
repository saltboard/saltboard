# 0003. Watch model names generated at build time, off in public builds

**Status:** Accepted

**Date:** 2026-12-10

## Context

The attribution "Data from Garmin [device model]" needs the watch's name. The Personal API names no device model; an
activity's FIT file names it only by a product number. The number → name table lives in Garmin's FIT SDK, whose
licence forbids redistributing the SDK or making it subject to an open-source licence (FIT Protocol License Agreement §2(c)/(d)).

## Decision

- No SDK content is committed. The Gradle task `generateGarminProductCodes` reads the names from `com.garmin:fit` at
  build time, only with `-PfitProductNames=true`; the SDK is a build-time dependency and never in the APK.
- The flag is **off by default** and in every public workflow. Without it the table is empty and the attribution reads
  plain "Data from Garmin", which Garmin's brand guidelines allow.
- Saltboard's own naming rules (`GarminProductNaming`: brand prefixes, words to drop, spelling) are in the repository.

## Consequences

- Public APKs show "Data from Garmin" without the model, until Garmin agrees in writing to anything else.
- Whoever enables the flag downloads the SDK and accepts its licence themselves; such builds are for their own device
  only and are never released, uploaded as artifacts (a public repository's workflow artifacts are public) or shared.
  No workflow sets the flag.
- F-Droid metadata must never set `fitProductNames`.
