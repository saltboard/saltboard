# Saltboard — rules for contributors and AI agents

These rules apply to people and to every AI coding agent (Claude Code, Codex, Copilot, Gemini and others).
`CLAUDE.md` only imports this file.

Saltboard shows a person's **own** Garmin data, read with **their own** Personal API key. Open source
(Apache-2.0), Android; if an iOS app is started, `docs/ios-plan.md` applies. Layout: `docs/repo-structure.md`;
docs index: `docs/README.md`; decisions: `docs/adr/` (a new ADR follows the template in `docs/adr/README.md`,
including its date). Android rules: `android/AGENTS.md`.
Everything is written in **English** (code, docs, commits, issues, PRs, labels).

## Product rules

- **Read-only companion to Garmin Connect**: only `GET` + the token exchange. Never write to the Garmin
  account, manage devices, upload workouts, coach, or add social features; link to Garmin Connect instead.
- **Attribution** "Data from Garmin [device model]" under the title of every data screen, export and shared
  image. No Garmin logo, no implied endorsement; "Unofficial, not affiliated with Garmin" in Login, Settings
  and the README.
- **No guesses about Garmin**: no text says how Garmin, Garmin Connect or a watch rounds, calculates, decides or
  behaves, unless Garmin documents it (the source is named in `docs/`, `docs/health.md` §2.5) or the API's answer
  shows it. An observation is not a source, and the app explains no difference to Garmin Connect: it only says that
  the data comes from Garmin.
- **Respect Garmin's API**: cache first, never refetch a settled day, stop on HTTP 429, prefetch only as
  specified (`android/docs/architecture.md` §10).
- **Feels instant**: every screen shows cached data immediately (cache first, then a background refresh that
  never blanks the screen); each card loads on its own: it shows its cached value or its own placeholder at
  once, updates when its own request returns and shows its own failure, so no screen waits for all its
  requests, a slow or failing request delays or blanks only its own card, and a 429 never holds a card that is
  cached or already loaded (`android/docs/architecture.md` §3 "Per-card loading"); every screen prefetches
  what the user is likely to open next (neighbouring days/weeks/months, the next tab's data, details of
  visible list items when cheap) as defined in `PrefetchRules`, keeps skeletons and placeholders the size of
  the real content (no layout jumps), and never blocks the UI on the network.

## Privacy and security (non-negotiable)

- **No tracking of any kind**: no analytics, telemetry, ads, crash reporting, A/B or attribution SDKs, no
  Google Play services/Firebase, nothing "anonymous". Data stays on the device.
- Network hosts are only `personal.connectapi.garmin.com`, `tiles.openfreemap.org` and, for updates (ADR 0011),
  `raw.githubusercontent.com` (force-update file) and `api.github.com` (opt-in update check)
  (`privacy/hosts.txt`). **The one exception** (ADR 0022): the person's own Garmin profile picture, only while its
  setting is on (off by default), is loaded from the address in Garmin's own activity list, whatever its host, by
  `data/picture` alone, over HTTPS, without credentials and never from a local address. No other request may use it.
  A new host, permission or dependency needs a privacy review and an update
  to `PRIVACY.md` and the lists in `privacy/` in the same PR (`privacy/README.md`). A change to `PRIVACY.md`
  sets its `Last updated:` date to the merge day (UTC).
- Key and token only encrypted with the Android Keystore (AES-256-GCM, StrongBox when available);
  never logged, never in plain storage, URLs, intents, backups or screenshots. Sign-out wipes
  everything; the one exception is joined sessions, which a changed key only sets aside for up to 30 days (ADR 0026).
- No secrets in the repo (keys, tokens, keystores, `local.properties`). Fixtures are synthetic; never commit
  real health data, tracks or activity ids.
