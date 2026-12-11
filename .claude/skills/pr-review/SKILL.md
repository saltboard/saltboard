---
name: pr-review
description: Code review of a Saltboard pull request, required before every merge. Checks product rules, architecture, tests, i18n, accessibility, Material 3 Expressive, docs and licences, and ALWAYS runs the security-audit and licence-audit skills in PR mode. Ends with an approval (others' PRs) or a "Reviewed" comment (the owner's own PRs), then squash merge with a Conventional Commit title.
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

## 2. Security audit (always)

Run `.claude/skills/security-audit/SKILL.md` in **PR mode** (`security-audit pr <n>`) on every PR, every
time. Its anti-tracking section runs in full. A **Block** verdict (any Critical/High) blocks this review.

## 3. Licence audit (always)

Run `.claude/skills/licence-audit/SKILL.md` in **pull request mode** on every PR, every time, whatever it
touches (a PR without new third-party code, data, fonts or assets is a quick check, not a skipped one).
A missing `NOTICE` or in-app entry for something the PR ships or shows, or a licence incompatible with
Apache-2.0, blocks this review.

## 4. Checklist

Mark each line OK / finding / n.a. in the report.

- **Title and description**: Conventional Commits title (`type(scope)!: description`, imperative, the right
  type; `!` for breaking changes); template sections filled (Problem → Solution → Diagram → Tests →
  Screenshots → Owner check). A UI change, or anything else that needs a look on a phone, lists those checks
  in the "Owner check" section (no separate issue per change). No link to an AI agent session (such as
  `claude.ai/code/session_…`) in the title, description, commit messages or trailers (`AGENTS.md`); a
  generic attribution line without such a link is fine.
- **Product rules**: read-only Garmin companion, attribution "Data from Garmin …" on new data screens/images,
  no coaching/social/device management, no medical claims (ask the panel in `.claude/agents/` when unsure).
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
  the PR says why there are none); 429 cooldown, budgets, metered networks and battery saver are respected;
  no network or disk I/O on the main thread; no redundant fetches (deduplicated against the cache and
  in-flight requests); a unit test covers the new prefetch/caching policy. Every card loads, refreshes and
  fails on its own (`android/docs/architecture.md` §3 "Per-card loading"): no `await` of all parts before the
  first render, no screen-wide skeleton once any card has data, and a unit test shows that a part that never
  returns leaves the other cards rendered.
- **Tests**: new logic has unit tests; a fix has a regression test; fixtures synthetic; tests deterministic
  (no real clock, time zone or locale assumptions); CI green.
- **Style and lint**: Spotless, Android Lint, detekt, actionlint, yamllint, markdownlint green; no new
  baseline entries without a written reason; KDoc on non-obvious declarations.
- **i18n**: no hard-coded UI text; every shipped language has the new keys; numbers/dates/units through
  `Format`; plurals; RTL (start/end, mirrored icons, charts via `PlotSpan`).
- **Accessibility**: content descriptions, chart semantics, 48 dp targets, 200 % font, contrast, colour not
  the only signal.
- **Material 3 Expressive**: M3E components, shapes, motion, typography; experimental APIs only in
  `SaltboardExpressive.kt`; light/dark and dynamic colour; screenshots attached for UI changes.
- **Privacy lists**: a change to `privacy/` (hosts, links, dependencies, denylist) answers the questions in
  `privacy/README.md`; reviewers check what that file lists; nothing is removed from the denylist.
- **Docs**: specs and `PRIVACY.md` updated in the same PR when behaviour, data or hosts change, with its
  `Last updated:` date set to the merge day (UTC); `CHANGELOG.md` untouched (release-please owns it).
- **Licences**: the result of the licence audit (section 3); new third-party components in `NOTICE` and
  `OpenSourceNotices.kt`.

## 5. Outcome

Write one review comment:

```text
Review: <Approve | Changes requested>  (security audit: <Approve | Approve with notes | Block>; licence audit: <OK | findings>)
Findings: <numbered list, most important first, each with file:line and the fix>
Checked: <one line per checklist area>
```

- **Someone else's PR**: `gh pr review <n> --approve --body-file review.md`, or `--request-changes`.
- **The owner's own PR** (GitHub does not allow approving your own PR): `gh pr comment <n> --body-file review.md`
  with the first line `Reviewed: approve` (or `Reviewed: changes requested`).
- Only after an approve / "Reviewed: approve", green CI and resolved conversations: **squash merge** with
  the PR title as the whole commit message, so `main` gets exactly one Conventional Commit
  `type(scope)!: description (#<n>)` (the PR number links the commit to the PR and the changelog):
  `gh pr merge <n> --squash --delete-branch --subject "<PR title> (#<n>)" --body ""` (the repository allows only
  squash merges, default message "Pull request title"). Check the title is a valid Conventional Commit first
  (`!` for breaking changes); fix it with `gh pr edit <n> --title …` before merging.
  Never merge with a Block, a red check or an unresolved security finding.
