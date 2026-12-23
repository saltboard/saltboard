# Period navigation (Today, Week, Month)

How Today, Week and Month move between periods: the top bar, swipe, pickers and the Month calendar.

## 1. The top bar (`SaltboardMainTopBar`)

One bar for Today, Week, Month and Activities, and for the screens pushed on them that show a day (Day, metric
details). It lies on the page's colour, without a divider.

```text
┌──────────────────────────────────────────┐
│ Today ▾                        ‹   ›   ⚙ │
│ Wednesday, Dec 23                        │
└──────────────────────────────────────────┘
  ⌚ Data from Garmin · as of 06:40     DEV
```

The title is the period's name when it has one, with the whole date under it. An older period has its date as the
title, and the second line holds what the title leaves out. The year is in the title only when it is not the current one
(day), or when a week lies in two years.

| | Title | Second line |
|---|---|---|
| Day | "Today", "Yesterday" | "Wednesday, Dec 23" |
| | "Dec 21", "Dec 21, 2025" | "Monday" |
| Week | "This week", "Last week" | "Dec 21 – 27" |
| | "Dec 7 – 13" | "2026" |
| | "Dec 28, 2026 – Jan 3, 2027" | none |
| Month | "This month", "Last month" | "December 2026" |
| | "October" | "2025" |
| Activities | "Activities", no ▾ | "Newest first" |
| Metric detail | the metric | "Today · Wed, Dec 23" |

Dates come from CLDR skeletons (`PeriodTitles`, `ux-i18n.md` §3.3) and start with a capital letter in every language.

- **Title and date** are one button that opens the picker, and one TalkBack stop: a heading, read as "Today, Wednesday,
  Dec 23", and read again (politely) when the period changes.
- **`‹` and `›`** (48 dp) go one period back and forward. `‹` is disabled at the 3-year limit, `›` at the current
  period. TalkBack names where they go: "Previous day, Tuesday, December 22".
- **`⟲`** "Go to today" / "Go to this week" / "Go to this month", off the current period only. It stands before the arrows,
  which it never moves, and needs room for a fourth button: an effective width of 400 dp, or a title that stays whole
  beside it at its full size, with the date where the date stands beside the buttons too ("Dec 21" does, a long week
  range does not). Where the arrows stand under the date, it follows them. Elsewhere the way back is the picker's
  "Today", a tap on the selected tab, and an action of the title for TalkBack.
- **`⚙`** "Settings", at every size; a screen with a back arrow has none.

**Form**, by effective width (window width ÷ font scale, `CompactLayout.topBarForm`):

| Effective width | Form |
|---|---|
| from 340 dp | One row of 64 dp, the same height for every period, and taller with larger text. It stays. |
| 240 to 340 dp | Title, arrows and `⚙` share the first row; the date has the whole width under it. It stays. |
| below 240 dp | The same, but the bar scrolls away with the content and is back at the top of the list, before a pull refreshes (also after a tap on the selected tab, and when a keyboard moves the focus to it). |

Below 340 dp the arrows go under the date only where a title of the screen does not fit beside them on one line, at its
smallest size. The widest title the screen can show decides (its names and a date of every month,
`PeriodTitles.sampleTitles`; on a metric the metric's name), not the shown one, so the arrows never move while the user
steps.

Nothing is cut: a long title gets smaller, from `titleLarge` to `titleMedium`, and then wraps between words; the date
wraps.

**The age of the data** is not in the bar but in the attribution line under it (`DataSourceLine`,
`ux-empty-states.md` §1.1), with the channel badge of a build that is not a stable release.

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

`AnimatedContent`: a horizontal slide using `fastSpatialSpec` plus a fade using `defaultEffectsSpec`. Older periods enter from the start side and newer ones from the end side, matching the pager. The title snaps when animations are off. `liveRegion = Polite` on title and date makes TalkBack announce the new period once.

## 5. Tapping a day in the Month calendar

**Push `DayRoute(date)` on the Month stack. Do not switch to the Today tab.**

- `DayRoute` renders the Today content for that date. Its top bar (section 1) has a back arrow ("Back") and no settings. The nav bar is hidden, as on Activity detail.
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
