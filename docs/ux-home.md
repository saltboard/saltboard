# Home (Today)

The Today tab and the Day screen of a past day: the same cards in the same fixed order. Replaces the Today priority
list in `product.md` §3 and the Today part of `android/docs/design.md` §4 where they differ. The values in the
examples are made up. Colours, type and shapes: `android/docs/design.md` §2; the design review behind this page:
`design-review/2026-12-redesign.md`.

## 1. Why this layout

A day is read in a glance: one number that stands out, then the state of the body, then the rest in the order a
person asks. So Today has **one strong card** (the steps), **two coloured blocks** (Body Battery now, last night's
sleep) and everything else on calm neutral cards whose topic shows in the badge. What someone did today stands directly
under the steps. Every value is compared with the person's own usual in words (`health.md`), and what the app
notices is said in the card it is about, never in a card of its own.

## 2. Decisions in one place

| # | Decision | Why |
|---|---|---|
| D1 | The order is **fixed** (§4) and the same on today and on a past day. | Answers, in order: *how active am I, what did I do, how much is left in me, how did I sleep, how am I doing.* Fixed order means no surprises. |
| D2 | **One hero**: the steps on yellow, with the page's largest number and its only scene. | One thing leads; three equal rings lead nowhere. |
| D3 | Colour is a budget: yellow hero, blue Body Battery, purple sleep; the other cards are neutral with a coloured badge. | Colour says what a card is about and never carries meaning alone: name, glyph and badge shape do. |
| D4 | The day's activity stands **directly under the steps**, always, with a share button. | It is what people open the app for after a session. |
| D5 | Body Battery shows the **latest level with its time** and the curve of the day. | "Now" is only true while it is; a level from the morning says "at 06:40". |
| D6 | The "Tonight" sleep-need line shows only in the evening, with Garmin's suggested bedtime window when it is sane. | The window's meaning matches Garmin Connect (§3); the full card is on the Sleep detail (`ux-sleep-coach.md`). |
| D7 | Blood oxygen, weight, VO2max and fitness age are quiet rows at the end. | They change slowly, so they are not glance values. |
| D8 | An insight is one line in the card it concerns, at most one per card (§5.10). | The number and what it means are read together. |
| D9 | No customisation (hide/reorder), except "Show weight". | One well-chosen layout. |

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

## 4. Order and what must fit

1. Steps (the hero, §5.1), or its hint card right below it when the day has no data (`ux-empty-states.md` §4)
2. The day's activity (§5.2)
3. Body Battery and intensity, two tiles side by side (§5.3)
4. Calories (§5.4)
5. Sleep (§5.5)
6. Resting HR, HRV and stress, three tiles (§5.6)
7. Heart rate over the day, then what Body Battery changed and how the stress splits (§5.7)
8. Blood oxygen, weight, VO2max, fitness age (§5.8), then the disclaimer line

- On a phone of 411 × 914 dp at 100 % font the steps, an activity, Body Battery and intensity, calories and the start
  of sleep belong above the fold; "Data from Garmin" always does. On a narrower phone or with larger text cards move
  below it: nothing shrinks or is cut to keep them there (§9).
- One gap, 8 dp, between cards and between tiles.
- A tablet shows the same single column (`android/docs/design.md` §4).

## 5. The cards

```text
╭ 👣 Steps                                   › ╮  hero: yellow, extraLarge corners
│    3.1 km on foot ›                          │  its own target: opens the distance
│ 4,026                               ╭─────╮ │  displayLarge
│ of 8,000                            │scene│ │  beach, end edge, never under text
│ ▬▬▬▬▬▬▬▬▭▭▭▭▭▭▭▭                    ╰─────╯ │
╰──────────────────────────────────────────────╯
╭ 🏄 Wakesurf                          (share) ╮  the day's newest activity
│    12:10, 1:12:04              22.5 km/h    │
│    6.4 km                      Max speed    │
│ +2 more                                    › │
╰──────────────────────────────────────────────╯
╭ ▯ Body Battery ───╮╭ ⚡ Intensity ───────────╮
│ 64 now            ││ 90 of 150              │
│ energy, of 100    ││ active minutes this week│
│ ◜88◝__31__◞●┄┄┄┄┄ ││ ∿∿∿∿∿∿∿∿∿──────        │
╰───────────────────╯╰────────────────────────╯
╭ 🔥 Calories 1,337 kcal  ▬▬▭▭▭▭▭▭▭ 211 · 1,126 › ╮
╭ 🌙 Sleep                    23:38 – 07:19 › ╮  purple block
│ 7h 16m                 (Last night: Good 82) │
│ ████▒▒▒▒▒▒▒▒▓▓▓▓░                            │
│ Deep 1h 44m  Light 3h 55m  REM 1h 37m  Awake │
╰──────────────────────────────────────────────╯
╭ Resting HR ╮╭ HRV ───────╮╭ Stress ─────────╮
```

