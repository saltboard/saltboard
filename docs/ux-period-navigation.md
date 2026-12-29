# Period navigation (Today, Trends)

How Today and Trends move between periods: the top bar, swipe, pickers, the Month calendar, and the change between
weeks and months.

## 1. The top bar (`SaltboardMainTopBar`)

One bar for Today, Trends, Activities and Me, and for the screens pushed on them that show a day (Day, metric
details). It lies on the page's colour, without a divider.

```text
┌──────────────────────────────────────────┐
│ Today ▾                            ‹   › │
│ Wednesday, Dec 23                        │
└──────────────────────────────────────────┘
  ⌚ Data from Garmin · as of 06:40
```

The title is the period's name when it has one, with the whole date under it. An older period has its date as the
title, and the second line holds what the title leaves out. The year is in the title only when it is not the current one
(day), or when a week lies in two years.

| | Title | Second line |
|---|---|---|
| Day | "Today", "Yesterday" | "Wednesday, Dec 23" |
| | "Dec 21", "Dec 21, 2025" | "Monday" |
| Trends, week | "This week", "Last week" | "Dec 21 – 27" |
| | "Dec 7 – 13" | "2026" |
| | "Dec 28, 2026 – Jan 3, 2027" | none |
| Trends, month | "This month", "Last month" | "December 2026" |
| | "October" | "2025" |
| Activities | "Activities", no ▾ | "Newest first" |
| Me | "Me", no ▾ | "Since May 2022" (`ux-me.md` §2) |
| Metric detail | the metric | "Today · Wed, Dec 23" |

Dates come from CLDR skeletons (`PeriodTitles`, `ux-i18n.md` §3.3) and start with a capital letter in every language.

- **Title and date** are one button that opens the picker, and one TalkBack stop: a heading, read as "Today, Wednesday,
  Dec 23", and read again (politely) when the period changes.
- **`‹` and `›`** (48 dp) go one period back and forward. `‹` is disabled at the 3-year limit, `›` at the current
  period. While a swipe still moves the pages, both count from the page it is heading for (section 2). TalkBack names
  where they go: "Previous day, Tuesday, December 22".
- **`⟲`** "Go to today" / "Go to this week" / "Go to this month", off the current period only. It stands before the arrows,
  which it never moves, and needs room for a fourth button: an effective width of 400 dp, or a title that stays whole
  beside it at its full size, with the date where the date stands beside the buttons too ("Dec 21" does, a long week
  range does not). Where the arrows stand under the date, it follows them. Elsewhere the way back is the picker's
  "Today", a tap on the selected tab, and an action of the title for TalkBack.
- **`⚙`** "Settings", on Me only, at every size, with the badge of a build that is not a stable release before it. Beside
  the person's glyph the texts of Me wrap in every form.

**Form**, by effective width (window width ÷ font scale, `CompactLayout.topBarForm`):

| Effective width | Form |
|---|---|
| from 340 dp | One row of 64 dp, the same height for every period, and taller with larger text. It stays. |
| 240 to 340 dp | Title and arrows share the first row; the date has the whole width under it. It stays. |
| below 240 dp | The same, but the bar scrolls away with the content and is back at the top of the list, before a pull refreshes (also after a tap on the selected tab, and when a keyboard moves the focus to it). |

