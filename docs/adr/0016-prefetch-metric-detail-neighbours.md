# 0016. Prefetch what the user looks at next, a metric detail's neighbouring days included; a 429 is the throttle

**Status:** Accepted

**Date:** 2026-12-17

## Context

Swiping to the previous day or opening the Week tab should show data at once. Every request goes to Garmin with the
user's own key, which Garmin may rate-limit or suspend, and costs battery and data. Settled days never change.
[0006](0006-prefetch-rules.md) keeps metric details out of prefetch, but every metric detail pages through its days
like Today (#142), so a swipe to a neighbouring day would wait for that day's own request.

## Decision

- Cache first; never refetch a settled day; today and yesterday are refreshed.
- When a screen has loaded, prefetch in a fixed order what the user is likely to see next: the neighbouring days, then
  the current and previous week and month. Week/Month prefetch their neighbours.
- A metric detail prefetches, for the day before and the day after the shown one, only the one request its page needs
  beyond the history it has loaded: the Day card's (the same request and cache key as Today's part of that day) or the
  fitness age of the day. Metrics drawn from their history alone prefetch nothing; no warm-up of weeks or months.
- FIT files and activity details are never prefetched.
- No request budget by default: a **429 stops** prefetching (no retry) and is the throttle; foreground requests always
  win; metered networks get only the previous period, or the neighbouring days of a shown day.
- The rules are a configuration in code (`PrefetchRules`), not a user setting, and platform-neutral
  (`android/docs/architecture.md` §10).

## Consequences

- Opening the app warms most screens before the user swipes, at the cost of some requests per session.
- A settled day on a metric detail costs at most two prefetched requests, counted in the Days budget; days swiped past
  quickly cost none (the settle delay).
- A change to what is prefetched is a code change with tests and a review against Garmin's limits.