### 5.1 Steps

- **Hero tone** (`SaltboardTheme.topics.hero`), `extraLarge` corners. The header has the badge, "Steps", the distance on
  foot ("3.1 km on foot") and a chevron; the distance is left out when it is 0 or unknown.
- **Two targets:** the card opens the steps, the line with the distance, which has a small chevron of its own, opens the
  distance. The line's target is 48 dp high and reaches over the lines around it, so the card is no taller for it.
- **The number** (`displayLarge.metricNumber()`) shrinks only where even one line of it does not fit.
- **The line under it** says one thing: why the value is missing; else "Steps still syncing" (§5.9); else "of 8,000";
  or, once the goal is reached, a check and "Goal of 8,000 met". No confetti, no badge: it is said and the bar is full.
  Without a goal there is neither line nor bar.
- **The bar** is drawn in the card's text colour on a track of the same hue, at least 3:1. It fills once, on the
  day's first show of today; when a refresh replaces the hint card, the number counts up once. With animations removed
  both are simply there.
- **The scene** is the app's surf scene (`ux-art.md` §2) under a round top in the bottom end corner, day or night by
  the theme, drawn once and cached. Text never stands on it. It goes first when the effective width (window ÷ font
  scale) is below 340 dp, before any word gets smaller, and with "Surf art" off.

### 5.2 The day's activity

- The newest activity of the day: glyph, name (its type when it has none), "7:30 AM, 1:11:32" over the distance, and at
  the end, with its unit small and light, the key value of its sport (pace, speed or heart rate, the one its row in
  Activities shows: `RowMetric`), and a 48 dp share button that opens the share image (`ux-activity-extras.md`). A
  name too long to stand beside the value goes over both, so the card stays one low row at 360 dp.
- **Joined sessions** are one row with their totals ("Wakesurf, 2 parts"): it opens the joined view
  (`ux-activity-extras.md` §3.6), and its share button shares them together. Offers to join stay on the list and in the
  activity detail.
- "+2 more" under it opens the Activities list filtered to that day, where the day's totals are (`ux-activity-summaries.md`).
- **Today without an activity**: the newest one of an earlier day with "Latest activity" and its date, from the
  Activities cache (without a cache, one `activities/search` call with `limit=1`). A new user sees "No activities yet. Time to
  catch a wave?". A past day without activities has no card.

### 5.3 Body Battery and intensity

- **Body Battery** (blue block): the latest level; "now" when it was measured at most 30 minutes ago
  (`FreshnessLabel.OLD_DATA_MINUTES`), else "at 06:40"; "end of day" on a day that is over; no time when Garmin gives none.
  Under it "energy, of 100" and, along the bottom edge, the curve of the day with its highest and lowest value, a dot at
  the last sample and dots for the hours still to come. The values come from the heart-rate and stress data of the day
  that is already loaded, never from a request of their own. Garmin sends few Body Battery samples a day and none while the
  level stands still, so the level is dated by the end of the day's synced data (§5.9), not by the last sample.
- **Intensity** (neutral, green badge): "90 of 150", "active minutes this week" ("that week" on a past day; "on the day"
  when the earlier days of the week could not be loaded), a wavy bar and, when the goal is reached, "Goal met".
- The names stay whole in every language: beside the badge while they fit, under it otherwise
  (`CompactLayout.pairForm`), and one tile per row when the effective width is below 340 dp.

### 5.4 Calories

One low neutral card: badge, "Calories", the total and, at its side or under it, a bar of the active and the resting part
with both numbers in words. Arithmetic as in `ux-activity-extras.md` §6: the total is `activeKilocalories +
bmrKilocalories` when both exist, else `totalKilocalories`; resting = round(total) − round(active), so the parts add up to
the shown total. Without a sensible pair (resting missing or 0, active below 0, resting above the total) there is no
bar. TalkBack says "Calories so far" on today. A tap opens `DetailMetric.ActiveKcal`.

### 5.5 Sleep

- **Purple block.** The badge, beside it "Sleep" with bed and wake time in the Time format setting (`ux-units.md` §6),
  a chevron.
