# Contributing to Saltboard

Thanks for helping! Saltboard is a small, privacy-first app; these rules keep it that way. Everything in the
repository is written in **English**: code, comments, commit messages, issues, pull requests and labels.

By contributing you agree that your contribution is licensed under the [Apache License 2.0](LICENSE) and that
you follow the [Code of Conduct](CODE_OF_CONDUCT.md).

## Before you start: issues

- Search existing issues first; comment on a match instead of opening a duplicate.
- Use the templates (bug report, feature request, translation mistake). Never attach your Personal API key,
  access tokens, real health data, GPS tracks or activity ids; redact screenshots.
- New issues get `status: needs triage`. A maintainer triages them (see labels below). **Work starts only on
  issues labelled `status: accepted`**: comment that you want to take one, so it can be marked
  `status: in progress`.
- Feature ideas are checked against the product rules ([AGENTS.md](AGENTS.md)): Saltboard is a read-only
  companion to Garmin Connect (no writing to the Garmin account, no coaching, no social), collects nothing.

### Labels

| Group | Labels | Meaning |
|---|---|---|
| Status | `status: needs triage`, `status: accepted`, `status: in progress`, `status: blocked` | where the issue is in the workflow (issues only) |
| Priority | `priority: high`, `priority: medium`, `priority: low` | set during triage |
| Type | `type: bug`, `type: feature`, `type: docs`, `type: chore`, `type: question` | what kind of work |
| Resolution | `resolution: invalid`, `resolution: duplicate`, `resolution: wontfix`, `resolution: already fixed` | why an issue was closed without a new change |
| Other | `good first issue`, `help wanted`, `needs owner check`, `qa`, `idea` | newcomer-friendly; maintainers want help; the owner is asked to check something on a phone that no pull request's "Owner check" section covers; a QA issue that collects the Owner check items of a batch of pull requests (see Pull requests); an idea for later (not scheduled) |

`status:` labels are for issues only, never for pull requests: a pull request, a Dependabot update included, is
decided by its review. A closed issue carries no `status:` label: the `issue-status-labels.yml` workflow removes
them when the issue is closed and sets `status: needs triage` when it is reopened. "Done" is the closed state with
reason *completed*.

The full list with colours is [.github/labels.yml](.github/labels.yml).

## Pull requests

