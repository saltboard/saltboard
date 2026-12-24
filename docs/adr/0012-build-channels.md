# 0012. Build channels

**Status:** Accepted

**Date:** 2026-12-10

## Context

Testers want new code sooner than a release; maintainers want to try a pull request on a phone. Building and
publishing on every event costs Actions minutes and clutters the releases page, and a build of a fork's code must
never get the signing key or a write token. Terms: [glossary](../glossary.md).

## Decision

| Channel | When | Version | Where | Kept |
|---|---|---|---|---|
| Stable | release PR merged by the maintainer (release-please) | `X.Y.Z-beta.N` before 1.0.0, then `X.Y.Z` | release `vX.Y.Z[-beta.N]`, *Latest* (betas of a later major: pre-release) | forever |
| Nightly | 23:00 UTC if `main` changed since the last nightly; on demand | `<build>.nightly.<YYYYMMDD>[.N]` | pre-release `nightly/<version>` + moving `nightly-latest` | forever |
| Canary | every push to `main` | `<build>.canary.<run>` | moving pre-release `canary` + artifact | latest only; artifact 90 days |
| Dev | `/build` comment on a PR by a repository admin | `<build>.dev.pr<N>.<k>` | workflow artifact, link in a PR comment | 90 days; never a release |

`<build>.` stands for what `tools/next-version.sh --build` puts before the suffix ([ADR 0010](0010-beta-until-1-0.md)):
`X.Y.Z-beta.<N-1>.` when the next release is the beta `X.Y.Z-beta.N` (`0.1.0-beta.1.nightly.20261207`), `X.Y.Z-`
when it is the stable `X.Y.Z` (`1.1.0-nightly.20261207`). Every build sorts between the last release and the next.

- Stable, nightly and canary are release builds signed with the one release key (environment `release`), so a
  phone can move between them; dev builds are release-like builds that are not debuggable (`/build debug`: the debuggable variant, for
  diagnosing problems) with the applicationId suffix `.dev` ("Saltboard Dev"), signed with a separate
  stable **dev key** (environment `dev`), so consecutive dev builds install over each other and never over the
  real app. Both keys exist only as Actions secrets (`android/docs/release-signing.md`).
- Signed builds start from scratch: stable, nightly and canary use no shared cache (`cache-mode: none`), so what is
  signed depends only on the reviewed commit and on dependencies with verified checksums. The job that signs dev
  builds uses none either. A CI check keeps the rule (`tools/check-workflow-caches.py`).
- The moving nightly pointer is `nightly-latest`, not `nightly`: git cannot hold a tag `nightly` next to
  `nightly/…` tags.
- Dev builds keep PR code and the dev key apart: `dev-build-command.yml` (`issue_comment`,
  never checks out code) accepts `/build` only from repository **admins** (permission `admin` through the
  collaborators API; write and maintain are not enough, because the build is signed) and pins the PR head commit;
  `dev-build.yml` (`workflow_dispatch`) builds exactly that commit with `contents: read`, no secrets and a
  Gradle cache it can only read (`cache-mode: read`), and uploads an **unsigned** APK as an intermediate artifact;
  `dev-build-sign.yml`
  (`workflow_run`, no checkout at all) checks that the run was started by `/build` on the default branch, takes
  the PR, build number and SHA from the run name, verifies the APK (package `.dev`, versionName, unsigned, debuggable only for `/build debug`),
  signs it with `apksigner` (v2 + v3) in environment `dev`, and posts the link from a separate job without
  secrets. CI (`ci.yml`) still builds
  and tests every PR, without publishing an APK.
- **App.** Settings → Updates is the update channel: Off (default) / Stable / Nightly / Canary, each also offering
  newer stable releases (before 1.0.0 the newest beta is the stable release, ADR 0010). Nightly reads the newest
  `nightly/*` (`/releases?per_page=10`, which also has the betas of a later major), Canary the `canary` release
  (its version is in the title) and `/releases/latest`. A build of another channel made after the same release
  counts as older, so switching from Nightly to Canary offers the canary although `canary` sorts below
  `nightly`. The top bars show the channel as a badge (DEV, CANARY, NIGHTLY, BETA; none on a stable release). **Dev builds** (`BuildConfig.DEV_BUILD`) make no update request at all: no update check, no force
  update (a test build must never be blocked or nag), and the setting is hidden.

## Consequences

- A signed build downloads its dependencies and compiles everything, which takes a few minutes longer.
- No nightly on quiet days; canary costs one signed build per merge; dev builds cost minutes only when asked.
- Android installs only a higher `versionCode` (number of commits): a canary can replace a nightly of an older
  commit, but going back from a canary to an older nightly needs the next nightly or a reinstall.
- The canary title format is an interface of the app (`GitHubReleases.kt`); change both together.
