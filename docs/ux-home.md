# Home (Today)

The Today tab and the Day screen of a past day: the same cards in the same order, which a person can change (§4.1). Replaces the Today priority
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
| D1 | One **default order** (§4), the same on today and on a past day; a card never moves by itself. | Answers, in order: *how active am I, what did I do, how much is left in me, how did I sleep, how am I doing.* A card stands where it stood yesterday: no surprises. |
| D2 | **One hero**: the steps on yellow, with the page's largest number and its only scene. | One thing leads; three equal rings lead nowhere. |
| D3 | Colour is a budget: yellow hero, blue Body Battery, purple sleep; the other cards are neutral with a coloured badge. | Colour says what a card is about and never carries meaning alone: name, glyph and badge shape do. |
| D4 | The day's activity stands **directly under the steps**, always, with a share button. | It is what people open the app for after a session. |
| D5 | Body Battery shows the **latest level with its time** and the curve of the day. | "Now" is only true while it is; a level from the morning says "at 06:40". |
| D6 | The "Tonight" sleep-need line shows only in the evening, with Garmin's suggested bedtime window when it is sane. | The window's meaning matches Garmin Connect (§3); the full card is on the Sleep detail (`ux-sleep-coach.md`). |
| D7 | Blood oxygen is a quiet row at the end. VO2max, fitness age and weight are on Me (`ux-me.md`); only a new VO2max estimate has a row, on its day. | They change slowly, so they are no part of a day. |
| D8 | An insight is one line in the card it concerns, at most one per card (§5.10). | The number and what it means are read together. |
| D9 | A person can **move and hide** the cards below the steps and the day's activity, on a page of its own ("Arrange Today", §4.1), not in an edit mode of Today. | Somebody who never looks at calories scrolls past them every day. The default stays one well-chosen layout, and a long press on Today never starts something by accident. |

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
| **Suggested bedtime window** | yes | `sleepNeed/nextSleepNeed.recommendedBedtimeStartMins/EndMins` (e.g. 50 / 70) and `sleepAlignment.optimalSleepWindowStart/End/MidpointMins` (e.g. −170 / 290 / 60): minutes after local midnight of the wake-up day (negative = the evening before; `ux-sleep-coach.md` §1). |
| Garmin's sleep coach text | no | `sleepScoreFeedback`/`Insight` are enum keys (e.g. `NEGATIVE_LATE_BED_TIME`), not the coach's prose. Not used on Home. |
| Training readiness / status | no (404) | Left out (product.md "Honest"). |
| A new VO2max estimate | yes | `maxmet/daily`: the day's `generic` / `cycling` `vo2MaxValue` |

**Bedtime window (D6):** read as "minutes after local midnight"
(negative = before midnight); shipped (`ux-sleep-coach.md`). **Still open:** check at midday whether today's
`bmrKilocalories` grows during the day or is already the full-day value. If it is the full-day value, the legend says
"resting (full day)" instead of the hero saying "so far".

## 4. Order and what must fit

The default; a person can change it from point 3 on (§4.1).

1. Steps (the hero, §5.1), or its hint card right below it when the day has no data (`ux-empty-states.md` §4)
2. The day's activity (§5.2)
3. Body Battery and intensity, two tiles side by side (§5.3)
4. Calories (§5.4)
5. Sleep (§5.5)
6. Resting HR, HRV and stress, three tiles (§5.6)
7. Heart rate over the day, then what Body Battery changed and how the stress splits (§5.7)
8. Blood oxygen, a new VO2max estimate (§5.8), then the disclaimer line

- On a phone of 411 × 914 dp at 100 % font the steps, an activity, Body Battery and intensity, calories and the start
  of sleep belong above the fold; "Data from Garmin" always does. On a narrower phone or with larger text cards move
  below it: nothing shrinks or is cut to keep them there (§9).
- One gap, 8 dp, between cards and between tiles.
- A tablet shows the same single column (`android/docs/design.md` §4).

### 4.1 Arrange Today

A page that moves the cards of Today and hides them, for every day alike. It opens from a quiet button at the end of
Today and of every other day, and from Settings → Today and weight.

What Today is made of, and what can be done with it:

