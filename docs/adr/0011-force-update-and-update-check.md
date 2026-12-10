# 0011. Force update and update check

**Status:** Accepted

**Date:** 2026-12-10

## Context

Saltboard is installed from GitHub Releases, so no store can stop a broken or unsafe version. If a release mishandles the
key or hammers Garmin's API, there must be a way to make it stop, without a server and without tracking (ADR 0007).
Some people also want to hear about new versions; others want no network request beyond Garmin.

## Decision

- **Force update, always on.** `app-versions.json` at the repository root (schema: `docs/app-versions.md`) names a
  `minimum` and a `recommended` version per platform and an update page per distribution channel. On app start (in the
  foreground, no WorkManager) the app fetches it from `raw.githubusercontent.com` **at most once per 24 h** (a failed
  try again after an hour), with 3 s connect and read timeouts, no cookies, no redirects and only the User-Agent
  `Saltboard-Android/<version>`. The last good file is kept in DataStore, so the decision holds offline. Below
  `minimum`: a blocking "Update required" screen (button to the channel page, "Why?" to the release notes; no other way
  in). Below `recommended`: a banner on Today, dismissed per recommended version. **Any failure** (network, HTTP
  status, malformed JSON, wrong schema, unknown channel) is ignored and the app works normally.
- **Versions compare by SemVer 2.0.0.** A pre-release of X sorts **below** X: `1.1.0-nightly.5 < 1.1.0`. Builds sort
  between the last release and the next one (ADR 0010): after `v0.1.0-beta.1` a nightly is
  `0.1.0-beta.1.nightly.N` (above beta.1, below beta.2); after `v1.0.0` it is `1.1.0-nightly.N`. Consequence:
  raising `minimum` to `0.1.0-beta.2` also blocks the builds made after beta.1; set `minimum` only to a **released**
  version, and those users update to the release or to a later build (`0.1.0-beta.2.nightly.N`). A version name that is not
  SemVer is never blocked. Dev builds never check at all ([ADR 0012](0012-build-channels.md)).
- **Update check, opt-in.** Settings → Updates (the update channel): **Off** (default) / Stable / Nightly / Canary
  ([ADR 0012](0012-build-channels.md)). When on, once a day on app start the app asks `api.github.com`
  (`/releases/latest` for Stable, `/releases?per_page=10` for Nightly, `/releases/tags/canary` and `/releases/latest`
  for Canary; unauthenticated, no identifiers) and shows a "Version X available" card on Today, never a
  notification. The card opens the release page: no in-app download or install, so no `REQUEST_INSTALL_PACKAGES` (a
  possible later option, with its own review).
- **Channels.** `BuildConfig.UPDATE_CHANNEL` (Gradle property `distributionChannel`, default `github`; `play` and
  `fdroid` later, possibly as flavours). Only `github` builds offer the update check: Play and F-Droid update the app
  themselves. A channel missing from `app-versions.json` is never blocked. Channel URLs must be https on
  `github.com`, `play.google.com` or `f-droid.org`.

## Consequences

- Two GitHub hosts on the allowlist; GitHub sees the IP address, time and User-Agent (`PRIVACY.md`, "Updates").
- Raising `minimum` is an emergency procedure by pull request (`docs/public-repo-setup.md`, the `release` skill); a
  wrong `minimum` locks users out until fixed, so it is never set above the newest released version.
- The JSON schema only grows: fields are never renamed or removed, unknown fields are ignored.
