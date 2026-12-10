# 0005. Snapshot compares fixed Weeks / Months windows with a baseline

**Status:** Accepted

**Date:** 2026-12-10

## Context

The Snapshot tab shows slow-moving signals (sleep, resting HR, HRV, VO2max, fitness age, weight). Comparing one day
with the next is mostly noise; comparing with a population norm says little about one person. A free date range would
add a control most people never use and make every number harder to explain.

## Decision

- Two fixed windows, chosen with one toggle on the tab (`snapshot_window`, default Months): **Weeks** = the last 7 days
  against the 28 days before, a 12-week chart; **Months** = the last 30 days against the 90 days before, a 12-month
  chart.
- A window counts only with enough data (Weeks: ≥ 4 of 7 and ≥ 14 of 28 days; Months: ≥ 15 of 30 and ≥ 45 of 90);
  otherwise the card says how much is still missing. Differences inside a per-metric threshold read "about the same".
- The tab is not date-scoped: no period arrows; the window toggle changes every card at once.

## Consequences

- Directions are stable and explainable ("lower than the 90 days before"); the baseline band is drawn in every chart.
- A cold Months first paint costs about 30 requests in 28-day buckets, so the remembered window is prefetched at low
  priority and the 12-month back-fill runs only while the tab is visible (ADR 0006, `docs/ux-snapshot-tab.md` §1.5).