- Under that line, still beside the badge, the time asleep (`headlineLarge`) and at its end Garmin's verdict in a chip:
  "Last night: Good 82" ("That night" on a past day); the chip goes under the time where both do not fit. Below an
  effective width of 340 dp the time asleep stands under the header instead.
  Without a word "Score 82"; without a score "Score not recorded by this device".
- **The stages** as one stacked bar, each at its own height as well as its own shade (deep tallest, awake
  lowest), ordered deep, light, REM, awake: totals, not a timeline (§3: the Personal API has none, and none is
  faked). The legend names each with its time. The minutes are rounded so that deep, light and REM add up to the time
  asleep above them.
- The night's insight (§5.10), if any, in one line.
- **Tonight** (D6): on today only, from 18:00 until midnight, when Garmin has a need for tonight: "Tonight: Garmin sleep need
  7h 10m", with the bedtime window when it is sane (`ux-sleep-coach.md` §4).
- Garmin's need of the shown night and what it is made of are on the Sleep detail, which a tap opens.

### 5.6 Resting HR, HRV and stress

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
- An insight about the three (§5.10) stands in one line under them.

The row always keeps its three tiles: a missing value shows `—` with its reason and still opens its metric
(`ux-empty-states.md` §4). The loading row has the height of the row it stands for.

### 5.7 Heart rate, Body Battery change and stress split

- **Heart rate** (neutral): under the title, today, "82 bpm at 14:00", the latest sample with its time; the lowest and
  highest value, on the same line while they fit; an axis that holds all of them, as Garmin takes the extremes from finer
  data than the samples of the curve;
  the line of the day with a dot at the last sample and the resting heart rate dashed. A gap in the samples is a gap in the line.
- **Body Battery, change today**: "+60 charged" and "−45 drained", each over its bar (the longer one is full), then
  "High 88 at 06:00" and "Low 31 at 11:30".
- **Stress, so far today**: one bar of the shares rest, low, medium and high with "Not measured" for the rest of the
  day. The shares are whole numbers that add up to 100. **Medium is striped**, so it is not told from its neighbours by
  colour alone, and the legend names every share.
- A device that measures only one of the last two gives that one the whole width; without either the row is left out.

### 5.8 Quiet rows

Outlined rows on the page's colour (`QuietRow`): glyph, name, value, and in small text the date or range that belongs to it.

