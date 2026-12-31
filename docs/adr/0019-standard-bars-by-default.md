# 0019. The standard bars by default; the translucent look changes only the bars

**Status:** Accepted; the default is superseded by [0023](0023-translucent-bars-by-default.md)

**Date:** 2026-12-24

## Context

[0017](0017-translucent-bars-and-smooth-corners-on-by-default.md) made the translucent bars the default. The review of
the design (`docs/design-review/2026-12-redesign.md`) found that the floating tab bar hides what it exists to show: it
shrank to one icon while scrolling, cut long labels, and at some scroll positions the selected tab, the bar and the
card behind it had the same tone. The switch also changed things that are no bars: the corners of every card and the
colour of the sheets. The look itself is liked and stays.

## Decision

- **The standard Material 3 Expressive navigation bar is the default** (the wide rail on large windows). The floating
  translucent bar is an option, "Translucent bars" in Settings → Appearance. Only a stored choice counts: whoever chose
  either look keeps it, whoever never chose gets the default, and nothing is written for them.
- **The tabs are always in view, in both looks**: the bar never shrinks and never slides away on a tab.
- **Every tab always shows its whole label**, all in one size. A label that does not fit at a large font makes all of
  them smaller, never below their size at 100 % (`android/docs/design.md` §4.1).
- **"Translucent bars" changes the bars and nothing else**: the tab bar and the top bars. Corners, sheets and colours
  are the same in both looks; the corners of cards and sheets follow the display's corners.
- **The translucent tab bar holds its contrast over every content**: a dense tint, an opaque pill in `primary` and an
  edge in `outline`, checked by tests (`android/docs/translucent-bars.md` §3).
- Smooth corners stay as 0017 decided: experimental, on by default.

## Consequences

- The standard bar does no work while scrolling; content is recorded and blurred only with the translucent look on.
- The bar has no state that hides a tab, so the app needs no knowledge of the accessibility services that are on.
- Cards and sheets look the same as with the translucent look. Whoever had switched that look off keeps the standard
  bars and gets these rounder corners: cards 24 dp instead of 16 dp where the display reports no corners.
- A new tab needs a label that fits: about 11 letters in Latin script, checked in every shipped language.
- The default renders (previews, QA screenshots without `app_settings`) show the standard bars; the translucent look
  needs `use_translucent_bars=on`.
