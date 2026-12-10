# 0010. Betas carry a `-beta.N` suffix until a community-approved 1.0.0

**Status:** Accepted (amended 2026-12-07: SemVer pre-release suffix and the channel badge)

**Date:** 2026-12-10

## Context

Saltboard is young: screens, settings and features still change as people use it. Calling it 1.0 would promise a
stability it does not have. The version itself should say "beta", so the app's badge, the releases page and the
update check all read it from one place.

## Decision

- **Betas carry a SemVer pre-release suffix.** The first public release is **`0.1.0-beta.1`**. release-please runs
  in prerelease mode (`release-please-config.json`: `"versioning": "prerelease"`, `"prerelease": true`,
  `"prerelease-type": "beta"`): each release PR bumps only the beta number (`0.1.0-beta.1` → `0.1.0-beta.2`),
  whatever the commit types. The **maintainer releases** by merging the release PR.
- **A new beta line** (`0.2.0-beta.1`, a milestone) is started by the maintainer with `"release-as": "0.2.0-beta.1"` in
  the config, removed again in a follow-up PR once released. Beta lines always start at `X.Y.0-beta.1`
  (release-please's prerelease strategy only bumps the number while the patch is 0).
- **1.0.0** comes only when community feedback says the app is ready: the maintainer sets `"release-as": "1.0.0"` and
  `"prerelease": false` (keeping `"versioning": "prerelease"`, which then bumps like the default strategy).
  After 1.0.0, `feat` → minor, `fix`/`perf` → patch, breaking → major. A **2.0 beta cycle** starts with
  `"prerelease": true` and `"release-as": "2.0.0-beta.1"`; `2.0.0` ends it like 1.0.0.
- **GitHub release flags** (`release.yml`): release-please creates every beta as a GitHub pre-release; the APK
  job then makes a **0.x** beta a normal release marked **Latest**, so the README "latest" link and the app's
  Stable update channel (`/releases/latest`) find the newest beta. A beta of a later major (`2.0.0-beta.1`) stays
  a pre-release and the last stable release stays Latest; the app offers it on the Nightly channel only.
  Titles: "Saltboard 0.1.0-beta.1", "Saltboard 1.0.0".
- **Builds between releases** (nightly, canary, dev; [ADR 0012](0012-build-channels.md)) get their version from
  `tools/next-version.sh --build`: before a next beta `X.Y.Z-beta.N` they extend the beta before it,
  `X.Y.Z-beta.<N-1>.nightly.<YYYYMMDD>` (`beta.0` before the first beta); before a next stable `X.Y.Z` they are
  `X.Y.Z-nightly.<YYYYMMDD>`. Plain SemVer then orders them between two releases:
  `0.1.0-beta.1 < 0.1.0-beta.1.canary.57 < 0.1.0-beta.1.nightly.20261207 < 0.1.0-beta.2 < … < 1.0.0 <
  1.1.0-canary.5 < 1.1.0-nightly.20270101 < 1.1.0`. A canary and a nightly made after the same release count
  as an update of each other (switching channels, `GitHubReleases.isNewer`); a release is offered only when it is
  newer by SemVer.
- **Channel badge.** The app derives its badge from the version name's pre-release identifiers
  (`core/platform/BuildChannel.kt`): `dev` → "DEV", `canary` → "CANARY", `nightly` → "NIGHTLY" (these win over a
  `beta` before them), any other pre-release (`beta.N`) → "BETA", none → no badge. Dev builds
  (`BuildConfig.DEV_BUILD`) and builds without a CI version (local builds, versionName
  `<version.txt>.dev.local`) show "DEV"; so does a name that is not SemVer. The labels are channel names and stay
  untranslated; their accessibility descriptions are translated. Each channel has its own tonal colour pair of
  the colour scheme (beta tertiary, nightly primary, canary error, dev inverse surface).

## Consequences

- Testers see "BETA" in the app and in the version name of every release before 1.0.0; the stable 1.0.0 shows
  no badge.
- Every release needs the maintainer: merging the release PR, and `release-as` to leave a beta line.
- `app-versions.json` `minimum`/`recommended` may name a beta (`0.1.0-beta.2`); builds after it sort above it.
