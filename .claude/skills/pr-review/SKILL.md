---
name: pr-review
description: Code review of a Saltboard pull request, required before every merge. Checks product rules, architecture, tests, i18n, accessibility, Material 3 Expressive, docs and licences, and ALWAYS runs the security-audit and licence-audit skills in PR mode, full or as a quick check by what the PR touches. Ends with an approval (others' PRs) or a "Reviewed" comment (the owner's own PRs), then squash merge with a Conventional Commit title.
---

# Review a pull request (Saltboard)

Every PR is reviewed with this checklist **before it is merged**, including the owner's own PRs and PRs made
by agents. No exceptions for "small" changes: a small PR is a quick review, not a skipped one.

## 1. Gather

```sh
gh pr view <n> --json title,body,author,labels,files,headRefName,baseRefName,isDraft,statusCheckRollup
gh pr diff <n>
gh pr checks <n>
```

- Read the linked issue: it must be `status: accepted` (or the PR is a chore/fix with an obvious reason).
- Read the specs the PR touches (`docs/`, `android/docs/`) and the rules (`AGENTS.md`, `android/AGENTS.md`).
- **Context**: read the diff, and only the surrounding code needed to judge it (the callers and callees of a
  changed function, the rest of a changed class when it matters). Read whole files or modules only for an
  architecture change (new layers, modules, global state or data flow).
- **Lint is CI's**: Spotless, detekt, Android Lint, actionlint, yamllint, markdownlint, REUSE and the other
  checks run in CI; read their results with `gh pr checks <n>`. Run a linter locally only when its check fails
  and the log does not explain why, or when it cannot run in CI.

## 2. Security audit (always, scaled)

Run `.claude/skills/security-audit/SKILL.md` in **PR mode** (`security-audit pr <n>`) on every PR, every
time. Its Mode A decides the level from the changed files and lines: the **full** audit (anti-tracking section
in full) when a trigger path or line matches, otherwise the **quick check**, which is never skipped. The
trigger lists live only in that skill. Its verdict (**Approve**, **Approve with notes** or **Block**) and level
go on the summary's audit line and its report, starting with the level and the trigger (or "none matched"),
into the full review (section 5); a **Block** (any Critical/High) is a Blocking finding. That includes a change that
loosens a cache setting of CI without the owner's agreement in the issue or without `docs/ci-cache.md` (its section 2.10).

## 3. Licence audit (always, scaled)

Run `.claude/skills/licence-audit/SKILL.md` in **pull request mode** on every PR, every time. Its section 1
decides the level from the changed files and lines: the **full** PR audit when a trigger path or line matches,
otherwise the **quick check**, which states "no dependency or asset changes" with the list of changed files. The
trigger lists live only in that skill. A missing `NOTICE` or in-app entry for something the PR ships or shows,
or a licence incompatible with Apache-2.0, makes its verdict **Block**, a Blocking finding; otherwise it is
**OK**. The verdict and level go on the summary's audit line and its report, starting with the level and the
trigger, into the full review (section 5).

## 4. Checklist

Mark each line OK / finding / n.a. in the **Checked** part of the full review (section 5). Which lines apply
follows from the changed files alone (`gh pr diff <n> --name-only`); a line that does not apply is marked
"n.a." with one phrase ("n.a.: no screens or resources changed"), without investigating further.

Paths below starting with `…/` are under `android/app/src/main/kotlin/io/github/saltboard/`.

| Lines | Apply when a changed file is under | Otherwise |
|---|---|---|
| i18n, Accessibility, Material 3 Expressive (screens, components, resources, formatting) | `android/app/src/<any source set>/res/`, `…/feature/`, `…/navigation/`, `…/core/ui/`, `…/core/units/`, `…/core/time/`, or is `…/MainActivity.kt` | n.a. |
| Performance & caching (data, repositories, wiring, screens and their cards) | `…/data/`, `…/di/`, `…/feature/`, `…/navigation/`, `…/core/ui/` | n.a. |
| All other lines | always | — |

