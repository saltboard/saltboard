# Home (Today)

The Today tab: the most important things visible **without scrolling** on a large phone (412 × 915 dp), in a fixed
order. Replaces the Today priority list in `product.md` §3 and the Today part of `android/docs/design.md` §4 where they
differ. The values in the examples are made up.

## 1. Why this layout

Health apps that people praise for an at-a-glance home (Whoop, Oura, Apple Fitness) put **three big glyphs on top**,
**scores before words**, and pack one tight composition instead of a stack of equal cards; the most common complaints
about other apps are oversized cards, more scrolling, no recent activity on the home screen, walls of AI text and a
layout that changes with the time of day. So Today has three rings, short insights below the numbers, recent
activities above the fold and a fixed order. Every value is compared with the person's own baseline (`health.md`).

## 2. Decisions in one place

| # | Decision | Why |
|---|---|---|
| D1 | Above the fold: hero (3 rings + calories bar) → sleep → vitals row (RHR, HRV, stress) → activities (newest first). The order is **fixed**. | Answers, in order: *how active am I, how did I sleep, how recovered am I, what did I do.* Fixed order means no surprises. |
| D2 | Ring identity = **icon inside the ring + label + fixed series colour**. No watermark motifs behind the numbers. | Legible at arm's length. Colour is never the only cue. |
| D3 | Icons: steps → **footprints**, intensity → **lightning bolt**, Body Battery → **battery** (no bolt), calories → **flame**, sleep → **moon**. | Distinct silhouettes. The flame stays free for calories, and a heart-beat would clash with the HR card. |
| D4 | Calories: a **stacked bar (active + resting = total)** under the rings, in its identity colour `seriesCalories` (sunset coral). Distance sits on the same row. | It reuses the activity-detail component (`ux-activity-extras.md` §6). |
| D5 | Sleep card: duration hero, score + qualifier, bed–wake times, **stage bar** (no timeline: the data is not in the Personal API), and a **"Garmin sleep need"** line. | Honest: Garmin's figure, labelled as Garmin's, with a factual comparison and no advice. |
| D6 | The "Tonight" sleep-need line shows only in the evening, with Garmin's suggested bedtime window when it is sane. | The window's meaning matches Garmin Connect (§3); the full card is on the Sleep detail (`ux-sleep-coach.md`). |
| D7 | VO2max + fitness age: a **Fitness** card below the fold. | They change weekly at most, so they are not glance metrics. |
| D8 | Insights ("Highlights", at most 2) go **below the fold**. | Scores first, words second. The vitals tiles already say how the value compares. |
| D9 | No customisation (hide/reorder). | One well-chosen layout. |

## 3. Data check (Personal API only)

Verified against live Personal API responses; the synthetic fixtures in `fixtures/personal-api/` mirror them
(`sleep_day.json`, `usersummary_daily.json`, `maxmet_28d.json`, `fitness_age_day.json`).

| Need | Available? | Field(s) |
|---|---|---|
| Steps, goal, distance | yes | `usersummary/daily`: `totalSteps`, `dailyStepGoal`, `totalDistanceMeters` |
| Intensity (week) | yes | daily `moderate + 2×vigorous`, summed Mon..day (already built) |
| Body Battery now / high / low | yes | `bodyBatteryMostRecentValue`, `…HighestValue`, `…LowestValue` |
| **Calories active + resting** | yes | `activeKilocalories` + `bmrKilocalories` ≈ `totalKilocalories` (fixture: 372 + 2,619 = 2,990, rounding) |
| Sleep totals, score, qualifier | yes | `dailySleep` (flat): `sleepTimeSeconds`, stage seconds, `sleepScores.overall` |
| Bed / wake time | yes | `sleepStartTimestampLocal`, `sleepEndTimestampLocal` (epoch ms already shifted to local: format them as UTC) |
| **Sleep stage timeline** | **no** | `sleepLevels` is absent from the Personal API (the fixture has no `sleepLevels` key). Only the unofficial sync has it, and the app does not use that. → keep the stage bar. Never fake a timeline from totals. |
| **Garmin sleep need (last night)** | yes | `sleepNeed.actual` (min), `.baseline`, `.feedback`, `.sleepHistoryAdjustment`, `.hrvAdjustment`, `.napAdjustment`, `.trainingFeedback` |
| **Garmin sleep need (tonight)** | yes | `nextSleepNeed.actual` (same shape, `calendarDate` = tomorrow) |
| **Suggested bedtime window** | yes, **verified** | `sleepNeed/nextSleepNeed.recommendedBedtimeStartMins/EndMins` (e.g. 50 / 70) and `sleepAlignment.optimalSleepWindowStart/End/MidpointMins` (e.g. −170 / 290 / 60): minutes after local midnight of the wake-up day (negative = the evening before). Matches Garmin Connect's Sleep Coach (`ux-sleep-coach.md` §1). |
| Garmin's sleep coach text | no | `sleepScoreFeedback`/`Insight` are enum keys (e.g. `NEGATIVE_LATE_BED_TIME`), not the coach's prose. Not used on Home. |
| Training readiness / status | no (404) | Left out (product.md "Honest"). |
| VO2max, fitness age | yes | see `ux-fitness-metrics.md` |