- **Blood oxygen**: the average, and the lowest reading. Left out when there is none.
- **Weight**: the latest weigh-in on or before the day (`LatestWeighIn`), of any age up to 5 years. The day's own
  weigh-in shows as it is (with its time when the day has two or more). Without one, the latest earlier weigh-in
  shows muted, with **"Last weigh-in 3 Dec"** (`Format.weighInDate`: the year when not this year), so it never reads
  as that day's; more than 30 days old (`WeighInAge`), the history icon stands before that line, as in the Weight
  detail. TalkBack reads the date with the month spelled out. Where it comes from: the weigh-in the day's own
  request names (Garmin's `previousDateWeight`, about 31 days before the day's 28-day bucket; no extra request),
  else the Weight detail's backwards search (`WeighInSearch`, `ux-metric-detail.md` "Weight"; same blocks and
  cache keys, so the detail opened from here, or Today after the detail, asks nothing again). The search runs in
  its own job: the day never waits for it; the row shows a cached answer at once, otherwise it appears in its slot
  when the search answers. Its cost: one request per 364-day block it has to read, newest first, stopping at the
  block with the weigh-in (an 11-month-old weigh-in: 1 or 2 requests), at most 6 when there is none in 5 years; each
  block is read once its last day has settled (the newest block's key moves once per 28 days). The blocks are quiet
  reads: a 429 fails the search at once and the row shows the inline Retry card (never "no weigh-in"); an answer is
  kept. The row is left out when the search finds none and when "Show weight" is off, which also means no search at all.
- **VO2max and fitness age** (`ux-fitness-metrics.md` §2.1), **every day**: the latest VO2max estimate on or before the
  day with its date and its change over 90 days, and the day's fitness age, or, when Garmin has none for the day, the
  latest of the 7 days before it, muted with "Updated 30 Nov". Each is left out when missing; a failure with nothing
  cached shows the inline Retry card.

### 5.9 Steps still syncing after a new activity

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
- **Shown**: while it is behind and the re-fetch runs, the line under the steps reads **"Steps still
  syncing"** instead of "of 10,000", and TalkBack reads it after the count. After the last
  re-fetch the label goes away even if the summary is still behind, so a wrong guess never sticks; the normal
  refresh rules take over.
- **Limitation**: the meaning of `wellnessEndTimeGmt` for today is read from the unofficial sync of the same
  `usersummary` service and the synthetic fixture, not yet from a live Personal API capture. If the Personal API
  always returned the end of the day, the check would say "caught up" and only the label would be missing.

### 5.10 Insights

One line in the card an insight is about, at most one per card; the rules are in `health.md` §4.

| Card | Rules, the first that applies |
|---|---|
| Sleep | R3 (a night under 6 hours), R4 ("Last 7 nights: 3 under 7 hours") |
| Resting HR, HRV and stress | R1, R2, R10, R7 |
| Activity | R8 (heat) |
| Intensity | R5 is the tile's "Goal met"; R6 needs no line, as the tile always shows how much of the goal is done |

## 6. Interactions

- **Tap targets:** every card, tile and row opens its detail (`ux-metric-detail.md` entry points, 30D, the date kept);
  the activity opens the activity (container transform, design.md §2.4). Each target is ≥ 48 dp with a ripple in its
  shape. Two cards have more than one: the steps (the distance, §5.1) and the activity (share, "+2 more").
- **Swipe** left/right changes the day (pager), **pull** refreshes, and **tapping the Today tab again** scrolls to the top
  or jumps to today. Swipes, arrows and the picker keep the reader's place: the next day opens at the same card and
  offset (also Week/Month); only the tab reselect goes back to the top.
- **No long-press or edit mode** (D9).
- **Haptics:** one `VirtualKey` click on a tap on a tile, the pull-to-refresh threshold, one `VirtualKey` click when a swipe
  lands on another day and one `Reject` double click when a swipe pulls past today or the oldest day (design.md §8).

## 7. Loading, empty and error states

> Empty, zero, not-synced, offline and error states are specified in `ux-empty-states.md`, which wins where
> the rows below differ; Today never shows a full-screen message.

| State | What shows |
|---|---|
| First load, no cache | Each card shows its own skeleton **in the size and colour of the loaded card** until its own data arrives, then fills in on its own (`ux-empty-states.md` §2). The two tiles of a row load apart. No layout shift when a card arrives. |
| Refreshing cached data | The surf-wave bar under the top bar, above the attribution line. Numbers do not count up again. |
| Today, sleep not synced yet (morning) | The sleep slot shows an **outlined** card: "Last night isn't in Garmin yet. Open Garmin Connect to sync your watch, then pull to refresh." plus an `OutlinedButton` **Open Garmin Connect ↗** (launches `com.garmin.android.apps.connectmobile`, or its Play Store page when it is not installed). Shown only for **today** before noon, when `dailySleep` has no data. Later in the day, or on a past day with other data, the compact "No sleep recorded" card takes the slot (`ux-empty-states.md` §4). |
| A value missing | `—` with its reason in words and no bar or curve; a counter shows `0` once the day loaded (`ux-empty-states.md` §2, §4). The card keeps its place. |
| A section failed | An inline `FailedCard` with the section title + Retry in the same slot; the other cards stay. |

## 8. Colour, light and dark

The hero, block and data tones and their contrast are in `android/docs/design.md` §2.1; `TopicColorsTest` holds text to
4.5:1 and data shapes to 3:1 in light and dark. They are fixed: dynamic colour changes neither. What colour says is
always said a second way: stages by height and name, medium stress by stripes and name, a topic by badge shape, glyph and name.

## 9. Accessibility

- **TalkBack order:** top bar → attribution → the cards in the order of §4, each one stop, read in words:
  - "Steps, 4,026 of 8,000", then its second stop "3.1 kilometers on foot"; "Steps, 10,412 of 10,000, Goal of 10,000
    met".
  - "Body Battery, 64, now, energy, of 100, highest 88, lowest 31"; "Intensity, 90 of 150, active minutes this week".
  - "Calories so far, 1,337 kilocalories: 211 active, 1,126 resting".
  - "Sleep, 7 hours 16 minutes. 23:38 – 07:19. Last night: Good 82. Deep 1 hour 44 minutes, …".
  - The activity card has a stop for the activity, "Share", its insight if it has one, and "+2 more". The heart-rate chart can also be stepped
    through point by point.
- **Font scale:** nothing is cut at 320, 360 and 411 dp and at 100, 130 and 200 % in any language
  (`TodayUpperCardsFitTest`, `TodayLowerCardsFitTest`). In this order the page makes room: the hero's scene leaves,
  labels go under their badge, tiles stand one under the other, legends take one entry per line. A single word that is
  still wider than its line makes its text smaller, never below its size at 100 % (`WholeWordsText`).
- Icons are decorative (`contentDescription = null`); labels carry the meaning. Colour is never the only cue.
