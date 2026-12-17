# 0006. Prefetch what the user looks at next; a 429 is the throttle

**Status:** Accepted

**Date:** 2026-12-10

## Context

Swiping to the previous day or opening the Week tab should show data at once. Every request goes to Garmin with the
user's own key, which Garmin may rate-limit or suspend, and costs battery and data. Settled days never change.

## Decision

- Cache first; never refetch a settled day; today and yesterday are refreshed.
- When a screen has loaded, prefetch in a fixed order what the user is likely to see next: the neighbouring days, then
  the current and previous week and month. Week/Month prefetch their neighbours.
  A metric detail prefetches only the one request of its neighbouring days (its Day card's, or the fitness age);
  FIT files and activity details are never prefetched.
- No request budget by default: a **429 stops** prefetching (no retry) and is the throttle; foreground requests always
  win; metered networks get only the previous period.
- The rules are a configuration in code (`PrefetchRules`), not a user setting, and platform-neutral
  (`android/docs/architecture.md` §10).

## Consequences

- Opening the app warms most screens before the user swipes, at the cost of some requests per session.
- A change to what is prefetched is a code change with tests and a review against Garmin's limits.