**Bedtime window (D6):** verified against Garmin Connect's Sleep Coach as "minutes after local midnight"
(negative = before midnight); shipped (`ux-sleep-coach.md`). **Still open:** check at midday whether today's
`bmrKilocalories` grows during the day or is already the full-day value. If it is the full-day value, the legend says
"resting (full day)" instead of the hero saying "so far".

## 4. Screen budget (S26 Ultra, 412 × 915 dp, gesture navigation)

| Band | Height (dp) | Notes |
|---|---|---|
| Status bar | 36 | edge-to-edge |
| Top bar (title and date) | 64 | `SaltboardMainTopBar` (`ux-period-navigation.md` §1) |
| Attribution "Data from Garmin" | 16 + 16 + 12 | must stay above the fold; the wavy refresh bar runs in the space above it |
| **Hero card** | 270 | rings 104 + labels 40 + calories block 62 + padding |
| gap | 12 | |
| **Sleep card** | 176 | |
| gap | 12 | |
| **Vitals row** | ≈ 144 | 3 tiles; at most two lines under the number |
| gap | 12 | |
| **Activities card** | first row fully visible, then it peeks under the bar | the peek says "there's more" |
| Short navigation bar + gesture inset | 64 + 24 | the fold is at y = 827 |

Total to the end of the vitals row ≈ 750 dp, so the activities card peeks above the 827 dp fold with its title and its
first row is one short scroll away, until the hero and the sleep card take their new, lower form
(`design-review/2026-12-redesign.md`). On a 360 × 780 dp phone the activities card falls below the fold; that is
accepted. At font scale ≥ 1.3 the hero and the sleep card grow, and the vitals row and activities move below the fold.
Nothing truncates (§9).

## 5. Above the fold

```text
┌──────────────────────────────────────────┐
│ Today ▾                       ‹   ›   ⚙  │ SaltboardMainTopBar
│ Thursday, 3 Dec                          │
│ Data from Garmin · as of 06:40      BETA │ labelMedium; age only when old
│╭────────────────────────────────────────╮│ HERO: neutral card, extraLarge (28)
││  ╭──────╮✕     ╭──────╮     ╭──────╮   ││ 3 rings, 104 dp, 11 dp stroke
││  │ 👣   │      │  ⚡   │     │  ▭   │   ││ icon 20 dp in series colour
││  │10,412│      │  95  │     │  62  │   ││ headlineSmall.metricNumber
││  │steps │      │ min  │     │ now  │   ││ labelSmall unit
││  ╰──────╯      ╰──────╯     ╰──────╯   ││ ✕ = crossed-boards goal badge
││  Steps ›     Intensity ›  Body Battery › ││ titleSmall + 16 dp chevron
││  of 10,000  this week·of 150 high 94·low 21│ labelMedium, onSurfaceVariant
││ 🔥 2,032 kcal Calories so far   6.4 km Distance │
││ ████▒▒▒▒▒▒▒▒▒▒▒▒▒▒▒▒▒▒▒▒▒▒▒▒▒▒▒▒▒▒▒▒▒▒ ││ 10 dp stacked bar
││ ■ 283 active                ■ 1,749 resting │
│╰────────────────────────────────────────╯│
│╭ 🌙 Sleep  23:38 – 07:19             › ─╮│ neutral card
││ 7h 16m                              82  ││ displaySmall / headlineLarge
││ ✓ Garmin sleep need 7h 10m · met  Score · Good │
││ ██████▒▒▒▒▒▒▒▒▒▒▒▒▒▓▓▓▓▓▓▓▓░░░          ││ stage bar 12 dp
││ ■Deep    ■Light   ■REM     ■Awake       ││ 4-column legend
││ 1h 44m   3h 55m   1h 37m   22m          ││
│╰────────────────────────────────────────╯│
│╭ ♥         › ╮╭ ∿         › ╮╭ ◔       › ╮│ 3 neutral tiles, TopicBadge
││ Resting HR  ││ HRV         ││ Stress    ││ label on its own line
││ 52 bpm      ││ 61 ms       ││ 28        ││ headlineMedium.metricNumber
││ 3 below     ││ last night  ││ of 100    ││ at most two lines: which value it is
││ usual       ││ Balanced    ││ Low       ││ and what it means
│╰─────────────╯╰─────────────╯╰───────────╯│
│╭ Activities  Newest first ──────────────╮│
├┼────────────────── fold ───────────────┼┤
││ (🏄) Wakesurf             132 bpm  ›   ││ ListItem, ActivityGlyph + motif
││      18:25 · 1:12:04 · 6.4 km          ││
│ [Today]  Week   Month   Activities       │ short navigation bar
└──────────────────────────────────────────┘
```

