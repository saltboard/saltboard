# 0020. One Trends tab for weeks and months

**Status:** Accepted; the list of tabs superseded by [0021](0021-me-tab.md)

**Date:** 2026-12-24

## Context

[0015](0015-four-tabs.md) gave weeks and months a tab each. The two show the same cards, take half of the tab bar, and
moving from a week to its month loses the place. The design review (`docs/design-review/2026-12-redesign.md`) plans a tab
about longer times, for which there is no room.

## Decision

- **One tab, Trends, with a choice Week | Month** under the attribution line. The tabs are **Today · Trends ·
  Activities**; the tab "Me" comes with its own change.
- **The period follows the choice** (`docs/ux-period-navigation.md` §7): a week leads to the month of its Thursday, the
  current periods belong together, and a month leads back to the week shown before.
- **One route, one screen, one ViewModel** that holds the pages of both lengths, so a change is a change of content, not a
  navigation. The length is not part of the route; it is stored like the last tab.
- **The names `Week` and `Month` of a stored last tab stay readable**: they are the names of the lengths. There is no
  migration code.
- What 0015 decides about slow signals stays: they live on Trends and in the metric details, not in a tab of their own.

## Consequences

- The period of the other length counts as "what the user opens next": prefetch loads it after the neighbours of the
  shown one, with the same rules (`android/docs/architecture.md` §10.1). After Today's warm-up it costs no request.
- A route of its own per length no longer exists; the QA screenshots job keeps `week` and `month` as the names of the two
  lengths.
- Fewer tabs give every label more room on the bar.