| Block | Id | Fixed, movable, hideable | Why |
|---|---|---|---|
| Attribution line | | fixed | Garmin's name stands above the data on every screen |
| Update card, hint card, "Couldn't load", offline | | not in the list | They are messages about the page, not cards of it |
| Steps (§5.1) | | fixed, always shown | The one hero (D2) |
| The day's activity (§5.2), "+2 more", "Latest activity" | | fixed, always shown | Directly under the steps (D4) |
| Body Battery (half) | `body-battery` | movable, hideable | |
| Intensity (half) | `intensity` | movable, hideable | |
| Calories | `calories` | movable, hideable | |
| Sleep, with its insight and the "Tonight" line; "No sleep recorded" and the morning card in its place | `sleep` | movable, hideable | |
| Resting HR, HRV and stress, with their insight | `vitals` | movable, hideable, **one row** | The insight sums up the three |
| Heart rate over the day | `hr` | movable, hideable | |
| Body Battery change and stress split | `bb-stress` | movable, hideable, **one row** | One card of two parts that fail and load together |
| Blood oxygen | `spo2` | movable, hideable | |
| New VO2max estimate | `vo2-max` | movable, hideable | It shows only on the day of an estimate; the list says so |
| The button "Arrange Today", the disclaimer | | fixed, at the end | The way back when every card is hidden |

- **The list:** first the steps and the activity, "Always at the top", without a switch. Then every other card, the hidden
  ones too, with the badge and the name it has on Today, a switch and a handle. Weight is not in it: it is on Me, and
  "Show weight" rules it everywhere.
- **Moving:** drag the handle, or press the row long and drag; the row changes places with a neighbour once it covers half
  of it, and the list scrolls while the row is held beyond an edge. A tap on the handle opens a menu with "Move up" and "Move down" for
  a keyboard, Switch Access and anybody who does not drag; TalkBack has the two as actions of the row, which it reads as
  "Sleep, 3 of 9", and hears the new place after a move. The focus stays on the row, which stays in view.
- **Every change applies at once.** "Restore the default order" shows every card again as well; a snackbar says so and
  takes it back with "Undo".
- **Cards without data:** a card whose values are on none of the last 28 worn days stays in the list with "No data from your
  watch yet", so that nobody searches for it. It is read from the phone alone; the page asks Garmin for nothing. The vitals
  never say it, as the saved days do not tell whether there is an HRV.
- **Layout:** two halves that follow each other share a row, in their order; a half alone is a card as wide as the page. Only the
  arrangement decides that (hidden cards do not count), never what a day has data for, so a card keeps its size from day to day. A tablet
  has the same single column.
- **Hidden is hidden:** no reminder and no replacement, also when the card had something to say.
- **Stored** as ids in the settings (`today_order`, `today_hidden`), joined with dots, and only what differs from the default. An id that the
  app does not know is ignored, a repeated one counts once, and a card that is not named, as after an update, is shown after
  the card it follows by default. "Clear saved data" and signing out keep it, as they keep the other settings of the look; "Reset to defaults" restores it.

**Requests.** A hidden card asks for nothing that no shown card needs (`DayCalls.forCards`); the prefetched days and the
background refresh follow. Trends, Me and the details ask for their own data, whatever is hidden here.

| Request | Read by |
|---|---|
| Summary | always: steps, hint; Body Battery, intensity, calories, vitals, heart rate, Body Battery change and stress, blood oxygen |
| Activities | always: the day's activity, hint |
| Daily summaries of 28 days | always: a missing step goal, hint; intensity of the week, the usual of the vitals |
| Night | sleep; the hint, only while sleep is shown |
| Nights of 28 days | sleep (its insight) |
| HRV | vitals |
| Heart rate | heart rate; vitals (the resting HR where the summary has none) |
| Body Battery | Body Battery; Body Battery change and stress |
| VO2max | new VO2max estimate |

So sleep saves two requests a day, the vitals one, the VO2max row one; heart rate and Body Battery save theirs when both
of their cards are hidden, and the others none. With every card hidden a day costs three.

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
- **The bar** is drawn in `heroDay` (`android/docs/design.md` §2.1) on a track of the card's hue, at least 3:1. It fills once, on the
  day's first show of today; when a refresh replaces the hint card, the number counts up once. With animations removed
  both are simply there.
- **The scene** is a beach (`ux-art.md` §2.1) under a round top in the bottom end corner, drawn once and cached. It
  follows the phone's clock in five scenes from dawn to night, in both themes. Today and every earlier day have the same light, that of now;
  only the footprints belong to the day shown. Text never stands on it. It goes first when the effective width (window ÷ font scale) is below 340 dp,
  before any word gets smaller, and with "Surf art" off.
- **The footprints** on the beach repeat how near the goal is (`StepsModel.footprints`). The bar shows it exactly; the
  picture never rounds up and is hidden from TalkBack. A past day is measured by its own goal, and the number of footprints is
  that of the final count, without an animation.

  | Day | Footprints |
  |---|--:|
  | 0 steps, or no data | 0 |
  | from the first step | 1 |
  | 25 %, 50 %, 75 % of the goal | 2, 3, 4 |
  | goal met, or more | 5, the last one at the palm |
  | steps, but no goal | 3 |

### 5.2 The day's activity

