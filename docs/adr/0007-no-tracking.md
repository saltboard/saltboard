# 0007. No tracking of any kind

**Status:** Accepted

**Date:** 2026-12-10

## Context

Saltboard shows health data. Users install it because it keeps that data on their phone. Analytics, crash reporting
or ad SDKs would send identifiers or usage data to third parties, need consent flows and a privacy policy that covers
them, and would undermine the reason the app exists.

## Decision

- No analytics, telemetry, ads, crash reporting, A/B testing or attribution SDKs, no Google Play services or Firebase,
  nothing "anonymous".
- Network hosts are only `personal.connectapi.garmin.com` and `tiles.openfreemap.org` (`privacy/hosts.txt`),
  plus GitHub for updates ([ADR 0011](0011-force-update-and-update-check.md)): `raw.githubusercontent.com` (the
  force-update file, once a day) and `api.github.com` (the update check, off by default). Neither sends an identifier.
  The one exception is the own Garmin profile picture, off by default
  ([ADR 0022](0022-own-profile-picture-from-an-open-host.md)).
  A new host, permission or dependency needs a privacy review and updates to `PRIVACY.md` and the allowlist in the
  same PR.
- CI (`tools/check-allowlist.sh`) and the `security-audit` skill block violations.

## Consequences

- Bugs are found through issues and the maintainers' own devices, not crash dashboards.
- Usage numbers are unknown; product decisions rely on issues and the review panel (`.claude/agents/`).