### 5.1 Hero: rings with an identity

- **One neutral card** (`android/docs/design.md` §2.1, `shapes.extraLarge`, 0 dp elevation; this is the screen's one
  hero per design.md §1), padding 16 dp (12 dp at the sides so that three 104 dp rings fit on a 412 dp screen).
- **Rings:** three equal columns, each 104 dp, with an 11 dp stroke, round caps, the start at 12 o'clock, and the
  track = series colour at 24% over `surfaceContainerHighest` (unchanged tokens). **Equal sizes:** no "hero ring"; the
  accent comes from colour.
- **Inside each ring** (top to bottom, centred): a **20 dp icon** in the series colour, the **value**
  (`headlineSmall.metricNumber()`, `TextAutoSize` down to `titleMedium` for 5+ digits), and a **unit**
  (`labelSmall`, `onSurfaceVariant`).

| Ring | Icon (Compose) | Value / unit | Label › | Sub-line |
|---|---|---|---|---|
| Steps (`seriesSteps`) | `MetricGlyph.Steps.duo`: footprints over a sand ripple (design.md §10.1) | `10,412` / `steps` | Steps › | `of 10,000` |
| Intensity (`seriesIntensity`) | `MetricGlyph.Intensity.duo`: a bolt over a breaking wave | `95` / `min` | Intensity › | `this week · of 150` (`today · of N` when daily) |
| Body Battery (`seriesBattery`) | `MetricGlyph.BodyBattery.duo`: an upright battery charged to a wavy water level, **no bolt** | `62` / `now` (past day: `day end`, read as "end of day") | Body Battery › | `high 94 · low 21` |

- **Goal met:** the crossed-boards badge (already built, `8f06eae`) sits at the ring's top-right on a
  `surfaceContainer` disc, and TalkBack says "goal met". Body Battery has no goal and no badge.
- **Motion:** unchanged (the fill animates once per day on the first show of today; count-up 400 ms on first load only).
- **Inside the inner circle:** the icon, number and unit rows are centred and each row may only be as
  wide as the inner circle at its edge furthest from the centre, less 3 dp (`RingTextLayout`); the number and the
  unit auto-size to that, so nothing touches the ring ("11,422", "day end"). Sub-lines stay on one line and shrink
  (down to 8 sp) instead of wrapping.
