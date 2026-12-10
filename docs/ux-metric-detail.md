# Metric detail screen

One reusable `MetricDetailRoute(metric, date, range)`. It is pushed on the current tab's stack, the nav bar is hidden, and predictive back works.

## Structure

```text
┌ ← Resting heart rate    ‹  › ┐ TopAppBar, subtitle "Wed, 3 Dec"
│ 52 bpm                       │ displaySmall, tnum
│ ▼ 3 below usual (55)         │ labelLarge, arrow + word
│ ╭ Day ──────────────────────╮│ only with intraday data, 200 dp
│ ╭ History     4 Nov – 3 Dec ╮│ card: title + resolved dates
│ │ [ 7D |✓30D | 90D | 1Y ]   ││ connected ToggleButtons, single select
│ │ chart                     ││ 200 dp, ends at selected date
│ │ Min 49 · Avg 54 · Max 61  ││ stats tiles, for the range (inside)
│ ╰───────────────────────────╯│
│ About this metric + footer   │ health.md §2 tooltip, §1 footer
└──────────────────────────────┘
```

- **Top bar:** the same as `ux-period-navigation.md`. ‹ › are "Previous day" / "Next day", and › is disabled on today.
- **Hero status:** Garmin's qualifier where one exists (HRV status, sleep qualifier, stress band). Otherwise it is the Δ against the 28-day usual, following health.md §2.
- **Range:** connected `ToggleButton`s inside the History card, right under its title (it belongs to that chart; the card stays
  with a placeholder or the empty text while a range loads or has no data), default 30D. 1Y plots weekly means. The selected date is full `primary`, and other bars are `primary` at 40%.
- **Range selector placement** (see below): one History card holds everything the range
  controls.
- **Baseline band:** `secondaryContainer` at 60%. It needs ≥ 14 of 28 valid days; otherwise show the note "Building your baseline".

## Range selector placement

Problem: the 7D/30D/90D/1Y buttons sat between the Day card and the History card, so they read as a page-level control
(or as belonging to the Day chart). The Min/Avg/Max tiles also sat outside, so the range seemed to change only the chart.

Rule: **a control sits inside the container it changes, directly above that content**. Directly above the content is also
the common placement for timeframe selectors ([Dynatrace design system](https://developer.dynatrace.com/design/components/filters/TimeframeSelector/usage/)),
and Apple asks for continuity between a chart and its summary ([HIG, Charting data](https://developer.apple.com/design/human-interface-guidelines/charting-data.md)).

```text
╭ History                       4 Nov – 3 Dec ╮  titleMedium · labelMedium onSurfaceVariant (resolved dates)
│ [  7D  |  ✓ 30D  |  90D  |  1Y  ]           │  connected ToggleButtons, full width, 40 dp (48 dp targets)
│ chart (200 dp)                              │  12 dp below the buttons
│ [Min 4,180] [Avg 8,940] [Max 12,960]        │  stats tiles on surfaceContainer, 12 dp below the chart
╰─────────────────────────────────────────────╯
```

- **Order inside the card:** header row (title at the start, resolved date range at the end, e.g. `4 Nov – 3 Dec`,
  `Dec 2025 – Dec 2026`; `weekly · …` for sampled metrics) → button group → chart (with its reference labels) → stats tiles
  → metric-specific notes (e.g. the VO2max legend). Padding 16, 12 dp between the blocks.
- **Buttons:** M3E connected `ToggleButton`s (`ButtonGroupDefaults.connected*ButtonShapes()`), equal weight, full card
  width, 40 dp high with 48 dp touch targets, a check icon on the selected one, and a `SegmentTick` haptic on change.
  Only the ranges valid for the metric are shown (VO2max and fitness age: 30D/90D/1Y/All, `ux-fitness-metrics.md`).
- **Stats tiles move into the card** (`surfaceContainer` on the card's `surfaceContainerLow`) because they are per range.
- **While a range loads:** the card keeps its size; the chart area shows the skeleton, and the date label already shows the
  new range. Empty: "No data for this range" in the chart area, buttons still active.
- **Day card** keeps no range control. Its header says `Day · Wed, 3 Dec`.
- **TalkBack:** the header is a heading ("History, 4 November to 3 December"); buttons "Last 30 days, selected"; after a
  change, the chart summary is announced (polite live region).

## Per metric

| Metric | Day chart | History | Band / reference line |
|---|---|---|---|
| Heart rate | line, 720 pts, area fill | resting HR line | 28-day mean ± 3 bpm |
| Resting HR | (same screen as Heart rate) | line | 28-day mean ± 3 bpm |
| HRV | line of ~77 overnight readings | nightly line + `weeklyAvg` dashed | Garmin balanced band |
| Body Battery | stepped line through ~6 points, **with 4 dp points**; event list below ("Sleep +42") | low–high range bars | — |
| Stress | stacked bar: rest/low/medium/high durations | daily avg bars | — |
| SpO2 | 24 hourly bars | avg line, lowest dotted | — (never red) |
| Sleep | stage bar (primary tones, awake `tertiary`) + bedtime–wake; below it the Garmin Sleep Coach card (`ux-sleep-coach.md`) | duration bars; score line | dashed "7 h" + "Garmin sleep need" (Garmin's `sleepNeed`); close labels never overlap |
| Steps | — | bars | dashed goal 10,000 |
| Intensity min | — | bars (1Y: weekly) | "150 / week" in 1Y |
| Active kcal, distance | — | bars | — |
| Weight | — | weigh-in points + line | — |

Units per health.md §2; colors `primary` only. Fetch newest chunks first within endpoint limits (28 d / 31 d / 1 y) and draw them as they arrive.

## Interaction

- **Scrubbing:** tap or drag shows a 1 dp guide, an `inverseSurface` tooltip ("Tue 2 Dec · 54 bpm", or a clock time on Day charts) and a haptic tick on each step.
- **Changing the date:** the History tooltip has a "Show day" `TextButton` (≥ 48 dp) that changes the selected date, the hero and the Day chart.

## States

Missing days are gaps, excluded from min/avg/max. Partial load: "Some days couldn't load" + "Retry". No intraday data: no Day chart. Empty range: "No data for this range". Offline: cache + banner.

## Entry points (the date is kept)

- **Today:** each ring (steps, intensity, Body Battery), the active kcal and distance stats, the Sleep, Stress, Heart rate and Weight cards, and each Recovery tile (RHR, HRV, SpO2) open their metric at **30D**.
- **Week:** each card and totals cell opens at **7D**, ending on the week's last day (or today).
- **Month:** each card and totals cell opens at **30D**, ending on the month's last day (or today).

## Tappable affordance

- **Cards:** the whole `Card(onClick)` is clickable, with ripple in the card shape. The title row ends with a 20 dp `chevron_right` in `onSurfaceVariant`.
- **Rings and Recovery tiles:** each is its own clickable (≥ 48 dp, `shapes.small` ripple), with a 16 dp chevron after its label.
- **Info:** ⓘ stays a separate 48 dp `IconButton` that opens the explanation sheet.

## TalkBack

- **Cards:** one merged node with `onClickLabel` "View trend", e.g. "Resting heart rate, 52 beats per minute, 3 below usual. Double-tap to view trend".
- **Range buttons:** "Last 30 days, selected".
- **Charts:** a summary per health.md §6, plus `customActions` "Previous point" and "Next point".
- **Hero:** `liveRegion = Polite`, so date changes are announced.