- **No AI session links**: never add a link to an AI agent session (such as `claude.ai/code/session_…` or
  another agent's equivalent) to commits, commit trailers, PR titles or descriptions, issues, comments,
  release notes or files; such a link points to a private transcript. A generic attribution line without a link to a session
  (for example "Generated with Claude Code") is fine.

## Quality

- Tests for every feature and bug fix (regression test for a fix); KDoc for non-obvious declarations.
- **QA screenshots stay in step with the app**: a new or changed screen, app setting or data state works in the QA
  screenshots job in the same PR: a screen option, an accepted setting key, synthetic data
  (`android/docs/qa-screenshots.md`). `QaJobInStepTest` and `QaWorkflowTest` fail when a route has no screen in the
  job or a setting is not accepted.
- **Spoken transcripts**: what TalkBack reads on every screen is in `android/app/src/test/spoken/`; a PR that changes it
  commits the new text (`android/docs/spoken-transcripts.md`).
- **One version of everything**: no duplicate or alternative copies of the same asset, icon, screen or code path
  kept "for later" — git history keeps old versions; when something is replaced, delete the old one in the same
  PR. The only exception is a deliberate user-facing option (a setting/toggle offering two variants).
- **No dead code**: unused code, assets, strings, flags and migrations for data that can no longer exist are
  removed.
- Comments and docs explain **what and why** in the present tense, never the history: no "requested by …",
  "owner, <date>", "was … before", quotes from discussions, ticket chatter or iteration names (v4, "round 3").
  History belongs in git, pull requests and issues; link an issue/PR (`#123`) when the reason needs context.
  The one exception is `audits/`, a dated archive of audit reports (`audits/README.md`).
- Style and lint by the tools in CI (Spotless/ktlint, Android Lint, detekt, actionlint, yamllint,
  markdownlint); never hand-format against them. Commands: `CONTRIBUTING.md`.
- UI: **Material 3 Expressive** (`android/docs/design.md`).
- **i18n**: all UI text in resources, every shipped language updated in the same PR, numbers/dates/units
  through the formatter (`docs/ux-i18n.md`), RTL works. **Accessibility**: TalkBack, 200 % font,
  contrast.
- **README in every language**: a change of the README's user part (up to the end marker) updates every translation in
  `docs/readme/` in the same PR (`tools/check-readmes.py`; CONTRIBUTING.md "README and its translations"). Its
  screenshots come from the QA screenshots job (`docs/screenshots/README.md`), never from a phone.
- New third-party components go into `NOTICE` and the in-app licence screen (licence-audit skill).
- Every new file gets the SPDX licence header or, if it cannot hold a comment, an annotation in `REUSE.toml`;
  generated files get it from their generator. The year is the year the file is created (the current year for
  a new file) and never changes when the file is edited, moved or copied: no ranges, no year updates, existing
  headers are never mass-edited. Rules: CONTRIBUTING.md "Licence headers".

## Workflow

- **Every change starts as an issue.** When the owner reports a bug, asks for a fix or proposes a feature,
  open an issue first (English; template; labels from `.github/labels.yml`: one `type:`, a `priority:`, and
  `status: accepted` when the owner asked for it, otherwise `status: needs triage`). Work only on
  `status: accepted` issues; set `status: in progress` when starting. Ideas for later → `idea`. Triage with
  the `issue-triage` skill; the owner decides.
- **Owner check**: a change that needs a look on a phone lists what to look at as a checklist in its PR's
  "Owner check" section: first what a QA render can show (with its Publish evidence settings), then what needs
  a phone. The owner builds and checks it after merge, and every problem found becomes a new
  issue that links the PR (no separate issue per change). A check that no PR covers → an issue labelled
  `needs owner check`.
- **QA issue** (opt-in): by default Owner check items stay in their PR. Only when the owner asks for a QA issue
  for a batch of issues (for example when handing an agent an autonomous batch) does one exist; the owner, or the
  agent on the owner's instruction, opens it at the start of the batch, never an agent unasked. Title
  `QA: <batch>`, label `qa` plus a `type:`, a `priority:` and `status: accepted`, and which issues the batch takes.
  One QA issue per batch; it is the one list of the batch's phone checks. Items that merged QA evidence shows
  (`saltboard-qa-media`) are ticked in the PR. After each merge in the batch (`pr-review` skill) the PR's other
  open items move to the QA issue under `### #<PR> (<issues>: <short summary>)`, are ticked in the PR, and a PR
  comment says `The phone checks are in #<QA issue> under ### #<PR>.` The owner ticks an item once it is
  confirmed on a phone, with a short note where it helps; an item that cannot be checked is ticked with a short
  reason. A reverted PR's heading ends in "reverted in #<revert PR>, open items are void", and the revert PR gets
  its own section. Problems found become new issues that link the PR. The QA issue closes as completed when every
  item is ticked or void; the `release` skill lists open `qa` issues.
- **Lifecycle**: issue → branch `<type>/<issue>-<slug>` → draft PR with `Closes #<issue>` in the description
  (GitHub closes the issue on merge) → review → the owner is happy → squash merge (the branch is deleted
  automatically) → issue closed. If the owner changes their mind, close the PR without merging and close the
  issue as **not planned** with a one-line comment and `resolution: wontfix`; delete the branch.
- **Closed issues** carry no `status:` label (a workflow removes them on close and sets `status: needs triage` on
  reopen); "done" is the closed state with reason *completed*.
- **Pull requests only**, never direct pushes to `main`. Draft PR early, with the PR template's sections in
  order (Problem → Solution → Diagram → Tests → Screenshots → Owner check → Checklist). Problem, Solution,
  Tests and Checklist are required; Diagram, Screenshots and Owner check are optional and left out entirely
  (heading included, never "None") when they have nothing to show.
- **PR checklist**: a ticked box means done; never tick an item that was not done. An item that does not
  apply is not a checkbox (neither ticked nor unticked) but a line with a one-line reason in a collapsed
  `<details><summary>Not applicable (N)</summary>` list under the checklist (pattern in the PR template), so a
  merged PR has no unticked checklist box.
- **Conventional Commits** for commits and PR titles (`type(scope)!: description`); squash merge, PR title = commit
  message, with an empty body (`--body ""` from the CLI or API). Commit messages, trailers, PR text, issues and
  comments carry no AI session links (see Privacy and security).
- **Before every merge**: the `pr-review` skill (which always runs `security-audit` and `licence-audit` in PR
  mode) and green CI. Both audits scale to what the PR touches: the full audit when a changed file or line
  matches a trigger (the lists are kept only in the skills: `security-audit` section 1 Mode A, `licence-audit`
  section 1), otherwise a quick check that is never skipped; the review comment names each audit's level and
  the trigger, or "none matched". The `pr-review` checklist applies its UI and performance lines by the changed
  paths in the same way, reads the diff with the context it needs and leaves lint to CI. Releases and
  whole-project audits always run the full audits.
  No pull request is merged without actually running the skill, whatever its size; a "Reviewed" comment
  only reports the skill's result.
  GitHub does not let anyone approve their own PR: on the owner's PRs (including PRs Claude opens for the
  owner) the review result is posted as a PR comment starting with "Reviewed"; outside contributors' PRs get
  a normal approval or "changes requested".
  High/Critical security findings and missing licence entries block the merge.
