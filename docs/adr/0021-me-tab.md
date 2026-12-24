# 0021. A Me tab for the years and the settings

**Status:** Accepted

**Date:** 2026-12-24

## Context

[0015](0015-four-tabs.md) and [0020](0020-one-trends-tab.md) keep slow signals on Trends and in the metric details.
Trends answers for a week or a month; nothing in the app answers how a person is doing over the years. On Today,
VO2max, fitness age and the weight stood at the end of every day although they rarely change, each at the cost of
requests on every start. The settings were a button in the bar of every tab.

## Decision

- **A fourth tab, Me** (`docs/ux-me.md`): VO2max over the years, fitness age, resting heart rate, the weight and the way
  to every metric. The tabs are **Today · Trends · Activities · Me**.
- **The settings are reached from Me and nowhere else**; the label of a build that is not a stable release stands
  beside them.
- **Today keeps what belongs to a day**: the weight, VO2max and fitness age leave it, except the row of a new VO2max
  estimate on the day it was made.
- **Me loads when it is opened**, not when the app starts. The years of VO2max before the last months come from the
  cache or from prefetch, never as part of opening the tab.
- What 0015 says about a tab of slow signals is superseded by this; Trends keeps its cards.

## Consequences

- A start of the app costs fewer requests: Today reads VO2max with one request and neither the fitness age nor the
  weight (`android/docs/architecture.md` §10.1).
- With four tabs a label has 72 dp on a 320 dp phone: every new language needs a short word for each tab.
- A stored last tab "Me" opens it on a cold start; a build without the tab opens Today for that name.
