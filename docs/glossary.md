# Glossary

Terms used in this repository's docs, workflows and issues. Build channels are decided in
[ADR 0012](adr/0012-build-channels.md); versions in [CONTRIBUTING.md](../CONTRIBUTING.md#versioning).

## Builds and versions

| Term | Meaning |
|---|---|
| **Stable** | The newest release made by release-please when the maintainer merges the release PR, marked *Latest* on GitHub Releases: a beta `vX.Y.Z-beta.N` before 1.0.0, then `vX.Y.Z`. Signed with the release key. What most people should install. |
| **Beta** | Every release before 1.0.0, and the releases of a later major's beta cycle (`2.0.0-beta.1`): features, screens and settings may change a lot between them. Version `X.Y.Z-beta.N` (SemVer pre-release), starting at `0.1.0-beta.1`; each release bumps `N`; the owner starts a new line (`0.2.0-beta.1`) or cuts 1.0.0 with `release-as`. Before 1.0.0 a beta is a normal GitHub release marked *Latest*; after it, a pre-release ([ADR 0010](adr/0010-beta-until-1-0.md)). |
| **Next version** | The version the next release will get (`tools/next-version.sh`): `release-as` if set and not yet released, else after a beta the next beta number, else the latest `vX.Y.Z` bumped by the Conventional Commits since it. |
| **Build version** | The version of a nightly, canary or dev build (`tools/next-version.sh --build <suffix>`), between the last release and the next: `0.1.0-beta.1.nightly.20261207` after `v0.1.0-beta.1` (`beta.0` before the first beta), `1.1.0-nightly.20261207` before a `1.1.0`. |
| **Channel badge** | The tag beside the settings on Me and in the top bars of Login, the settings and an activity, from the version name: "DEV", "CANARY", "NIGHTLY", "BETA", none on a stable release (`BuildChannel.kt`). Local builds (`<version.txt>.dev.local`) and dev builds show "DEV"; the QA screenshots job shows the badge of the version in `version.txt`. |
| **Nightly** | A signed release build made **once a night** (23:00 UTC) from `main`, only if `main` changed since the last nightly. Version `<build>.nightly.<YYYYMMDD>` (UTC date; another one on the same day gets `.2`, `.3`…; see *Build version*). Each is kept as a pre-release with the tag `nightly/<version>` (history); the moving pre-release `nightly-latest` always holds the newest one (`Saltboard-nightly.apk`). |
| **Canary** | A signed release build made on **every push to `main`**. Version `<build>.canary.<run>`. Only the newest exists: the one moving pre-release `canary` (tag `canary`, `Saltboard-canary.apk`) is replaced each time, plus a workflow artifact kept 90 days. The most likely to be broken. |
| **Dev build** | A build of a pull request signed with the *dev key*, made **only on request**: a repository admin comments `/build` on the PR. By default it is a release-like build that is **not debuggable** (R8, fast, data unreadable with `run-as`); `/build debug` makes the **debuggable** variant for diagnosing problems. Version `<build>.dev.pr<N>.<k>` (`k` = 1, 2, 3… per PR). Installs as a separate app, **Saltboard Dev** (`io.github.saltboard.dev`), never checks for updates, is never blocked by a force update, and is **never** a GitHub release: only a workflow artifact (90 days) linked in a PR comment. |
| **Pre-release** | A GitHub release marked "pre-release": never shown as *Latest*. Nightlies, the canary and the betas of a later major are pre-releases; betas before 1.0.0 are not. In SemVer, the part after `-` (`0.1.0-beta.2`, `1.1.0-nightly.20261207`); a pre-release of X sorts below X, and a longer pre-release above its start (`0.1.0-beta.1 < 0.1.0-beta.1.nightly.20261207 < 0.1.0-beta.2`). |
| **Artifact** | A file a workflow run keeps for a limited time (here 90 days), downloadable as a zip by anyone signed in to GitHub. Canary and dev APKs are artifacts; artifacts are not releases. |
| **Release notes** | The text of a GitHub release. Stable and beta releases: the changelog from release-please (`CHANGELOG.md`). Nightlies and the canary: the version, the commit, the APK and signing certificate SHA-256, and the changes since the previous build of the same channel (the previous `nightly/*` release; the commit of the `canary` release being replaced), from the Conventional Commit subjects (`tools/build-changes.sh`): breaking changes first, then Features, Bug fixes, Performance and Reverts with a line per commit and a link to its pull request, then the other types (docs, CI, …) folded into one line. Without a previous build: the last 20 commits. |
| **SemVer** | [Semantic Versioning 2.0.0](https://semver.org/): `MAJOR.MINOR.PATCH[-PRERELEASE]`. The app compares versions by its precedence rules (`SemVer.kt`). |
| **Release key** | The one private signing key of stable, nightly and canary builds; only in GitHub Actions secrets ([release-signing.md](../android/docs/release-signing.md)). The same key lets a phone switch between them without reinstalling. Dev builds use the *dev key*. |
| **Dev key** | The second private signing key, only for dev builds: a stable key in the Actions secrets of the environment `dev`, so each dev build installs over the previous one. The job that builds PR code never sees it; a separate job that runs no PR code signs the finished APK ([release-signing.md](../android/docs/release-signing.md#dev-key)). Not backed up: if lost, a new one is generated and dev builds are reinstalled once. Local builds use the developer's own debug key. |

## Updates

| Term | Meaning |
|---|---|
| **Update channel** | The app's optional update check, Settings → Updates: **Off** (default), **Stable**, **Nightly** or **Canary**. Each channel also offers newer stable releases. At most one GitHub request a day, no identifiers ([PRIVACY.md](../PRIVACY.md#updates)). Dev builds have no such setting. |
| **Force update** | `app-versions.json` at the repository root ([app-versions.md](app-versions.md)): below `minimum` the app shows a blocking "Update required" screen; below `recommended` a dismissible banner. Always on (except in dev builds), read at most once a day ([ADR 0011](adr/0011-force-update-and-update-check.md)). |
| **minimum / recommended** | The two versions in `app-versions.json`. Set only to a version that has been **released**: its own nightlies and canaries compare below it. |

## Process

| Term | Meaning |
|---|---|
| **Conventional Commits** | Commit and PR title format `type(scope)!: description` ([conventionalcommits.org](https://www.conventionalcommits.org/en/v1.0.0/)); it decides the next version. Checked in CI. |
| **Squash merge** | The only merge method: a PR becomes one commit on `main` whose message is the PR title. |
| **release-please** | The tool that keeps a release PR with the version bump and `CHANGELOG.md`; merging it tags `vX.Y.Z[-beta.N]` and creates the release (`.github/workflows/release.yml`). Runs in prerelease mode (`-beta.N`) until 1.0.0. |
| **ADR** | Architecture Decision Record: one short page per decision in [docs/adr/](adr/README.md). |
| **Baseline** | The list of Android Lint and detekt findings that existed when the tool was added; they do not fail CI, every new finding does. Never add to it to silence a new finding. |
| **Rulesets** | GitHub branch and tag rules: no direct pushes to `main`, required checks, squash only ([public-repo-setup.md](public-repo-setup.md)). |
| **Personal API key** | The key each user gets from Garmin for the Personal API and enters in the app; Saltboard has no server and no shared key ([ADR 0002](adr/0002-own-key-personal-api.md)). |