1. Fork, create a branch from `main`, keep the change focused (one topic per PR).
2. Fill in the PR template: **Problem → Solution → Diagram → Tests → Screenshots → Owner check → Checklist**,
   and link the issue with `Closes #<issue>` so it closes when the PR is merged.
   Problem, Solution, Tests and Checklist are required. Diagram (mermaid), Screenshots and Owner check are
   optional: a section with nothing to show is deleted, heading included, instead of filled with "None".
   UI changes need screenshots (light and dark; synthetic data only).
   In the checklist a ticked box means done. An item that does not apply is not a checkbox (neither ticked
   nor unticked): it goes into a collapsed `<details><summary>Not applicable (N)</summary>` list under the
   checklist, one line each with the reason (pattern in the template). A merged PR has no unticked checklist
   box: every item is either done or listed as not applicable.
   A change that needs a look on a phone lists what to look at as a checklist in the **Owner check** section:
   first what a QA render can show (with its Publish evidence settings), then what needs a phone. The owner
   builds and checks it after merge, and a problem found becomes a new issue that links the PR.
   These items stay in the PR. When the owner asks for a **QA issue** for a batch of issues (label `qa`, title
   `QA: <batch>`; one per batch, opened by the owner or on the owner's instruction), and only then, items that merged
   QA evidence shows are ticked in the PR, and the other open items of each PR in the batch move to the QA issue
   after its merge: they are copied under `### #<PR> (<issues>: <short summary>)`, ticked in the PR, and a PR
   comment says where they are. The owner ticks an item once it is confirmed on a phone; an item that cannot be
   checked is ticked with a short reason, and the open items of a reverted PR are void (its heading says so). The
   QA issue closes as completed when every item is ticked or void. Details: [AGENTS.md](AGENTS.md), Workflow.
3. The **PR title is the commit message** (we squash-merge), so it must follow
   [Conventional Commits](https://www.conventionalcommits.org/en/v1.0.0/):
   `type(scope)!: description` in the imperative, types `feat` `fix` `docs` `style` `refactor` `perf` `test`
   `build` `ci` `chore` `revert`; scope is the area (`today`, `sleep`, `share`, `i18n`, `auth`, `ci`, …);
   `!` marks a breaking change. Examples: `feat(today): add weight card`, `fix(auth): keep the key after a
   429`. Commit messages inside the branch should follow the same format (CI checks both).
   Commit messages, trailers, PR titles and descriptions, issues and comments never contain a link to an AI
   agent session (such as `claude.ai/code/session_…`); a generic attribution line without such a link is fine.
4. CI must be green. Workflows from forks run only after a maintainer approves them.
5. A maintainer reviews every PR with the `pr-review` checklist (`.claude/skills/pr-review/SKILL.md`), which always
   includes the security audit and the licence audit, each full or as a quick check by what the PR touches.
   Only **squash merge** is enabled; the branch is deleted afterwards.
   The squash commit is the PR title only, with GitHub's PR number appended and an empty body, so every
   commit on `main` is one Conventional Commit such as `feat(today): add weight card (#123)`, linked to its
   PR (and in the changelog). Merging from the CLI or API must give the same result:
   `gh pr merge <n> --squash --subject "<PR title> (#<n>)" --body ""`.

Releases and the changelog are automated by release-please from the merged commit titles (see Versioning).

## Correcting a translation

All text is made by AI and may contain mistakes: English, the original text, is written with AI, and every other
language is translated by AI from it. Each translated string file says "Translated with AI" in its header comment,
and the app says so in Settings → Language in every language ("Written with AI" in English;
[docs/ux-i18n.md](docs/ux-i18n.md) §1). Anyone can report or fix a mistake, in English or a translation:

- **Report** a mistake with the [translation mistake](https://github.com/saltboard/saltboard/issues/new?template=translation_mistake.yml)
  form (the app's Settings → Language → Report a text mistake, or Report a translation mistake in a translation,
  opens it with the language and version filled in). Write the suggested text in the language itself. Small fixes
  need nothing more.
- **Fix it yourself** with a pull request (`fix(i18n): …`): find the key in `android/app/src/main/res/values/` (the
  English text, where an English mistake is fixed) and change the same key in `values-<lang>/` (`values-pl/`,
  `values-b+zh+Hant/`, …). Keep the placeholders (`%1$s`, `%2$d`) and every plural form, keep the RIGHT-TO-LEFT
  MARK at the start of Arabic strings that have one, and respect the length notes in the translator comments (rings,
  chips, tab labels). The file's "Translated with AI" header comment stays (`StringResourcesTest` checks it).

## README and its translations

The first part of [README.md](README.md), up to the marker comment, is for people who use the app. Every shipped language
has the same part in `docs/readme/README.<tag>.md` (BCP 47 tag, so Indonesian is `id`), followed by a link to the English
README for everything else. A pull request that changes this part changes every translation too: the same headings,
paragraphs, list items, table rows, links and images, with the terms of the app in that language
(`android/app/src/main/res/values-<lang>/`). `tools/check-readmes.py` compares them and checks the language line of every
file; whether a text says the same is for the review. A translation has one line per paragraph, because Chinese and
Japanese would show a line break as a space. The screenshots, the same in every language and each a link to its own file
(the script checks it), are described in [docs/screenshots/README.md](docs/screenshots/README.md); the workflow **README
screenshots** makes them again and opens a pull request.

## Versioning

Saltboard follows [Semantic Versioning](https://semver.org/). Every release before 1.0.0 is a **beta**: it may change
drastically between releases (features, screens, settings), and its version says so with a SemVer pre-release
suffix: the first public release is **`0.1.0-beta.1`** ([ADR 0010](docs/adr/0010-beta-until-1-0.md)).

release-please runs in prerelease mode (`release-please-config.json`: `"versioning": "prerelease"`,
`"prerelease": true`, `"prerelease-type": "beta"`). The maintainer releases by merging the release PR.

| Situation | Next release |
|---|---|
| a beta cycle (`0.1.0-beta.1`), any `feat`, `fix`, `perf` or breaking change | next beta number: `0.1.0-beta.2` |
| a new beta line (maintainer: `"release-as": "0.2.0-beta.1"`) | `0.2.0-beta.1`, then `0.2.0-beta.2`… |
| **1.0.0** (maintainer: `"release-as": "1.0.0"`, `"prerelease": false`) | `1.0.0` |
| after 1.0.0: `feat` / `fix`, `perf` / breaking change (`type!:`, `BREAKING CHANGE:`) | minor / patch / major |
| a 2.0 beta cycle (maintainer: `"prerelease": true`, `"release-as": "2.0.0-beta.1"`) | `2.0.0-beta.1`, `2.0.0-beta.2`… |
| anything else (`docs`, `chore`, …) | no release on its own |

`release-as` is removed in a follow-up PR once its release exists. Beta lines always start at `X.Y.0-beta.1`.
1.0.0 comes when community feedback says the app is ready.

Nightly, canary and dev builds sort **between the last release and the next one**:
`tools/next-version.sh` prints the next release (latest `vX.Y.Z[-beta.N]` tag, `release-as`, the Conventional
Commits since the tag; no tag yet: `version.txt`), and `tools/next-version.sh --build <suffix>` the build version.
After `v0.1.0-beta.1`: nightly `0.1.0-beta.1.nightly.20261207` (a second one that day: `….20261207.2`), canary
`0.1.0-beta.1.canary.57`, dev build `0.1.0-beta.1.dev.pr12.3`, all above beta.1 and below beta.2. After `v1.0.0`
with a `feat`: `1.1.0-nightly.20261207`, `1.1.0-canary.57`. Its tests: `tools/test-next-version.sh`. The app's
channel badge (DEV, CANARY, NIGHTLY, BETA, none on a stable release) comes from the version name.

## Builds

Build channels ([ADR 0012](docs/adr/0012-build-channels.md); terms in the [glossary](docs/glossary.md)):

| Channel | Built | Published |
|---|---|---|
| Stable | when the release-please PR is merged (`release.yml`) | release `vX.Y.Z`, marked *Latest* |
| Nightly | 23:00 UTC, only if `main` changed since the last nightly (`nightly.yml`; also "Run workflow") | pre-release `nightly/<version>` (kept) and the moving `nightly-latest` |
| Canary | every push to `main` (`canary.yml`) | the one moving pre-release `canary` (replaced each time) and a 90-day artifact |
| Dev | on request: comment **`/build`** on a PR (repository admins only) | a 90-day artifact linked in a PR comment; never a release |

**Dev builds**: `/build` builds the PR's current head; `/build <sha>` builds only if that commit is still the head.
By default a dev build is **not debuggable** and built like a release (R8, `assembleRelease -PprBuild=true`), so it
feels like the real app and its data cannot be read with `adb shell run-as`. `/build debug` (or `/build debug <sha>`)
makes the **debuggable** variant (`assembleDebug -PprBuild=true`: slower, readable stack traces, pseudo-locales) for
diagnosing a problem; with USB debugging on, its cache and stored key can be read, so use it only when needed. The
PR comment marks it "(debuggable)".
Only repository **admins** can start one (a dev build signs the PR's code, so an admin reads the PR first); anyone
else's `/build` gets a "confused" reaction and nothing runs. The APK is the **Saltboard Dev** app
(`io.github.saltboard.dev`), which installs next to the real app, never checks for updates and is never blocked by a
force update. It is signed with the stable **dev key**, so a newer dev build installs over an older one. The build
runs the PR's code with a read-only token and no secrets and produces an unsigned APK; a separate job that never runs
PR code signs it (`dev-build-command.yml` → `dev-build.yml` → `dev-build-sign.yml`). Your own local builds
(`gradle assembleDebug`) use your machine's debug key; `-PprBuild=true` builds are unsigned. CI (`ci.yml`) builds and tests every PR
without publishing an APK.

## Build from source

JDK 21, Android SDK with API 37, Gradle 9.6.1 (no wrapper jar is committed; Android Studio or a local Gradle
works):

```sh
git clone https://github.com/saltboard/saltboard.git
cd saltboard/android
gradle spotlessCheck testDebugUnitTest assembleDebug
adb install app/build/outputs/apk/debug/app-debug.apk
```

Debug builds are signed with your machine's debug key. Release signing: [android/docs/release-signing.md](android/docs/release-signing.md).

## QA screenshots

To see a screen in many languages, font sizes, themes and settings without a phone, run the **QA screenshots**
workflow: **Actions** → **QA screenshots** → **Run workflow**. Choose the screen, a synthetic data set, the state
(loaded, loading, failed, offline, 429, cold start), app settings as `key=value` (any real preference key, e.g.
`use_translucent_bars=off, units=imperial`) and phone settings (`font_scale=1.0,2.0 screen=360x800 theme=light,dark`);
languages default to every shipped one. The run renders the real app on the JVM with made-up data only, never your
own.

- **The zip**: the artifact `qa-screenshots-<run id>` at the bottom of the run's page (kept 14 days); one lossless WebP per
  language × font scale × window × theme, named by its choices. The job summary lists the inputs, or says which
  input was wrong and what is allowed.
- **The share image**: the screen `share-image` renders it at its real size in chosen sports, styles, formats,
  backgrounds and scene settings, e.g. `share_sport=run, share_style=sunset.night, share_format=all`
  ([Share image](android/docs/qa-screenshots.md#share-image)).
- **QA evidence for a PR or an issue** goes to the QA media repository, through an evidence PR that is
  reviewed and squash merged there; comments link to its `main`. That run is started in the media repository, which
  calls the render of this repository (`.github/workflows/qa-render.yml`); which repository it is and how its review
  flow works: [android/docs/qa-screenshots.md, "Destinations"](android/docs/qa-screenshots.md#destinations).

A new or changed screen, app setting or data state must work in this job in the same PR; `QaJobInStepTest` and
`QaWorkflowTest` check it.

Every input, data set, state, the callable render's inputs and the known limits (no map on the JVM, one window without
scrolling): [android/docs/qa-screenshots.md](android/docs/qa-screenshots.md).

## Rules for code

- **Privacy and security are non-negotiable**: no analytics, telemetry, ads, crash reporting or tracking SDKs;
  no new network host, permission or dependency without a reason in the PR (CI checks an allowlist:
  `privacy/`, how to request an entry: `privacy/README.md`). Details: [AGENTS.md](AGENTS.md), [PRIVACY.md](PRIVACY.md).
- **Feels instant**: screens show cached data at once, card by card, and refresh in the background without
  blanking; a slow or failing request holds only its own card; screens prefetch what the user is likely to
  open next through `PrefetchRules`; placeholders keep the layout stable; nothing blocks the UI on the network
  ([android/docs/architecture.md](android/docs/architecture.md) §3 "Per-card loading", §10).
- **Tests**: new features and bug fixes come with unit tests (a bug fix gets a regression test). Fixtures are
  **synthetic** (`fixtures/`, `android/app/src/test/resources/fixtures/`), never a capture of real data.
- **KDoc** on every public/internal declaration that is not self-evident (why, units, ranges).
- **One version of everything, no dead code**: replaced assets, screens and code paths are deleted in the same PR
  (git keeps the history); only a user-facing option may offer two variants. Unused code, strings, flags and
  migrations for data that can no longer exist are removed.
- **Design**: Android follows Material 3 Expressive ([android/docs/design.md](android/docs/design.md));
  experimental M3E APIs only through `core/ui/components/SaltboardExpressive.kt` and `core/ui/theme/TypeRoles.kt`.
- **i18n**: all UI text in `res/values*/strings*.xml`; every new string gets a translation in every shipped
  language in the same PR (translated by AI, like every translation); numbers, dates and units
  through `core/ui/Format` ([docs/ux-i18n.md](docs/ux-i18n.md)). Right-to-left (Arabic) must work.
- **Accessibility**: TalkBack labels, 200 % font, contrast, touch targets of at least 48 dp.
- **Licences**: a new library, font, icon set or data file is added to `NOTICE` and the in-app licence screen
  in the same PR.

## Licence headers

Every file carries [REUSE](https://reuse.software) licence information. Files that can hold a comment start
with two SPDX lines, after a shebang (`#!`) or an XML declaration if there is one, in the file's comment
syntax (`//` Kotlin and build scripts, `#` Python, shell, YAML, TOML and properties, `<!-- -->` XML):

<!-- REUSE-IgnoreStart -->
```kotlin
// SPDX-FileCopyrightText: <year> Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0
```
<!-- REUSE-IgnoreEnd -->

- `<year>` is the **year the file was created**, a single year: a file you add today gets the current year, and the
  year never changes when the file is edited, moved or copied (a copy keeps the year of the file it copies). No
  ranges and no yearly updates; existing headers are never mass-edited, so files from 2026 keep 2026. This is the
  convention of Chromium and Go and the stricter reading of [Google's copyright notice
  guidance](https://opensource.google/docs/copyright/) (adding the current year as a range is optional there;
  Saltboard never does). Contributors are covered by "the Saltboard contributors"; git history records who wrote
  what.
- CI checks it ("SPDX years", `tools/check-spdx-years.sh`): every own copyright line has a single year from 2026
  (the project's start) to the current year, and a file a pull request adds has a year from the year the pull
  request was opened; a file git sees as moved or copied keeps its year. Spotless puts the current year into a new
  Kotlin file and keeps an existing year.
- Files that cannot hold a comment (Markdown, JSON, SVG, PNG, the FIT fixture zips, `privacy/*.txt`) are
  covered by [REUSE.toml](REUSE.toml). Third-party files (the Roboto Flex font, the bundled licence texts) are
  annotated there with their own copyright and licence; licence texts are in `LICENSES/` (`LICENSE` stays for
  GitHub). A new third-party file gets an annotation there as well as an entry in `NOTICE`. An own annotation
  carries the year it was added; a file matched by an existing pattern shares that annotation's year.
- Generated files get the header from their generator (`tools/`, `design/`): edit the generator, not the
  output. A generator writes the year its output was first generated, so regenerating never changes it.
  Generated Kotlin lives in `android/app/src/generated/kotlin`.
- Kotlin and Gradle scripts: `gradle spotlessApply` adds a missing header, `gradle spotlessCheck` fails
  without it. Everything else: `reuse lint` (CI, "Repository checks").

## Checks and how to run them locally

CI runs all of these on every pull request (`.github/workflows/ci.yml`; Conventional Commits in `commits.yml`). The
Gradle checks run in parallel jobs: **Android lint** (style, detekt, Android Lint), **Android build** (debug APK, runtime
dependency and merged manifest allowlist) and three parts of **Android tests** (unit tests; on `main` with coverage). The
required **Android** check passes only when all of them succeed and every test class ran in exactly one part; its job
summary adds up the tests of all parts. Which class runs where follows from its name, so a new test needs nothing more
than a name that ends in `Test`. The Gradle project is `android/`; there is no Gradle wrapper jar, use Gradle 9.6.1 (or Android
Studio) and JDK 21.

| Check | Command (from `android/` unless noted) | Fix |
|---|---|---|
| **Before a push**: Kotlin style, licence headers and detekt in changed files, without Gradle | repo root: `tools/check-style.sh [<base> \| --all]` (tests: `tools/test-check-style.sh`) | apply the printed diff or fix the finding |
| Kotlin style and licence headers (ktlint via Spotless) | `gradle spotlessCheck` | `gradle spotlessApply` |
| What TalkBack reads ([spoken-transcripts.md](android/docs/spoken-transcripts.md)) | `gradle :app:testDebugUnitTest --tests '*SpokenTranscripts*' -Pcoverage=false` | the same with `-PwriteSpokenTranscripts` |
| Unit tests + coverage | `gradle testDebugUnitTest` (faster without coverage: `-Pcoverage=false`; one part of CI's three: `-PtestPart=2/3`; coverage report: `gradle koverHtmlReportDebug`) | |
| Test summary script | repo root: `tools/test-summarize-tests.py` | |
| Android Lint | `gradle lintRelease` (report: `app/build/reports/lint-results-release.html`) | fix the issue; existing issues are in `app/lint-baseline.xml` |
| detekt (static analysis) | `gradle detekt` (config `config/detekt/detekt.yml`, baseline `config/detekt/baseline.xml`) | fix the finding; regenerate the baseline only for a reviewed reason: `gradle detektBaseline` |
| Build | `gradle assembleDebug` | a Kotlin warning fails it, except a deprecation: `android/docs/code-quality-tooling.md` 1.2 |
| Licence headers (REUSE) | repo root: `reuse lint` (`pip install reuse`) | add the SPDX header, or an annotation in `REUSE.toml` ([Licence headers](#licence-headers)) |
| SPDX years | repo root: `tools/check-spdx-years.sh [<base> [<first year for new files>]]` (tests: `tools/test-check-spdx-years.sh`) | a single year: the file's creation year ([Licence headers](#licence-headers)) |
| Workflows (actionlint) | repo root: `actionlint` | |
| YAML (yamllint) | repo root: `yamllint .github` (config `.yamllint.yml`) | |
| Workflow caches | repo root: `tools/check-workflow-caches.py` (tests: `tools/test-check-workflow-caches.py`; both need PyYAML, which comes with yamllint) | a workflow with an environment or a secret: `cache-mode: none` for every job and no cache in any step; a job that checks out another commit: `cache-mode: read` or `none`; every job that builds: its row in the table ([rules](docs/ci-cache.md)) |
| ADR dates | repo root: `grep -LE '^\*\*Date:\*\* [0-9]{4}-[0-9]{2}-[0-9]{2}$' docs/adr/[0-9]*.md` (lists ADRs without a date) | add the date line ([template](docs/adr/README.md)) |
| Markdown (markdownlint) | repo root: `npx markdownlint-cli2 "**/*.md"` (config `.markdownlint-cli2.yaml`) | `--fix` |
| README translations | repo root: `tools/check-readmes.py` (tests: `tools/test-check-readmes.py`) | change every file in `docs/readme/` with README.md ([README and its translations](#readme-and-its-translations)) |
| README screenshots scripts | repo root: `python3 docs/screenshots/test_update.py`, `python3 docs/screenshots/test_changes.py`, `python3 docs/screenshots/test_publish.py` | |
| Next-version script | repo root: `tools/test-next-version.sh` | |
| Release-notes changes script | repo root: `tools/test-build-changes.sh` | |
| QA render commit check | repo root: `tools/test-qa-render-commit-check.sh` | |
| QA render dependency store | repo root: `python3 tools/test-qa-render-store.py` | |
| QA render WebP images | repo root: `python3 tools/test-qa-render-webp.py` | |
| Focused tests script | repo root: `tools/test-run-focused-tests.py` | |
| Conventional Commits check | repo root: `tools/test-commits-check.sh` | |
| Dependency verification | repo root: `tools/check-verification-metadata.py` (tests: `tools/test-check-verification-metadata.sh`, `python3 tools/test-dependency-changes.py`) | commit the checksums ([Dependency verification](#dependency-verification)) |
| Network hosts, dependencies, permissions and manifest components | repo root: `tools/check-allowlist.sh` (hosts; CI adds dependencies and the merged manifests; tests: `tools/test-check-allowlist.sh`) | add to `privacy/` only with a privacy review ([privacy/README.md](privacy/README.md)) |

The unit tests run in up to four processes; with less than 16 GB of memory, use `gradle --max-workers=2` or
`org.gradle.workers.max=2` in `~/.gradle/gradle.properties`.

`tools/check-style.sh` needs only git, curl and Java: it downloads ktlint and detekt once from their GitHub
releases, pinned by version and SHA-256, and reports findings in the files changed since `origin/main` in seconds.
It exits with 1 on findings, so it can be a git hook: a `.git/hooks/pre-push` with the two lines `#!/bin/sh` and
`exec tools/check-style.sh`. CI stays the judge. A pull request that updates ktlint or detekt in
`gradle/libs.versions.toml` updates the script's version and SHA-256 too; CI's "Style check script (tests)" fails
until they match.

Lint and detekt use **baselines**: issues that existed when the tool was introduced are listed there and do
not fail the build; every new issue does. Do not add to a baseline to silence a new finding.

### Focused tests

When CI fails in one or a few test classes, check the fix with the **Focused tests** workflow instead of a full CI
run: **Actions** → **Focused tests** → **Run workflow**, choose the branch and name the classes, separated by spaces
or commas. It compiles the app and runs only them, in about three minutes.

- **Names**: `LoginViewModelTest`, some methods `ShareCardModelFormatTest.the*`, or several classes `Qa*Test`; at most 20
  classes. A name that matches no test class fails before the build.
- **Repeat** (1 to 20) runs the tests that many times and reports how often each one failed: for a test that fails
  only now and then.
- The log shows each failure with its stack trace; the job summary lists the failed tests.

```sh
gh workflow run focused-tests.yml --ref <branch> -f classes="LoginViewModelTest TodayPartsTest" -f repeat=5
```

It needs write access; on a fork, run it in the fork's Actions. It is not a required check: push the fix as usual, and
CI, which runs every test, stays the judge. The render tests (RTL previews, QA screenshots) run only
in their own workflows. Locally: `TEST_CLASSES="LoginViewModelTest" tools/run-focused-tests.py`.

## Dependency verification

Every Gradle build checks each plugin and library it downloads, and their POM and Gradle module metadata, against
the SHA-256 checksums in `android/gradle/verification-metadata.xml`
([Gradle dependency verification](https://docs.gradle.org/current/userguide/dependency_verification.html)). An
artifact without an entry, or with a different checksum, fails the build, so a replaced artifact never runs in a
build or ships in the APK while the release key is in the environment. The file covers what CI and the release
builds resolve: plugins, the build, release runtime and test classpaths, Robolectric's Android framework jars
(`android/docs/code-quality-tooling.md` §3), Android Lint, detekt and Spotless.

- **Checksums only, no signatures.** `verify-signatures` stays off: PGP verification needs a key server at build
  time and a maintained keyring, and many Android artifacts are not signed. A checksum pins exactly the bytes that
  were reviewed.
- **Trusted without a checksum**: only `-sources.jar` and `-javadoc.jar`, which Android Studio downloads for
  browsing and no build uses (as Gradle's documentation recommends). Nothing else is trusted by group or name.
- CI's "Dependency verification" repository check (`tools/check-verification-metadata.py`) fails when the file is
  missing, an artifact has no SHA-256, something else is trusted, a setting turns verification off or lenient
  (`--dependency-verification`, `-F`, `org.gradle.dependency.verification`), a build script sets the mode
  (`DependencyVerificationMode`) or a `setup-gradle` step that saves the Gradle cache does not set
  `cache-cleanup: never`.
- **The Gradle cache keeps the metadata files.** Verification checks the cached `.pom` and `.module` files without
  marking them used, so `setup-gradle`'s cache cleanup would delete them and every later job would download them
  again from Maven Central, which answers a burst of such downloads from CI runners with HTTP 429 (#210). Jobs that
  save the cache therefore set `cache-cleanup: never`; Gradle's own cleanup still removes files unused for 30 days.
  `android/gradle.properties` raises Gradle's download retries (6 attempts, 2 to 32 seconds apart) for the
  downloads that remain.

**A pull request that adds or updates a dependency** (also a Dependabot update) fails "Android" until the new
checksums are committed. The **Dependency verification** job of `ci.yml` writes them: on a pull request that can
change the dependencies (`tools/dependency-changes.py`: every file of the Gradle build except comments and test
settings in the build scripts) it runs `tools/write-verification-metadata.sh` with an empty Gradle User Home and,
when the file changes, prints the new entries in its log, uploads the file as the `verification-metadata` artifact
and fails. It also fails when Gradle could not resolve everything, for example after a failed download: run it again
then. The job runs the pull request's code, so its log and artifact are only as trustworthy as that
code: use them for Dependabot and maintainers' pull requests; a contributor commits the checksums from their own
run. Then:

1. Take the file from the artifact into the pull request's branch, outside the working tree first, so that nothing
   else in the artifact lands in the repository:

   ```sh
   gh pr checkout <pr>
   dir=$(mktemp -d)
   gh run download <run id> -n verification-metadata -D "$dir"
   cp "$dir/verification-metadata.xml" android/gradle/verification-metadata.xml
   ```

2. Review the diff (`git diff android/gradle/verification-metadata.xml`), not only the job log: only new
   `<component>` entries for the updated modules and their new transitive dependencies, at the versions the pull
   request asks for; no existing checksum changed or removed and the `<configuration>` block unchanged. Then run
   `tools/check-verification-metadata.py`.
3. Commit and push, and CI runs again:

   ```sh
   git commit -m "build(deps): update dependency checksums" android/gradle/verification-metadata.xml
   git push
   ```

On a Dependabot pull request, Dependabot stops rebasing the branch once someone else has pushed to it; comment
`@dependabot recreate` to start over (the checksums are then committed again). This step stays manual on purpose:
the job runs the pull request's code, so it has a read-only token and never pushes, and a push made with the
workflow token would not start CI again, so automating it would need a long-lived write token.

**Locally** (JDK 21, Gradle 9.6.1, Android SDK), from the repository root: `tools/write-verification-metadata.sh`
adds what the CI and release builds resolve, without building; for a build it does not cover (for example one with
`-PfitProductNames=true`, which resolves the Garmin FIT SDK), run that task with
`gradle --write-verification-metadata sha256 <task>` from `android/`. Gradle only adds entries and keeps the
`<configuration>` block. To drop entries of versions no longer used, delete the `<component>` elements and run the
script again. Review the diff before committing: verification is off while the file is being written.

## Using AI assistants

AI-assisted contributions are welcome. The rules for agents are in [AGENTS.md](AGENTS.md) and
[android/AGENTS.md](android/AGENTS.md); you are responsible for every line you submit, including tests and the absence of
real personal data.