Below 340 dp the arrows go under the date only where a title of the screen does not fit beside them on one line, at its
smallest size. The widest title the screen can show decides (its names and a date of every month,
`PeriodTitles.sampleTitles`, on Trends of weeks and months; on a metric the metric's name), not the shown one, so the
arrows never move while the user steps or changes the length.

Nothing is cut: a long title gets smaller, from `titleLarge` to `titleMedium`, and then wraps between words; the date
wraps.

**The age of the data** is not in the bar but in the attribution line under it (`DataSourceLine`,
`ux-empty-states.md` §1.1).

- **Reselect:** tapping the active nav tab jumps to the current period. If already there, it scrolls to the top.
- **Haptics:** a tap that changes the period clicks once, one that leaves it as it is stays silent (`android/docs/design.md` §8).

## 2. Swipe

Trends and the metric details (`ux-metric-detail.md`) get Today's reversed pager through one host,
`SaltboardPeriodPager` (on `SaltboardHorizontalPager`), with older periods on the left. A swipe settles on the motion scheme's spatial spring with a small overshoot; the arrows, picker and ⟲ call `springToPage` on the same spring, so content and title move together and every way of changing period feels the same, also when an arrow is tapped while a swipe still settles: the pager turns to the arrow's period. Haptics as in `android/docs/design.md` §8. Charts consume their own horizontal drag for scrubbing.

- **An arrow during a swipe** goes one period on from the page the swipe is heading for, not from the one the title still
  names: a flick to yesterday and `‹` at once lead to the day before yesterday. The screen first takes that page over, then
  goes one further (`PagerHeading.arrow`), and the arrows are enabled for that page, too. "Today" and the pickers name a
  period of their own. The page taken over is left at once, so it costs no requests (`android/docs/architecture.md` §10.2
  rule 3).
- **When the pages rest, the title names the page that is shown**, whatever moved them: pages that spring to an arrow's
  period and are caught and dragged back are reported like a swipe.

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

**Push `DayRoute(date)` on the stack of Trends. Do not switch to the Today tab.**

- `DayRoute` renders the Today content for that date. Its top bar (section 1) has a back arrow ("Back") and no settings. The nav bar is hidden, as on Activity detail.
- Back, including predictive back with a preview, returns to the same month and scroll position.
- Not the Today tab: back would exit the app, and that tab would be moved off today.
- The bars of a week open their day in the same way.
- **Cells:** 48 dp tall and a seventh of the card wide, ripple. Future days are not clickable. Days without data still open and show the empty state.
- **Semantics:** each cell is its own node, e.g. "Wednesday 3 December, 8,412 steps, 84 percent of goal, activity", with `onClickLabel` "Open day". The card's own sentence comes before the days (`ux-trends.md` §2).

## 6. Relaunch: last tab and Activities filters

The app opens the tab that was open last, always at the current period, and keeps the Activities filters:

| Case | Behaviour | Why |
|---|---|---|
| **Cold start** (launcher icon after the app was closed or killed) | Opens the tab shown last, at its **current** period: Today on today, Trends on the current week or month, whichever length was shown last, Activities with its stored filter, Me. Screens pushed on a tab (details, Day, Settings) are not restored; their tab opens instead. | The owner's rule. The period is never stored, so a relaunch can never land on a stale day; a detail screen days later is out of context. |
| **First launch, unknown tab** (a tab renamed or removed in a later build) | Today. | Safe default. |
| **The tab of a build with a tab for weeks and one for months** (stored as `Week` or `Month`) | Trends with that length. | The names are the lengths' names, so one tolerant read is enough: the first start stores `Trends` and the length. |
| **Recreation** (rotation, language change, process death while in Recents) | The system restores the back stack exactly; the launch rule is not asked. | Android norm: process death must be invisible. The period lives in each ViewModel, so even then Today shows today. |
| **A saved state of another build** (an update while the app is in Recents) | A cold start: the state is dropped (`SavedByBuild`). | Android normally drops it itself. Where it does not, a back stack with a screen that no longer exists would crash the app. |
| **Explicit request** (a future widget, notification, shortcut or deep link) | Wins over the stored tab. | The user asked for that screen. None exist yet; the policy takes the request as an input. |
| **Back stack root** | The tab the app opened on. Back from another tab returns to it; Back on it leaves the app. After a sign-in: Today. | The tab you launch into acts as home for that session; no hidden Today underneath (it would load data for nothing). |
| **Sign-out** | Forgets the tab, the length of Trends and the filter. | The filter names the user's own sports; the next account starts clean on Today. |
| **Reset to defaults** | Forgets the same and opens Today as the only screen; the other tabs start anew. | The app is as after the first sign-in, and Back does not lead into the settings of before. |

**Activities filters across launches:**

| Part | Stored? | Why |
|---|---|---|
| Types and groups | yes | A standing preference ("my surf sessions"). |
| Relative periods: this week, this month, last 30 days, this year | yes | They resolve against today, so they roll over with the calendar (on 1 January "this year" is the new year) and never hide new activities. |
| A fixed year or a custom range | **no**, app session only | Stored, a past year or range would hide every new activity after the next launch, which reads as "my run did not sync". |
| A list pushed from the sports or the activity time on Trends, or from a sport on Me | never | It is a view of that period or sport, not the tab's filter. |

**Visible "filters on" state:** the selected chips (scrolled into view), the "Clear" chip, the totals of the filtered set
and, when nothing matches, the empty state with "Clear filters". No text of its own, no banner.

**Tab changes only from tab roots:** Login and pushed screens never change the stored tab.

**Code (Android):** `navigation/LaunchPolicy.kt` (pure, `LaunchPolicyTest`), `AppPreferences.lastTab` /
`trendsLength` / `activitiesFilter`, `feature/activities/ActivityFilterPersistence.kt` (stored form, `ActivityFilterPersistenceTest`).

## 7. Trends: weeks and months in one tab

Under the attribution line stands a connected button group **Week | Month** (`TrendsLengthChoice`): 48 dp high, over the
whole width of the cards, and part of the list, so it scrolls away with it. It is there in every state, also while the
cards load and over the hint card of an empty period.

- **One page that changes in place.** The other length takes the place of the shown page in the same frame: no swipe, no
  slide, no pages passed over. Both lengths have the same cards in the same order, so the list keeps its place. What is not cached yet shows its skeletons, card by card.
- **The period follows** (`TrendsPeriod.counterpart`):

  | From | To |
  |---|---|
  | This week | This month, also when most of the week's days are in the next or the last month |
  | Another week | The month that holds its Thursday. That is always the month of at least four of its days, and it is how ISO 8601 gives a week to a year |
  | A month, while it is still the one the last shown week leads to | Back to that week |
  | This month otherwise | This week |
  | An older month otherwise | Its last full week (Monday to Sunday inside the month), which leads back to the same month |

- **Everything else acts on the chosen length**: the title and its picker, `‹` `›`, the swipe, `⟲` and a tap on the
  selected tab ("This week" or "This month"), pull to refresh, the range a card opens its metric with (`ux-metric-detail.md`).
- **The length is remembered** over tab changes and for the next start (section 6). The period is not.
- **Prefetch**: the period the other button opens is loaded after the neighbours of the shown one
  (`android/docs/architecture.md` §10.1), so the change shows data at once.
- **Haptics**: one `SegmentTick`, as in every group of choices.
- **TalkBack** reads "Week, selected, 1 of 2" (a radio button in a group of two). After a change the focus stays on the
  button that was tapped, because it is the same one (`TrendsTabTest`); the new title is announced as in section 1.
