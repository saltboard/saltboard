# 0023. The translucent bars by default; the standard bars as the other choice

**Status:** Accepted

**Date:** 2026-12-31

## Context

[0019](0019-standard-bars-by-default.md) made the standard bars the default, because the floating tab bar hid what it
exists to show and its switch changed more than the bars. None of those reasons is left:

- **Whole labels**: every tab shows its whole label, all in one size, in both tab bars.
- **No shrinking bar**: the floating bar keeps its size and its place while the page scrolls.
- **A clear selected tab**: its pill is opaque, at least 3:1 against the bar over every content, checked by tests.
- **Only the bars**: corners, sheets and colours are the same in both looks.

The top bars and the tab bar also share one material now (#432), which holds the contrast of every text on it and turns
opaque when the system asks for less transparency or more contrast. With the reasons gone, this look is the default again (#491).

## Decision

- **"Translucent bars" is on by default**, at every window width. Only a stored choice counts, on or off: whoever chose
  either look keeps it, whoever never chose gets the default, and nothing is written for them. "Reset to defaults" gives
  the default, too.
- **The standard Material 3 Expressive bars stay as the other choice** (the wide rail on large windows), complete and
  tested. For everything except the bars, Material 3 Expressive is the reference design.
- The switch keeps its name, "Translucent bars (experimental)".
- The rest of 0019 stays in force: the tabs always in view, whole labels, a look that changes only the bars, and labels
  and a pill that hold their contrast over every content. The one exception is the **edge of the floating bar**: 0019 asks
  for `outline`, and it is a quieter line between `outline` and `outlineVariant`, a decoration that needs no 3:1; only an
  opaque bar with the system's high contrast settings has the `outline` edge (`android/docs/translucent-bars.md` §2, §3).

## Consequences

- Whoever never chose sees the floating bar after the update, on a large window in the place of the rail.
- While a page moves under the bars, its content is recorded and blurred again for each bar. The effect is rebuilt only
  when a bar's size changes, and with Battery Saver nothing is blurred. The cost for start-up, scrolling and battery has
  not been measured; the standard bars do none of this work.
- The default renders (previews, QA screenshots without `app_settings`, the README's pictures) show the translucent bars;
  the standard ones need `use_translucent_bars=off`. A test of the standard bars sets them itself.
