# Period navigation (Today, Week, Month)

How Today, Week and Month move between periods: a pinned top bar, swipe, pickers and the Month calendar.

## 1. Pinned period top bar (`SaltboardPeriodTopBar`, all three tabs)

```text
┌──────────────────────────────────────────┐
│ December ▾                  ⟲   ‹   ›  ⚙ │
│ This month · BETA                        │
└──────────────────────────────────────────┘
```

- **Component:** `TopAppBar` with `subtitle` and `pinnedScrollBehavior`. It never collapses, so the arrows are always reachable. Remove the content steppers.
- **Title:** `titleLarge` with `tnum`, one line, `TextAutoSize` down to `titleMedium`, then an `arrow_drop_down` icon. The whole title is one clickable (`Role.Button`, ≥ 48 dp) that opens the picker.
  A title that still does not fit ends in an ellipsis ("Body Batt…"), so a cut title always shows that it is cut
  (`android/docs/design.md` §4.1); TalkBack reads the whole title. The same bar is the metric detail's top bar.

| | Title | Subtitle |
|---|---|---|
| Day | "Today", "Yesterday", "Wed, 3 Dec", "Wed, 3 Dec 2025" | date if title is relative, else "Day" |
| Week | "1 – 7 Dec", "29 Dec 2025 – 4 Jan 2026" | "This week" / "Last week" / "Week" |
| Month | "December", "October 2025" | "This month" / "Last month" / "Month" |

Add the year only when it is not the current year. The channel tag ("BETA", "NIGHTLY", "CANARY", "DEV"; none
on a stable release) is a `Badge` in the subtitle.

- **Subtitle row:** `period text · Updated 3 min ago  BETA`. The freshness part shows only for live data (Today,
  this week, this month). The channel badge keeps its intrinsic width and never wraps; when the row is too narrow the
  period text ellipsizes first (down to a short minimum), then the freshness text, and if even that does not fit the
  freshness part is dropped. The "·" separator is drawn only between two present parts.

- **Actions** (48 dp `IconButton`s):
  - `⟲` (`today` icon), only when off the current period: "Go to today" / "Go to this week" / "Go to this month".
  - `‹` "Previous day/week/month", disabled at the 3-year limit.
  - `›` "Next day/week/month", **disabled at the current period**. TalkBack still reads "Next month, disabled".
  - `⚙` "Settings". At `fontScale > 1.3` it moves into a `⋮` overflow menu.
- **Reselect:** tapping the active nav tab jumps to the current period. If already there, it scrolls to the top.

## 2. Swipe

Week, Month and the metric details (`ux-metric-detail.md`) get Today's reversed pager through one host,
`SaltboardPeriodPager` (on `SaltboardHorizontalPager`), with older periods on the left. A swipe settles on the motion scheme's spatial spring with a small overshoot; the arrows, picker and ⟲ call `springToPage` on the same spring, so content and title move together and every way of changing period feels the same. Haptics as in `android/docs/design.md` §8. Charts consume their own horizontal drag for scrubbing.

## 3. Pickers

- **Day:** the existing `DatePickerDialog`, plus a "Today" `TextButton`.
- **Week:** a single-date `DatePickerDialog` that opens the Mon–Sun week of the chosen date, plus "This week". Do not use `DateRangePicker`, because weeks are fixed.
- **Month:** `SaltboardMonthPicker`, an `AlertDialog`:
  - A year row `‹ 2026 ›` ("Previous year" / "Next year").
  - A 3×4 grid of months, each ≥ 48 dp. The selected month is a `FilledTonalButton`, the others are `TextButton`s, and future months are disabled. TalkBack reads e.g. "October 2025"; the button's own state says which month is selected.
  - A tap applies the month immediately. Buttons: "Cancel" and "This month".
- All pickers block future dates and anything more than 3 years back.

## 4. Title animation

`AnimatedContent`: a horizontal slide using `fastSpatialSpec` plus a fade using `defaultEffectsSpec`. Older periods enter from the start side and newer ones from the end side, matching the pager. The title snaps when animations are off. `liveRegion = Polite` on the title makes TalkBack announce the new period.

## 5. Tapping a day in the Month calendar

**Push `DayRoute(date)` on the Month stack. Do not switch to the Today tab.**

- `DayRoute` renders the Today content for that date. Its top bar has a back arrow ("Back"), the date as title, and the day arrows. The nav bar is hidden, as on Activity detail.
- Back, including predictive back with a preview, returns to the same month and scroll position.
- Not the Today tab: back would exit the app, and that tab would be moved off today.
- **Cells:** 48 dp tall, `shapes.small`, ripple. Future days are not clickable. Days without data still open and show the empty state.
- **Semantics:** each cell is its own node, e.g. "Wednesday 3 December, 8,412 steps, 84 percent of goal, activity", with `onClickLabel` "Open day". A summary heading stays before the grid.

## 6. Relaunch: last tab and Activities filters

The app opens the tab that was open last, always at the current period, and keeps the Activities filters:

| Case | Behaviour | Why |
|---|---|---|
| **Cold start** (launcher icon after the app was closed or killed) | Opens the tab shown last, at its **current** period: Today on today, Week on the current week, Month on the current month, Activities with its stored filter. Screens pushed on a tab (details, Day, Settings) are not restored; their tab opens instead. | The owner's rule. The period is never stored, so a relaunch can never land on a stale day; a detail screen days later is out of context. |
| **First launch, unknown tab** (a tab renamed or removed in a later build) | Today. | Safe default. |
| **Recreation** (rotation, language change, process death while in Recents) | The system restores the back stack exactly; the launch rule is not asked. | Android norm: process death must be invisible. The period lives in each ViewModel, so even then Today shows today. |
| **Explicit request** (a future widget, notification, shortcut or deep link) | Wins over the stored tab. | The user asked for that screen. None exist yet; the policy takes the request as an input. |
| **Back stack root** | The tab the app opened on. Back from another tab returns to it; Back on it leaves the app. After a sign-in: Today. | The tab you launch into acts as home for that session; no hidden Today underneath (it would load data for nothing). |
| **Sign-out** | Forgets the tab and the filter. | The filter names the user's own sports; the next account starts clean on Today. |

**Activities filters across launches:**

| Part | Stored? | Why |
|---|---|---|
| Types and groups | yes | A standing preference ("my surf sessions"). |
| Relative periods: this week, this month, last 30 days, this year | yes | They resolve against today, so they roll over with the calendar (on 1 January "this year" is the new year) and never hide new activities. |
| A fixed year or a custom range | **no**, app session only | Stored, a past year or range would hide every new activity after the next launch, which reads as "my run did not sync". |
| A list pushed from Week/Month "Activities by type" | never | It is a view of that period, not the tab's filter. |

**Visible "filters on" state:** already there and enough: selected type/period chips, the "Clear" chip, the summary
line of the filtered set and, when nothing matches, the empty state with "Clear filters". No new text, no banner.

**Tab changes only from tab roots:** Login and pushed screens never change the stored tab.

**Code (Android):** `navigation/LaunchPolicy.kt` (pure, `LaunchPolicyTest`), `AppPreferences.lastTab` /
`activitiesFilter`, `feature/activities/ActivityFilterPersistence.kt` (stored form, `ActivityFilterPersistenceTest`).