- **CI caches**: `docs/ci-cache.md` says which workflow may write, read or not use the cache. A change that loosens a
  cache setting blocks the merge unless the owner agreed to it in the issue (`security-audit` skill, section 2.10).
- **Feature decisions**: for a new feature or a product question, consult the review panel in
  `.claude/agents/` (product, health, legal, design, accessibility, localization, privacy, security); the
  panel decides whether and how it makes sense.
- Releases: release-please + the `release` skill.

## Skills and review panel

Skills are step-by-step procedures in `.claude/skills/<name>/SKILL.md`; agents other than Claude Code read them
as plain instructions.

- `pr-review`: required before every merge; always runs `security-audit` and `licence-audit` in PR mode, each
  full or as a quick check by its trigger list; scales its checklist to the changed paths.
- `security-audit`: whole repository (always full) or a single PR (full when a trigger matches, otherwise a quick
  check); blocks tracking, new hosts, permissions, unreviewed dependencies.
- `licence-audit`: on every pull request through `pr-review` (full when a trigger matches, otherwise a quick
  check) and, always full, before every release.
- `release`: review the release-please PR, write the human summary, verify the signed APK, publish.
- `issue-triage`: review open issues and propose labels; the owner decides.

Whole-project audits (security, licences, legal) follow `audits/README.md`: owner first, findings
become issues, the report is kept as `audits/<type>/YYYY-MM-DD.md`.

Review panel (`.claude/agents/*.md`): specialist viewpoints for deciding whether and how a feature makes
sense: product manager, personal trainer, sports physician, sleep specialist, lawyer, software architect,
UX designer, visual designer, M3 Expressive expert, accessibility expert, localization expert, privacy
expert, security reviewer. Ask the relevant members before building a feature; record the outcome
in the issue.