- The newest activity of the day: glyph, name (its type when it has none), "7:30 AM, 1h 11m" over the distance, and at
  the end, with its unit small and light, the key value of its sport (pace, speed or heart rate, the one its row in
  Activities shows: `RowMetric`), and a 48 dp share button that opens the share image (`ux-activity-extras.md`). A
  name too long to stand beside the value goes over both, so the card stays one low row at 360 dp.
- The duration is written in hours and minutes (`Format.duration`; "<1m" under a minute) and read the same by
  TalkBack ("1 hour 11 minutes"): an `mm:ss` duration beside a 12-hour start time reads like a 24-hour time of day
  (#354). The start time, the duration and the distance never break across lines, in Japanese, Chinese and Korean either
  (`unbroken`); the line breaks between them or after the date. Texts and layout are those of the list's rows (`ActivityLine`).
- **Joined sessions** are one row with their totals ("Wakesurf, 2 parts"): it opens the joined view
  (`ux-activity-extras.md` §3.6), and its share button shares them together. Offers to join stay on the list and in the
  activity detail.
- "+2 more" under it opens the Activities list filtered to that day, where the day's totals are (`ux-activities.md`).
- **Today without an activity**: the newest one of an earlier day with "Latest activity" and its date, from the
  Activities cache (without a cache, one `activities/search` call with `limit=1`). A new user sees "No activities yet. Time to
  catch a wave?". A past day without activities has no card.

### 5.3 Body Battery and intensity

- **Body Battery** (blue block): the latest level; "now" when it was measured at most 30 minutes ago
  (`FreshnessLabel.OLD_DATA_MINUTES`), else "at 06:40"; "end of day" on a day that is over; no time when Garmin gives none.
  Under it "energy, of 100" and, along the bottom edge, the curve of the day with its highest and lowest value, a dot at
  the last sample and dots for the hours still to come; on a day that is over the dot stands clear of the card's round
  corner and the fill goes on to its edge. The values come from the heart-rate and stress data of the day
  that is already loaded, never from a request of their own. The API sends few Body Battery samples a day,
  so the level is dated by the end of the day's synced data (§5.9), not by the last sample.
- **Intensity** (neutral, green badge): "90 of 150", "active minutes this week" ("that week" on a past day; "on the day"
  when the earlier days of the week could not be loaded), a wavy bar and, when the goal is reached, "Goal met".
- The names stay whole in every language: beside the badge while they fit, under it otherwise
  (`CompactLayout.pairForm`), and one tile per row when the effective width is below 340 dp.
- One of the two alone (§4.1) is a wide card: the name beside the badge, a chevron, and a higher curve of the day
  (`CompactLayout.aloneForm`).

### 5.4 Calories

One low neutral card: badge, "Calories", the total and, at its side or under it, a bar of the active and the resting part
with both numbers in words. Arithmetic as in `ux-activity-extras.md` §6: the total is `activeKilocalories +
bmrKilocalories` when both exist, else `totalKilocalories`; resting = round(total) − round(active), so the parts add up to
the shown total. Without a sensible pair (resting missing or 0, active below 0, resting above the total) there is no
bar. TalkBack says "Calories so far" on today. A tap opens `DetailMetric.Calories` with all
calories, so the page starts with the number of the card (`ux-metric-detail.md`, "Two parts").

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
  highest value, on the same line while they fit; an axis at round steps
  (`curveTicks`) that holds all of them, as the day's extremes in the API's answer can lie outside the samples of the curve;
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
- **New VO2max estimate**: Garmin's whole number and its sport, only on the day the estimate was made. Most days have
  none, so nothing stands in for the row while it loads, and a failure is not reported. A tap opens the VO2max detail.

### 5.9 Steps still syncing after a new activity

The API can list an activity while the day's summary still ends before it, so Today briefly shows a new run with
the steps from before it.

- **Detection** (today only): the daily summary's `wellnessEndTimeGmt` is where its wellness data ends — for a
  whole day midnight, for today an earlier time (`usersummary_daily_early_morning.json`: 00:28 shortly after
  midnight). `lastSyncTimestampGMT` is `null` in the fixtures and used only when present. The newest activity of the
  day ends at `beginTimestamp` (else `startTimeGMT`) + elapsed time. It is **behind** when it ended more than
  2 minutes after the summary's end (the API gives the end in whole minutes; the uploading sync comes after the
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
  offset (also on Trends); only the tab reselect goes back to the top.
- **No long-press or edit mode** (D9): the cards are arranged on a page of its own (§4.1).
- **Haptics** (design.md §8): one `VirtualKey` click on every tap that opens a page or changes the day, and when a swipe lands
  on another day; the pull-to-refresh threshold; one `Reject` double click when a swipe pulls past today or the oldest day.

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

- **TalkBack order:** top bar → attribution → the cards in the order of the page, each one stop, read in words:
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