- **No background motifs inside the rings:** a watermark behind a number costs legibility. The surf art lives at the
  card level (the card wave sits at the hero's bottom edge, under no text: `ux-art.md` §6.1).

### 5.2 Hero: calories bar (and distance)

A row under the rings, inside the hero card, with 16 dp above it:

- **Line 1** (baseline-aligned): 20 dp `MetricGlyph.Calories.duo` (flame over the sea) in `seriesCalories`, then the total
  `2,990` (`titleLarge.metricNumber()`) + `kcal`, with the label `Calories so far` (today) or `Calories` (past days)
  (`labelMedium`, `onSurfaceVariant`) on its own line above the number, so it is never squeezed out
  (ellipsized away on narrow phones). At the end of the row: `6.4 km` (`titleMedium.metricNumber()`) + `Distance`. Distance is hidden when it is 0.
- **Bar:** 10 dp, full width, two segments with a 2 dp gap and fully rounded ends. **Active** at the start in
  `seriesCalories`. **Resting** = `seriesCalories` at 35% over `surfaceContainerHighest` (one hue, two strengths,
  reads as "parts of one whole"). Both segments are at least 4 dp wide.
- **Legend:** an 8 dp swatch + the number (`onSurface`, tnum) + the word (`onSurfaceVariant`): `372 active` at the start,
  `2,618 resting` at the end. It wraps with a `FlowRow` at 200%.
- **Arithmetic** (as in `ux-activity-extras.md` §6): total = `activeKilocalories + bmrKilocalories` when both exist; else
  `totalKilocalories`; resting = round(total) − round(active), so the parts add up to the shown total.
  Edge cases → no bar, just "2,032 kcal Calories": resting missing/0, active < 0, or resting > total. Total missing → the row
  shows only Distance (or is hidden).
- **Taps:** the calories row opens `DetailMetric.ActiveKcal` (30D); Distance opens `DetailMetric.Distance`. Each is its own
  ≥ 48 dp clickable. (A future "Calories" detail with stacked history bars can replace ActiveKcal; out of scope.)
- This **supersedes** the "Today" paragraph of `ux-activity-extras.md` §6.

### 5.3 Sleep card

```text
╭ 🌙 Sleep   23:38 – 07:19                        › ╮
│ 7h 16m                                       82  │  duration displaySmall; score headlineLarge
│ ✓ Garmin sleep need 7h 10m · met     Score · Good │  labelMedium; labelLarge
│ ██████▒▒▒▒▒▒▒▒▒▒▒▒▒▒▓▓▓▓▓▓▓▓░░                    │  12 dp stage bar
│ ■ Deep   ■ Light  ■ REM    ■ Awake               │  legend: 4 equal columns,
│   1h 44m   3h 55m   1h 37m   22m                 │  word over number
│ Tonight: Garmin sleep need 7h 10m                │  only on today, from 18:00 (D6)
╰──────────────────────────────────────────────────╯
```

- **Header:** a 20 dp `MetricGlyph.Sleep.duo` (moon over a calm sea) in `seriesSteps`, "Sleep" (`titleMedium`), bed–wake times
  `23:38 – 07:19` / `11:38 PM – 7:19 AM` (`labelMedium`, `onSurfaceVariant`, in the Time format setting,
  `ux-units.md` §6, from the `*Local` timestamps), and a chevron.
- **Hero row:** the duration on the left (`7h 16m`, numbers `displaySmall.metricNumber()`, units `titleMedium`). On the
  right, the score (`headlineLarge.metricNumber()`) over `Score · Good` (`labelLarge`; Garmin's qualifier). No score →
  "No score for this night" (as now).
- **Garmin sleep need line** (decision D5: honest and useful, shipped):
  - `✓ Garmin sleep need 7h 10m · met` when sleep ≥ `sleepNeed.actual` (16 dp check in `trendGood`).
  - `Garmin sleep need 7h 20m · 38m short` when below: no icon, `onSurfaceVariant`, **no warning colour**: it states a
    fact and does not judge.
  - Hidden when `sleepNeed.actual` is null or 0.
  - Why it is honest: the figure is Garmin's (always prefixed "Garmin"), it compares two numbers without advice, and
    Garmin documents that it is estimated from age, activity, recent sleep, naps and HRV, kept between 7 and 9 h and updated
    through the day ([Garmin](https://www.garmin.com/en-GB/blog/?p=10566)). Critics call the method opaque
    ([the5krunner](https://the5krunner.com/2023/09/06/garmin-sleep-coach-complete-bs-insights-an-explainer/)), so Saltboard
    never calls it a "target" or "recommendation" and adds no wording of its own about what the user should do.
  - The ⓘ sheet (from the card's metric detail) explains it: "Garmin estimates how much sleep you need from your age,
    activity, recent sleep, naps and HRV. Saltboard shows Garmin's number; it is not medical advice." If Garmin's adjustment
    fields are present, add one plain line per known value (`sleepHistoryAdjustment = DECREASING*` → "Lower after
    recent good sleep"; `INCREASING*` → "Higher after recent short sleep"; `hrvAdjustment`, `napAdjustment`,
    `trainingFeedback` similarly). Unknown enum values are skipped, never shown raw.
- **Tonight line** (D6): on **today only**, from **18:00 local** until midnight, when `nextSleepNeed.actual` exists:
  `Tonight: Garmin sleep need 7h 10m` (`labelMedium`, a 16 dp moon in `onSurfaceVariant`), plus
  `· bed 12:50–1:10 AM` when Garmin's window is sane (12/24-hour per the phone; `ux-sleep-coach.md` §4).
- **Stage bar:** unchanged colours (deep = `seriesSteps`, REM and light = lighter tones of it, awake = `seriesBattery`),
  12 dp, 2 dp gaps, ordered deep → light → REM → awake (totals, not chronology). **Legend:** four equal columns with
  the word on top and the duration below, so it never wraps unevenly. A duration whose hours and minutes do not fit
  its column on one line (Japanese "1時間 11分" in a quarter row) puts the minutes on a second line, never cuts them.
  At 200% it becomes 2 × 2.
- **Stage timeline:** blocked (§3). Do not draw bed→wake as a time axis under the totals bar: it would look like a timeline
  and mislead.
- **Tap:** opens `DetailMetric.Sleep` at 30D (its Day chart already shows the stage bar and the bed–wake range).

### 5.4 Vitals row

Three neutral tiles (`MetricTileRow`, `MetricTile`; `android/docs/design.md` §2.1, §4.1), each its own tap target:

| Tile | Badge | Value | Verdict under it |
|---|---|---|---|
| Resting HR | `MetricGlyph.HeartRate`, heart (red) | `53 bpm` | "about usual", "3 below usual" or "5 above usual" (health.md §2); nothing while the usual is unknown |
| HRV | `MetricGlyph.Hrv`, heart (red) | `44 ms` | "last night" ("that night" on an earlier day), then Garmin's status: "Balanced". The status belongs to the 7-day average; the tile has no room to say so: TalkBack says it, and the HRV detail draws the average in Garmin's band. Without a status yet: "Learning". Without a value for the night the tile shows the 7-day average and says "7-day avg." |
| Stress | `MetricGlyph.Stress`, energy (blue) | `23` | "of 100", then Garmin's word for the band: "Rest", "Low", "Medium" or "High" (health.md §2) |

- **Layout:** the badge on the first line, the label on its own line, then the number and the verdict in words, without
  arrows or status colours. Side by side the tiles have one height, and labels and numbers line up (all labels
  take the height of the tallest).
- **Width** (effective width = window ÷ font scale): from 400 dp the first line ends in a chevron; below 340 dp the
  tiles stand one under the other with the label beside the badge; below 240 dp the label is under the badge again.
  The words are chosen so that nothing else sends the tiles there; only a font wider than the app's own (bold text
  of the system) can.
- **Nothing is cut:** side by side a label takes one line and a verdict at most two; text breaks only between words
  (`VitalsRowRenderTest`: every language at 320, 360 and 411 dp and 100, 115, 130 and 200 % font).
- **TalkBack** reads a tile once: "HRV, 44 milliseconds, last night, 7-day average: Balanced". A tap plays one click.

SpO2 sits below the fold (§5.6). The row always keeps its three tiles: a missing value shows `—` with its reason
and still opens its metric (`ux-empty-states.md` §4). The loading row has the height of the row it stands for.

### 5.5 Activities

- Card title "Activities" plus `Newest first` (`labelMedium`). Rows are the existing `ListItem`s with an `ActivityGlyph`
  (+ motif), sorted **newest first** (done).
- **All** of the day's activities are listed. The first row is above the fold, and the rest scroll. Joined sessions are
  one row with their totals ("Wakesurf, 2 parts"), which opens the joined view (`ux-activity-extras.md` §3.6); the totals
  line below counts the activities as Garmin has them. Offers to join stay on the list and in the activity detail.
- With **2 or more** activities, one totals line sits under the title ("8.2 km · 1h 40m · 35m in the water · 640
  active kcal"; rules in `ux-activity-summaries.md`).
- **Today with no activity yet:** the card becomes **Latest activity · Sat, 29 Nov** with the newest cached activity
  (from the Activities list cache; when there is no cache, one `activities/search` call with `limit=1`). It hides if there
  is none. On **past days** without activities the card is hidden (as now).
- A tap opens Activity detail (container transform, design.md §2.4).

### 5.6 Below the fold (in this order)

1. **Highlights**: the existing insights (at most 2, health.md §4), `secondaryContainer`, `extraLarge`; icons and text in
   `onSecondaryContainer`.
2. **Heart rate**: the all-day line chart (as now).
3. **Body Battery & stress**: charged / drained / high–low numbers, then the stress proportion bar
   (rest/low/medium/high), and a tap to the Body Battery and Stress details (two clickable halves).
4. **Fitness**: VO2max + fitness age tiles (`ux-fitness-metrics.md` §2.1), **every day**: the latest VO2max
   estimate on or before the day with its date, and the day's fitness age, or, when Garmin has none for the day, the
   latest of the 7 days before it, muted with "Updated 30 Nov". The card hides when both are missing; a failure with
   nothing cached shows the inline Retry card.
5. **More vitals**: SpO2 average (and lowest). It hides when there is none.
6. **Weight**: the latest weigh-in on or before the day (`LatestWeighIn`), of any age up to 5 years. The day's own
   weigh-in shows as it is (with its time when the day has two or more). Without one, the latest earlier weigh-in
   shows muted, with **"Last weigh-in 3 Dec"** (`Format.weighInDate`: the year when not this year), so it never reads
   as that day's; more than 30 days old (`WeighInAge`), the history icon stands before that line, as in the Weight
   detail. TalkBack reads the date with the month spelled out. Where it comes from: the weigh-in the day's own
   request names (Garmin's `previousDateWeight`, about 31 days before the day's 28-day bucket; no extra request),
   else the Weight detail's backwards search (`WeighInSearch`, `ux-metric-detail.md` "Weight"; same blocks and
   cache keys, so the detail opened from here, or Today after the detail, asks nothing again). The search runs in
   its own job: the day never waits for it; the card shows a cached answer at once, otherwise it appears in its slot
   (the last card, so nothing above moves) when the search answers. Its cost: one request per 364-day block it has
   to read, newest first, stopping at the block with the weigh-in (an 11-month-old weigh-in: 1 or 2 requests), at
   most 6 when there is none in 5 years; each block is read once its last day has settled (the newest block's key
   moves once per 28 days). The blocks are quiet reads: a 429 fails the search at once and the card shows the
   inline Retry card (never "no weigh-in"); an answer is kept. The card hides when the search finds none and when
   "Show weight" is off, which also means no search at all.
7. Disclaimer line (as now).

### 5.7 Steps still syncing after a new activity

Garmin lists a synced activity at once but recomputes the day's steps, distance and calories some minutes
later, so Today briefly shows a new run with the steps from before it.

- **Detection** (today only): the daily summary's `wellnessEndTimeGmt` is where its wellness data ends — for a
  whole day midnight, for today the last watch sync Garmin has processed (`usersummary_daily_early_morning.json`:
  00:28 shortly after midnight; Garmin's own app API also fills `lastSyncTimestampGMT`, which matches it to the
  minute, but the Personal API returns it as `null` — used only when present). The newest activity of the
  day ends at `beginTimestamp` (else `startTimeGMT`) + elapsed time. It is **behind** when it ended more than
  2 minutes after the summary's end (Garmin cuts the end to the minute; the uploading sync comes after the
  activity). No summary, `includesWellnessData: false` or no end time = **cannot tell**.
- **Re-fetch**: when the newest activity is behind (or, when it cannot tell, is new since the last load of
  today), today's summary alone is fetched again 1, 3 and 10 minutes after it was noticed — 3 requests at most,
  once per activity — and the day is rebuilt from the cache. It stops as soon as the summary covers the
  activity. A turn is skipped while Today is not visible, offline or in Garmin's 429 cool-down
  (`android/docs/architecture.md` §3: never in the background, never during a cool-down, no retries).
- **Shown**: while it is behind and the re-fetch runs, the steps ring's sub-line reads **"Steps still syncing"**
  instead of "of 10,000", and TalkBack adds "Steps still syncing." to the ring's description. After the last
  re-fetch the label goes away even if the summary is still behind, so a wrong guess never sticks; the normal
  refresh rules take over.
- **Limitation**: the meaning of `wellnessEndTimeGmt` for today is read from the unofficial sync of the same
  `usersummary` service and the synthetic fixture, not yet from a live Personal API capture. If the Personal API
  always returned the end of the day, the check would say "caught up" and only the label would be missing.

## 6. Interactions

- **Tap targets:** every ring, the calories row, Distance, the sleep card, each vitals tile, each activity row and each
  below-the-fold card open their detail (`ux-metric-detail.md` entry points, 30D, the date kept). Each target is ≥ 48 dp
  with a ripple in its shape.
- **Swipe** left/right changes the day (pager), **pull** refreshes, and **tapping the Today tab again** scrolls to the top
  or jumps to today. Swipes, arrows and the picker keep the reader's place: the next day opens at the same card and
  offset (also Week/Month); only the tab reselect goes back to the top.
- **No long-press or edit mode** (D9).
- **Haptics:** one `VirtualKey` click on a tap on a vitals tile, the pull-to-refresh threshold, one `VirtualKey` click when a swipe lands on another day and one
  `Reject` double click when a swipe pulls past today or the oldest day (design.md §8).

## 7. Loading, empty and error states

> Empty, zero, not-synced, offline and error states are specified in `ux-empty-states.md`, which wins where
> the rows below differ; Today never shows a full-screen message.

| State | What shows | Mockup |
|---|---|---|
| First load, no cache | Each card shows its own skeleton **in its final layout** until its own data arrives, then fills in on its own (`ux-empty-states.md` §2): three ring *tracks* in their hues with no progress dot (a 0-length arc draws nothing), grey blocks for the numbers, the calories bar, the sleep card, three tiles and one activity row. No layout shift when a card arrives. | `home-loading-light.png` |
| Refreshing cached data | The surf-wave bar under the top bar, above the attribution line. Numbers do not count up again. | — |
| Today, sleep not synced yet (morning) | The sleep slot shows an **outlined** card: "Last night isn't in Garmin yet. Open Garmin Connect to sync your watch, then pull to refresh." plus an `OutlinedButton` **Open Garmin Connect ↗** (launches `com.garmin.android.apps.connectmobile`, or its Play Store page when it is not installed). Shown only for **today** before noon, when `dailySleep` has no data. Later in the day, or on a past day with other data, the compact "No sleep recorded" card takes the slot (`ux-empty-states.md` §4). | `home-morning-dark.png` |
| A ring value missing | The ring keeps its track with no arc; a counter shows `0` once the day loaded, an unknown value `—` with no unit and its reason on the unit line (`ux-empty-states.md` §2, §4). The row keeps three columns so that the composition does not jump. | — |
| A section failed | An inline `FailedCard` with the section title + Retry in the same slot; the other cards stay. | — |

## 8. Colour, light and dark

- All existing tokens are unchanged. **New identity token** `SaltboardColors.seriesCalories` ("sunset coral", from the app
  icon's board colours), fixed and never dynamic, like the other series colours:

| Token | Light | Dark | Contrast on surface / container / highest | Smallest CVD ΔE76 vs other series (Machado 2009, full severity) |
|---|---|---|---|---|
| `seriesCalories` | `#B83A4B` | `#FF8A80` | light 5.3 / 4.9 / 4.3 · dark 8.2 / 6.4 / 4.8 | light 13 (protan, vs steps) · dark 19 (tritan, vs intensity) |

  This is the same level as the existing light steps–battery pair (14). Calories is always labelled and never sits next to the steps
  ring in a chart. Add the row to design.md §2.1.

- **Dark mode** shows the hero and the cards on the same neutral surface. The resting segment is still a visible coral-brown at 35% (see `home-dark.png`).
- The goal badge's boards keep the icon colours in both modes (identity art).

## 9. Accessibility

- **TalkBack order:** top bar → attribution → Steps ring → Intensity ring → Body Battery ring → Calories → Distance →
  Sleep → tiles → activities.
  - Rings: "Steps, 10,412 of 10,000, goal met. Double-tap to view trend."
    The Body Battery ring adds its line: "Body Battery, 64 now. highest 88, lowest 31".
  - Body Battery & stress: "Body Battery & stress, Charged 60, Drained 45, highest 88, lowest 31", then the stress line.
  - Calories: "Calories so far, 2,990 kilocalories: 372 active, 2,618 resting." The bar is excluded.
  - Sleep: "Sleep, 7 hours 27 minutes, score 82, good. Garmin sleep need 7 hours 20 minutes, met. Deep 1 hour 21 …"
- **Font scale:** at 1.3 or more the ring sub-lines shrink (one line), the legend becomes 2 × 2, and the vitals
  tiles stand one under the other (§5.4). At 2.0 the rings stay 104 dp; numbers use `TextAutoSize` (minimum `titleSmall`) and never truncate.
- Icons are decorative (`contentDescription = null`); labels carry the meaning. Colour is never the only cue (arrow + word).
