---
name: release
description: Release a new Saltboard version. Reviews the release-please pull request, writes a short human summary on top of the generated changelog, merges it, verifies the signed APK produced by the release workflow (signature fingerprint, checksum, version) and publishes the GitHub release. Use when the owner says "release a new version" or a release-please PR is open.
---

# Release a new version (Saltboard)

Versions and `CHANGELOG.md` come from release-please (`.github/workflows/release.yml`), which keeps a release
PR (`chore(main): release x.y.z`, label `autorelease: pending`) up to date with every merge to `main`.

## 1. Check that a release makes sense

```sh
gh pr list --label "autorelease: pending" --json number,title,url
gh pr view <n> --json body,files
gh run list --workflow nightly.yml --branch main --limit 3
gh run list --workflow canary.yml --branch main --limit 3
gh issue list --label "type: bug" --state open --limit 200 --json number,title,body
```

- The latest nightly built from `main` is green (it runs only on nights when `main` changed; "Run workflow"
  builds one now), the canary of the release PR's base commit is green, and the owner has used a nightly or
  canary on a phone. Build channels: `docs/glossary.md`.
- Open bugs that link a PR of this release (for example a problem found in its Owner check) are listed for the
  owner, who decides whether they block the release.
- The PRs of this release whose "Owner check" section still has unticked boxes (`- [ ]`; read each body with
  `gh pr view <n> --json body`) are listed for the owner with those boxes; the owner decides.
- Open `qa` issues (`gh issue list --label qa --state open --json number,title,body`) are listed for the
  owner with their unticked boxes as unchecked work (not the void items of a reverted PR): the Owner check items of a PR in a QA batch are checked
  there and are already ticked in the PR (`AGENTS.md`, Workflow).
- No open `priority: high` bug that this release should include.
- Run `security-audit` in **repo mode** unless `audits/security/` has a report dated after the last stable
  release, and `licence-audit` in **whole-app mode** unless `audits/licences/` has a report dated after the
  last stable release and no dependency changed since. A Block stops the release.

## 2. Review the release PR

- The version bump matches `CONTRIBUTING.md`, "Versioning": in a beta cycle (prerelease mode) every release
  only bumps the beta number (`0.1.0-beta.1` → `0.1.0-beta.2`); after 1.0 (prerelease off) `feat` → minor,
  `fix`/`perf` → patch, `!` → major. Never hand-edit the version file; a new beta line (`0.2.0-beta.1`),
  1.0.0 and a `2.0.0-beta.1` cycle are the owner's `release-as` decisions.
- **Every release before 1.0.0 is a beta** (`docs/adr/0010-beta-until-1-0.md`): `X.Y.Z-beta.N`, titled
  "Saltboard X.Y.Z-beta.N"; the release workflow makes a 0.x beta a normal release marked *Latest*. Never
  propose 1.0.0: the owner cuts it (`release-as: 1.0.0`, `prerelease: false` in `release-please-config.json`)
  once community feedback says the app is ready.
- The first release is 0.1.0-beta.1, forced by `release-as: 0.1.0-beta.1`; remove `release-as` right after it,
  or every release stays 0.1.0-beta.1.
- The generated changelog lists user-visible changes; internal noise (`chore`, `ci`, `test`) is hidden.

## 3. Add the human summary

Edit the release PR so the new `CHANGELOG.md` section starts with 2-5 plain-language sentences for users
(what is new, what is fixed, anything they must do, e.g. "sign in again"), above the generated list. Keep it
honest and short; no marketing. Same text goes to the GitHub release notes. If `PRIVACY.md` changed since the
last release in a way that affects what data is handled, the summary names that change and links `PRIVACY.md`.
The summary and the release notes carry no link to an AI agent session (`AGENTS.md`, "No AI session links").

## 4. Merge and verify

1. Review the release PR with the `pr-review` skill, then squash merge it. release-please tags `vX.Y.Z` and
   creates the GitHub release; the release workflow builds and signs the APK in the `release` environment.
2. Verify the attached APK before announcing it:

   ```sh
   gh release download vX.Y.Z --pattern '*.apk' --dir /tmp/saltboard-release
   apksigner verify --print-certs /tmp/saltboard-release/Saltboard-X.Y.Z.apk | grep 'SHA-256'
   gh variable get SIGNING_CERT_SHA256        # must match (colons/case aside)
   sha256sum /tmp/saltboard-release/Saltboard-X.Y.Z.apk   # must match the checksum in the release notes
   aapt2 dump badging /tmp/saltboard-release/Saltboard-X.Y.Z.apk | head -1   # package io.github.saltboard, versionName X.Y.Z
   ```

   Any mismatch: delete the release assets, do not announce, investigate (the workflow also checks the
   fingerprint and fails on a mismatch).
3. Check the release: title "Saltboard X.Y.Z (beta)" while 0.x, human summary, changelog, SHA-256 of the
   APK, certificate fingerprint, "Unofficial, not affiliated with Garmin".
4. Make sure the release is marked **Latest** (not pre-release) and the `nightly-latest` and `canary`
   pre-releases are untouched. The canary built from the release commit may still be named `X.Y.Z-canary.N`
   (it ran while the tag was created); the app offers the stable release over it, and the next canary is
   `X.Y.(Z+1)-canary.N`.

## 5. After the release

- **Recommended / minimum version** (`app-versions.json`, ADR 0011): if this release fixes something everyone should
  get, raise `recommended` to it in a follow-up PR (a dismissible banner on Today). If an older version is harmful
  (data loss, key handling, hammering Garmin's API), raise `minimum` instead: the emergency procedure in
  `docs/public-repo-setup.md` section 8. Never above this released version.

- Close the issues fixed in this release that are still open; comment the version on open `needs owner check`
  issues whose check this release contains.
- Note anything that went wrong in an issue labelled `type: chore`.
