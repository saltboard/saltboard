# 0015. Four tabs; slow signals live on Week, Month and the metric details

**Status:** Accepted; the four tabs superseded by [0020](0020-one-trends-tab.md), no tab for slow signals by [0021](0021-me-tab.md)

**Date:** 2026-12-12

## Context

The Snapshot tab ([0005](0005-snapshot-windows.md)) compares slow-moving signals (VO2max, fitness age, sleep,
resting HR, HRV, weight) over rolling Weeks / Months windows. Week and Month already compare each period with the
ones before, so it is unclear when to open Snapshot rather than Week or Month: a fifth tab adds a choice without
adding much substance, and five tabs crowd the floating tab bar's labels (#98). Everything that only Snapshot shows has
a place on another screen (#102–#106).

## Decision

- The app has four tabs: **Today · Week · Month · Activities**. There is no tab for slow signals.
- Slow signals live where a period or a metric is already shown, against the person's own usual:
  - VO2max estimate age and last change: Today's Fitness card and the VO2max detail (`core/metric/Fitness.kt`);
  - HRV status share, sleep regularity and the hot-season note: the Week and Month cards (`core/metric`);
  - the latest weigh-in of any age and body composition: the Weight detail;
  - the baseline band: the metric detail charts and the Week/Month cards (`core/ui/chart/BaselineBand.kt`,
    `UsualBand`).
- A stored relaunch tab that no longer exists opens Today (`LaunchPolicy.startTab`); no migration.

## Consequences

- No rolling-window toggle and no `snapshot_window` setting; a value left on a device is never read.
- Prefetch ends with the warmed months ([0006](0006-prefetch-rules.md)): no Snapshot first paint and no 12-month
  back-fill, so fewer requests reach Garmin.
- Each tab gets more room on the bar; long labels can still ellipsize at 360 dp (#98).
- A new slow signal goes to Week/Month or to its metric detail, not to a tab of its own.
