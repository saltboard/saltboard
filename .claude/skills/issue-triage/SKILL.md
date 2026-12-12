---
name: issue-triage
description: Review the open GitHub issues of saltboard/saltboard on demand ("let's review the issues"). Finds duplicates and near-duplicates, clusters by area, checks each issue against the product rules (privacy/no tracking, read-only Garmin companion), proposes labels with a reason, and a ranked shortlist of status-accepted candidates. Presents everything to the owner; applies labels, comments and closings only after the owner agrees.
---

# Issue triage (Saltboard)

Triage is a **proposal for the owner**. Nothing on GitHub changes until the owner has agreed to it in this
conversation. All labels, comments and titles are written in English. Labels: `.github/labels.yml`.

## 1. Collect

```sh
gh issue list --repo saltboard/saltboard --state open --limit 300 \
  --json number,title,body,labels,author,createdAt,updatedAt,comments,reactionGroups > /tmp/issues.json
gh issue list --repo saltboard/saltboard --state closed --limit 300 --json number,title,labels,stateReason \
  > /tmp/issues-closed.json
```

Focus on `status: needs triage` first, then everything without a `status:` label, then stale
`status: in progress` (no activity for 30 days) and `status: blocked` (is the blocker gone?).

## 2. Analyse

- **Duplicates and near-duplicates**: compare titles and bodies (same screen, same metric, same symptom,
  same request in other words), also against closed issues. Name the original (oldest or most complete).
- **Already fixed?** For each open issue, check whether `main` already fixes it: search merged pull requests
  and commits for the symptom or feature, then read the current code to confirm.

  ```sh
  gh pr list --repo saltboard/saltboard --state merged --limit 50 --search "<symptom or feature words>"
  git log origin/main --oneline -i --grep "<symptom or feature words>"
  git tag --contains <merge commit>    # first stable release or nightly/* that has it (else: only in canary)
  ```

  If it is fixed, propose closing it with `resolution: already fixed` and the PR, the release that has it
  (`vX.Y.Z`) or, before a release, the nightly version (`X.Y.Z-nightly.YYYYMMDD`) or the canary.
- **Clusters** by area: Today, Week/Month, metric details, activities/maps, sleep, share, settings/auth, i18n,
  accessibility, performance, build/CI, docs.
- **Product rules** (`AGENTS.md`), for each feature request:
  - privacy: would it collect, send or track anything? new host, permission, SDK? → `resolution: wontfix`
    unless it can be done fully on the device;
  - read-only Garmin companion: writing to Garmin, device management, coaching, social → `wontfix`;
  - Personal API: is the data available at all? If not → `status: blocked` or `wontfix`;
  - health wording: needs the panel (`.claude/agents/sports-physician.md`, `sleep-specialist.md`)?
- **Quality of the report**: bugs without version/steps → ask for them (`status: needs triage` stays);
  issues containing a key, token or personal data → **flag first**: the owner edits/hides it at once.
- **Security reports in public issues**: move to a private advisory (SECURITY.md); propose hiding the issue.

## 3. Propose

Present one table, then the shortlist:

| # | Title | Cluster | Proposed labels (type / priority / status / resolution) | Action | Reason (one line) |
|---|---|---|---|---|---|
| 42 | Sleep score missing on Sundays | sleep | `type: bug`, `priority: high`, `status: accepted` | keep | reproducible, many reactions |
| 57 | Add Strava upload | — | `type: feature`, `resolution: wontfix` | close | writes to another service; read-only companion |
| 64 | Crash when opening a swim | activities | `type: bug`, `resolution: already fixed` | close, fixed in #63 | #63 merged, in v0.3.1 |
| 61 | Same as #42 | sleep | `resolution: duplicate` | close as duplicate of #42 | same symptom and version |

**Shortlist for `status: accepted`** (ranked: user impact × reach ÷ effort; bugs before features; privacy and
data correctness first), at most 10, each with one line why and a rough size (S/M/L). Mark good candidates
for `good first issue` / `help wanted`.

Ask the owner to accept, change or reject each row ("accept all", "accept except #57", …).

## 4. Apply (only after the owner agrees)

For each agreed row:

```sh
gh issue edit <n> --add-label "type: bug,priority: high,status: accepted" --remove-label "status: needs triage"
gh issue comment <n> --body "Triaged: <reason>."                       # short, friendly, English
gh issue close <n> --reason "not planned" --comment "<why, with the rule or the duplicate #>"
gh issue close <n> --reason "not planned" --comment "Duplicate of #42."   # plus label resolution: duplicate
gh issue edit <n> --add-label "resolution: already fixed"
gh issue close <n> --reason completed --comment "Already fixed in #63 (released in 0.3.1)."
#   before a release: "Already fixed in #63 (available in nightly 0.4.0-nightly.20261207)."
#   no comment carries a link to an AI agent session (AGENTS.md, "No AI session links")
```

Report what was changed (issue numbers and labels). Never close an issue the owner did not agree to close.