- **Title and description**: Conventional Commits title (`type(scope)!: description`, imperative, the right
  type; `!` for breaking changes); the required template sections present (Problem, Solution, Tests,
  Checklist). The optional ones (Diagram, Screenshots, Owner check) appear only with content: their absence
  is not a finding, an empty one is deleted, and the reviewer never adds one with "None". A UI change, or
  anything else that needs a look on a phone, lists those checks in the "Owner check" section (no separate
  issue per change); a UI change has screenshots. Checklist: a ticked box means done, so the reviewer never
  ticks an item that was not done. An item that does not apply is not a checkbox: the reviewer moves a
  wrongly ticked or unticked n/a item into the collapsed `<details><summary>Not applicable (N)</summary>`
  list under the checklist with a one-line reason and corrects the count (pattern in
  `.github/PULL_REQUEST_TEMPLATE.md`). An unticked box for an item that applies is Blocking until it is done.
  No link to an AI agent session (such as `claude.ai/code/session_…`) in the title, description, commit
  messages or trailers (`AGENTS.md`); a generic attribution line without such a link is fine.
  **Closing keywords**: GitHub closes an issue on merge when a closing keyword (`close`, `closes`, `closed`,
  `fix`, `fixes`, `fixed`, `resolve`, `resolves`, `resolved`, any case, optionally with a colon) stands right
  before an issue reference (`#N`, `owner/repo#N` or an issue URL) anywhere in the description, also inside a
  sentence ("this also fixes #N" closes #N), and in the title too, because the title becomes the squash commit
  on `main`. Only the issues the PR closes follow such a verb (`Closes #<issue>`); every other reference uses
  "Part of #N", "See #N" or "Related to #N", and the sentence around it avoids those verbs right before it. An
  issue closed by the title or description that the PR does not close is Blocking. Check (the grep errs on the
  side of a hit, also through Markdown emphasis; read each hit):

  ```sh
  gh pr view <n> --json title,body --jq '.title + "\n" + .body' | grep -noiE \
    '\b(close[sd]?|fix(e[sd])?|resolve[sd]?)[*_]*(:[[:space:]]*|[[:space:]]+)[*_]*(([[:alnum:]_.-]+/[[:alnum:]_.-]+)?#[0-9]+|https://github\.com/[^[:space:]]+/issues/[0-9]+)'
  gh pr view <n> --json closingIssuesReferences --jq '.closingIssuesReferences[].number'
  ```

- **Product rules**: read-only Garmin companion, attribution "Data from Garmin …" on new data screens/images,
  no coaching/social/device management, no medical claims (ask the panel in `.claude/agents/` when unsure).
- **No guesses about Garmin** (`AGENTS.md`, Product rules): every new app text, comment, doc line, issue and pull
  request text that says how Garmin, Garmin Connect or a watch works names a Garmin source or what the API answers.
- **Comments and docs**: explain what and why in the present tense; no history (who asked, dates, "was … before",
  quotes, iteration/version names) — that belongs in git, the PR or an issue (`#123` link if context helps).
  No link to an AI agent session in comments or files.
- **One version of everything**: no duplicate or alternative copies of the same asset, icon, screen or code
  path kept "for later" (git history keeps old versions); a replaced thing is deleted in the same PR. Only a
  deliberate user-facing option (a setting/toggle offering two variants) may keep two. **No dead code**:
  unused code, assets, strings, flags and migrations for data that can no longer exist are removed.
- **Architecture**: layering (`android/docs/architecture.md`), pure logic out of composables, no new global
  state, cache/429/prefetch rules respected, errors/offline/empty states handled, no dead code.
- **Performance & caching** ("Feels instant", `AGENTS.md`): new screens and features load cache first and
  refresh in the background without blanking; they define their prefetch neighbours in `PrefetchRules` (or
  the PR says why there are none); 429 cooldown, metered networks and battery saver are respected;
  no network or disk I/O on the main thread; no redundant fetches (deduplicated against the cache and
  in-flight requests); a unit test covers the new prefetch/caching policy. Every card loads, refreshes and
  fails on its own (`android/docs/architecture.md` §3 "Per-card loading"): no `await` of all parts before the
  first render, no screen-wide skeleton once any card has data, and a unit test shows that a part that never
  returns leaves the other cards rendered.
- **Tests**: new logic has unit tests; a fix has a regression test; fixtures synthetic; tests deterministic
  (no real clock, time zone or locale assumptions); CI green.
- **Style and lint**: the CI checks for Spotless, Android Lint, detekt, actionlint, yamllint, markdownlint
  green (read from CI, section 1); no new baseline entries without a written reason; KDoc on non-obvious
  declarations.
- **i18n**: no hard-coded UI text; every shipped language has the new keys; numbers/dates/units through
  `Format`; plurals; RTL (start/end, mirrored icons, charts via `PlotSpan`).
- **Accessibility**: content descriptions, chart semantics, 48 dp targets, 200 % font, contrast, colour not
  the only signal. Read the changed lines in `android/app/src/test/spoken/` as what a person hears; a new
  exception of the rules there has a reason (`android/docs/spoken-transcripts.md`).
- **Material 3 Expressive**: M3E components, shapes, motion, typography; experimental APIs only in
  `SaltboardExpressive.kt` and `TypeRoles.kt`; light/dark and dynamic colour; screenshots attached for UI changes.
- **Round ends**: a fully rounded element (button, toggle, pill, bar with round ends) has half circles with "Smooth corners"
  on and off, and one kind of corner through press and selection (`android/docs/design.md` §2.3).
- **Fixed bars**: a bar fixed to the top or bottom edge with content scrolling under it sits in the Scaffold's bar slot on
  the shared translucent band, and the content ends above it; what sticks directly under the top bar joins its band
  through `liftedOntoBar`, never with a second blur (`android/docs/translucent-bars.md` §1).
- **No visual state across navigation**: state that draws one screen's content into shared chrome (the
  translucent bars' backdrop sources and samples, snapshots, `remember` in the shell or outside the
  destination) is keyed to its destination (`LocalTranslucentScope`), so a new screen never shows the previous
  one for a frame (`android/docs/design.md` §11, #117).
- **Privacy lists**: a change to `privacy/` (hosts, links, dependencies, denylist) answers the questions in
  `privacy/README.md`; reviewers check what that file lists; nothing is removed from the denylist.
- **Docs**: specs and `PRIVACY.md` updated in the same PR when behaviour, data or hosts change, with its
  `Last updated:` date set to the merge day (UTC); `CHANGELOG.md` untouched (release-please owns it).
- **README**: a change of the README's user part (before its end marker) says the same in every `docs/readme/` file, in
  the app's terms of that language; CI compares only structure, links and images (`tools/check-readmes.py`). New
  screenshots come from the QA job and show synthetic data (`docs/screenshots/README.md`).
- **Licences**: the result of the licence audit (section 3) and its level; new third-party components in
  `NOTICE` and `OpenSourceNotices.kt`.

## 5. Outcome

Write one review comment with two layers: a short summary the owner reads on a phone without expanding
anything, and the full review for the agent that fixes the code, collapsed in `<details>`. This section is the
only definition of the format; the audits feed it (sections 2 and 3).

### Findings and verdict

Every finding has exactly one label:

- **Blocking**: must change before the merge, however small (a one-line fix that has to happen is Blocking).
  A security **Block** (Critical/High), a licence **Block**, a red CI check and a merge conflict are always
  Blocking findings.
- **Nit**: worth fixing, cheap, does not hold the merge.
- **Note**: no change in this PR (a remark, or a follow-up issue to open).

Every finding of the security and licence audits that needs action appears once in **Findings** with one of
these labels; the audit sections keep the evidence, and security **Info** stays there. A security finding of
severity Medium or Low is Blocking when this PR introduces it or it breaks a rule in `AGENTS.md`; otherwise it
is a Note, and the reviewer opens an issue for it (`status: needs triage`) and links it in the Note.

The verdict follows from the labels alone: **changes requested** if there is at least one Blocking finding,
otherwise **approve**. The counts in the summary are counted from the labels, and each Blocking finding's
title is the plain sentence shown in the summary, so the two layers cannot disagree.

### Template

```markdown
Reviewed: changes requested

Changes requested: 2 blocking, 1 nit.

1. A swipe that starts on a loading card does not scroll the list.
2. Arabic users see the new label in English: the string is missing in that language.

For you: decide whether the Retry button belongs on every card (finding 4).

Security audit: Approve (full, networking changed). Licence audit: OK (quick, no dependency or asset changes). CI: green.

<details>
<summary>Full review of 3d8e0ab</summary>

Head 3d8e0ab, 2 commits behind main. CI: <each check and its result>.

### Findings

1. **Blocking: a swipe that starts on a loading card does not scroll the list.** `<file>:<line>`: <what is wrong>. Fix: <the change>.
2. **Blocking: ...**
3. **Nit: ...**
4. **Note: ...**

### Checked

- Title and description: OK
- ...

### Security audit

<the security-audit PR-mode report>

### Licence audit

<the licence-audit PR-mode report>

</details>
```

The summary, in this order, in plain lines (no headings, code spans, file paths, tables or emoji, and a short
SHA only to name an earlier review: they do not wrap or read well on a phone):

1. `Reviewed: approve` or `Reviewed: changes requested`, alone on the first line.
2. The verdict in words with the counts: `Approved.`, `Approved, 2 nits.` or
   `Changes requested: 1 blocking, 2 nits.` Notes are not counted.
3. Changes requested: one numbered line per Blocking finding, in at most 20 words, saying what goes wrong
   for the user (or, if nothing is user-facing, what the project risks: "A regression in the 429 stop would
   go unnoticed: no test covers it."), with the same number as in the full review. At most three; then
   "And 2 more blocking in the full review."
4. `For you:` only when the owner has to act: a decision only they can make, a draft to mark ready, a
   follow-up issue to agree on, a check to add to the Owner check section. Leave it out otherwise.
5. The audit line, with the verdict words of the audits and, in brackets, each audit's level and its reason
   in a few plain words (the trigger's area, not its path):
   `Security audit: <Approve | Approve with notes | Block> (<full, reason | quick, no trigger>). Licence
   audit: <OK | Block> (<full, reason | quick, no dependency or asset changes>). CI: <green | red | running>.`
   The exact trigger path or line is in the audit's report in the full review.

The full review sits in one `<details>` block (never nested) whose `<summary>` is plain text with the short
head SHA (`Full review of 3d8e0ab`; backticks and bold do not render there). Inside, `###` headings in this
order, leaving out the empty ones: **Findings** (Blocking first, then Nits, then Notes; each with its label,
file:line and the fix), **Earlier findings** (re-reviews), **Decisions** (the assessment of the team's
choices), **Checked** (one line per checklist area of section 4), **Security audit**, **Licence audit**. The
head SHA, how far the branch is behind `main` and the CI checks go on the first line inside `<details>`, not
in the summary.

GitHub renders the markdown inside `<details>` only with a blank line after `</summary>`, and text right
after `</details>` only with a blank line before it: keep the blank lines of the template. An attribution
footer goes after `</details>`, with a blank line before its `---`.

### Re-reviews and follow-ups

- A re-review after fixes uses the same template. The verdict line adds what happened to the earlier Blocking
  findings and Nits (`Approved. All 4 earlier findings fixed.`, `Changes requested: 1 blocking (new). 3 of 4
  earlier findings fixed.`; Notes are not counted), and **Earlier findings** lists each one as fixed or not,
  verified on the new head. Refer to an earlier finding as "finding 2 of the review of 3d8e0ab", never "#2"
  (GitHub links that to issue 2).
- When the earlier review approved and the new commits only fix its Nits, the follow-up is the summary alone,
  without `<details>`: `Reviewed: approve`, then `Approved. Nits 1 and 2 of the review of 3d8e0ab are fixed.`
  and the audit line. The audits still run on the new head, at the level its changes decide; their verdicts and levels go on the
  audit line. The same
  short form fits an approved branch updated from `main` without conflicts: `Approved. Updated from main, no
  conflicts.`

### Posting

- **The owner's own PR** (GitHub does not allow approving your own PR): `gh pr comment <n> --body-file review.md`.
- **Someone else's PR**: `gh pr review <n> --approve --body-file review.md`, or `--request-changes`; the
  review state carries the verdict, so the body starts at the verdict line (no `Reviewed:` line).

### Merge

- Only after an approve / "Reviewed: approve" on the current head, green CI, resolved conversations, no
  unticked box in the description's Checklist section and with the PR out of draft: **squash merge** with
  the PR title as the whole commit message, so `main` gets exactly one Conventional Commit
  `type(scope)!: description (#<n>)` (the PR number links the commit to the PR and the changelog):
  `gh pr merge <n> --squash --delete-branch --subject "<PR title> (#<n>)" --body ""` (the repository allows only
  squash merges, default message "Pull request title"). Check the title is a valid Conventional Commit first
  (`!` for breaking changes); fix it with `gh pr edit <n> --title …` before merging.
  Never merge with a Blocking finding or a red check. Open Nits do not hold the merge: the author
  fixes them first or answers on the PR why not.

### After the merge: QA issue

By default the Owner check items stay in the PR and nothing more happens. Only when the PR belongs to a batch
for which the owner asked for a QA issue (the open issue labelled `qa` of that batch; `AGENTS.md`, Workflow),
and its "Owner check" section has open items:

1. Tick the items that merged QA evidence shows (`saltboard-qa-media`) in the PR; they do not move.
2. Copy the other open items into the QA issue body, as unticked boxes, under
   `### #<PR> (<issues>: <short summary>)`.
3. Tick those items in the PR description's "Owner check" section (the Checklist section is not touched).
4. Comment on the PR: `The phone checks are in #<QA issue> under ### #<PR>.`
5. A revert PR: end the reverted PR's heading in the QA issue with "reverted in #<revert PR>, open items are
   void", and give the revert PR its own section with what to check.

The owner ticks an item once it is confirmed on a phone; an item that cannot be checked is ticked with a short
reason. The QA issue closes as completed when every item is ticked or void. A problem the owner finds becomes a
new issue that links the PR.
