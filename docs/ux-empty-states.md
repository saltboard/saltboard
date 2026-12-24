# Empty, zero and not-synced states

Platform-neutral: the same states, rules and copy everywhere. Rule in one line: never an empty screen.

It **takes precedence over** every other document that describes these states; `ux-home.md` §7, `product.md`
"Empty", `ux-metric-detail.md` § States and `android/docs/design.md` §4 "States for all tabs" summarize it and
point here.
`health.md` §1 "Missing is not zero" still holds for **averages, baselines, trends and charts**; this spec only
adds when a counter may be *displayed* as 0 (§2).

Why: an empty "No data for this day" screen reads as broken. Better show 0 steps than nothing, plus a hint like "wear
your watch; once it syncs with Garmin Connect your data appears here".

## 1. Principles

1. **Today never shows a full-screen message.** The layout of `ux-home.md` §5 is always there: the steps, the hint or the day's activity,
   Body Battery and intensity, calories, the vitals. Missing values become `0` or `—` inside that layout. (Exceptions: sign-in needed →
   Login, as now. Nothing else.)
2. **Zero is a value, dash is "unknown".** `0` only where 0 is the true count (§2). `—` where Saltboard does not know.
   Never fake a number, never show yesterday's value as today's.
3. **Always say why.** Every `—` has a reason in words next to it ("not synced", "no reading", "offline").
4. **One hint card at a time** explains the screen-wide situation and offers the one useful action, usually
   **Open Garmin Connect**. Cards never repeat the hint's sentence.
5. **Light surf tone where nothing is wrong** (new user, a day off); **plain words for errors** (offline, failures),
   as in `android/docs/design.md` §10.
6. Week, Month and metric detail follow the same rules: structure stays, empty parts say why.
7. **The attribution stays.** Every data screen (Today, Week, Month, metric detail, Activities, activity detail)
   shows it right under its title in every state: loaded, loading, offline, failed, rate limited and empty; notes and
   hint cards sit below it. The source is known before any data, so the line never waits for the network. An
   activity names its device (`GarminSourceLabel`): "Data from Garmin" until the model is known, in the height of
   that text, so a model that arrives later never moves the screen (a model too long for those lines leaves "Data
   from Garmin" whole on screen, never cut with "…"; TalkBack still reads the model).

### 1.1 The state of the data is said once

The attribution line of the other screens (`DataSourceLine`) also says how old the data is. Each state has one place:

| State | What says it |
|---|---|
| Up to 30 minutes old (`FreshnessLabel.OLD_DATA_MINUTES`) | nothing: "Data from Garmin" |
| Older | "Data from Garmin · as of 06:40"; on another day "as of Dec 21, 06:40" |
| Offline with saved data | "Data from Garmin · Offline · saved 06:40", whatever the age; "Offline · showing saved data" for a past period, which no longer changes, and on a metric detail |
| A refresh in flight | the pull indicator after a pull, a tap on the line or Retry; the wavy bar for an automatic one |
| A refresh the person asked for failed, or HTTP 429, with saved data on screen | the snackbar with Retry; the age stays in the line |
| Nothing to show: offline, failed, HTTP 429 | the hint card (Activities: the full-screen state); the line says only the source, and no snackbar repeats the card |
| The key was rejected | Login, with its message |

- The age is when Saltboard fetched the data, not when the watch synced. It is settled when data arrives, when a refresh
  ends and when the screen resumes (`rememberSourceStatus`), never by the passing of time: the line does not change
  while someone reads.
- An automatic refresh that fails is silent: the age tells how old the data is.
- Status and badge move under the source when they do not fit beside it, and long text wraps. The change of height is
  animated.
- A tap on the line refreshes, as a pull does (TalkBack: "double-tap to refresh").
- Today, this week and this month have an age; closed periods are final and have none.

## 2. Skeleton vs placeholder vs zero

| | When | Looks like | Never |
|---|---|---|---|
| **Skeleton** | Per card: the first request for this card's data is in flight and nothing is cached for it (`android/docs/architecture.md` §3 "Per-card loading"). | The final layout of the card, in its size, with blocks where numbers and text will be, on Today also in the card's colour (`ux-home.md` §7). No text, no hint card. TalkBack: one node per loading card ("Loading sleep"); while every card is loading, one screen node ("Loading today") replaces them. | Shown after the card's request has finished, failed or timed out. Never used to mean "no data". Never screen-wide once any card has data. |
| **Placeholder `—`** | The value is **unknown**: not synced yet, no reading for that day, the request failed, offline with no cache. | Same slot and size as the number; `—` in the number style at `onSurfaceVariant`, **no unit**, a reason line under it. No bar and no curve. | Mixed with a unit ("— ms"), drawn as an empty space, or used for a known 0. |
| **Zero `0`** | The value is a **counter** and Saltboard knows the day (see below). | A normal number; an empty goal bar; bar with a 2 dp baseline tick in charts. | Used for a measurement (Body Battery, heart rate, HRV, stress, SpO2, sleep, weight, VO2 max). |

**Counters** (may show 0): steps, distance, floors, active kilocalories, intensity minutes (day and week), activity
count and activity time, period totals.
**Measurements** (never 0 unless Garmin reports 0): Body Battery, resting HR, HRV, stress, SpO2, respiration, sleep
(duration, score, stages), weight, VO2 max, fitness age. Body Battery 0 from Garmin is shown as 0 (it is real).

A counter shows `0` when **the day loaded successfully** (Garmin answered for that date), whether or not the watch
recorded anything, because "Garmin has counted 0 so far" is true. It shows `—` only when the day did not load
(offline/error with no cache). Charts and averages keep the existing rule: a day with 0 steps counts as "not worn"
and is left out of averages, baselines and trends (`TrendsAggregation.stepsOrNull`).

## 3. Day classification (pure logic, unit-tested)

The ViewModel derives one `DayDataState` per shown day; the cards read it. Inputs: the date vs today, the clock,
whether the summary/sleep requests succeeded, the summary's `includesWellnessData` and values, the 28-day context,
cached activities, and network state.

| State | Rule | Hint card (§5) |
|---|---|---|
| `Loading` | first request in flight, no cache | none (skeleton) |
| `SignInNeeded` | auth error | — (go to Login, as now) |
| `OfflineNoCache` | network error and nothing cached for the day | Offline |
| `FailedNoCache` | other error (5xx, parse) and nothing cached | Couldn't reach Garmin |
| `RateLimitedNoCache` | HTTP 429 and nothing cached | Garmin needs a pause |
| `NewUser` | today, no wellness data in the 28-day context **and** no activity in cache or `activities/search` (`limit=1`) | Welcome |
| `TodayNothingSynced` | today, summary missing **or** `includesWellnessData == false` **or** steps, intensity and Body Battery all null; and no sleep for last night | Not synced yet |
| `TodaySleepMissing` | today, before 12:00, summary has data, no sleep | the existing morning sleep card (`ux-home.md` §7) |
| `RecentDayNoData` | 1–2 days before today, no wellness data and no sleep | Nothing from your watch yet |
| `OldDayNoData` | 3+ days before today, no wellness data and no sleep | No watch data for this day |
| `Partial` / `Full` | anything else | none |

A hint card is decided only once the parts its state reads (summary, sleep, the 28-day context, activities) have
settled (loaded or failed); until then no hint card shows, so a late part never flashes a wrong hint.

With a **cache** and an error, the cached day shows as normal and section 1.1 says where the
error shows; no hint card. A refresh that brings data removes the hint card with
`MaterialTheme.motionScheme.defaultEffectsSpec()` (fade + size), and the cards' numbers count up as on first load.

**Future days** are not reachable: forward is disabled on today, the date picker and Month cells stop at today,
and a date after today that arrives anyway (deep link, the clock or time zone changing while the app is open) is
clamped to today without a message. **Very old days:** back stops at `MAX_DAYS_BACK` (3 years) as now; days before
the user's first Garmin data are simply `OldDayNoData`.

**Dev verification (before shipping):** on a real account, capture `usersummary/daily` for today right after midnight
before any sync, and for a day the watch was not worn. Confirm what Garmin returns there (no record, `null` values,
or zeros with `includesWellnessData: false`) and whether `bmrKilocalories` is filled. Also check whether
`lastSyncTimestampGMT` is ever non-null in the Personal API; if it is, the hint card adds "Last watch sync 06:12"
(otherwise never guess a sync time). Add the captured shapes as synthetic fixtures under `fixtures/personal-api/`.

**Findings.** No live capture was possible from the dev environment, so the shapes come from the
repo's own data (the unofficial sync of the same `usersummary` service) and the Personal API comparison
(the maintainers' Personal API notes):

- *Before the morning sync* Garmin already answers with a record for today: `includesWellnessData: true`, small
  counters (tens of steps, a few metres), `activeKilocalories: 0` and `bmrKilocalories` **pro-rated to the time
  so far** (about 40 kcal shortly after midnight), Body Battery, stress and resting HR present. Saltboard therefore
  shows those real small numbers (state `Partial`, or `TodaySleepMissing` before noon), not the "Not synced yet"
  card; that card is for a summary that is missing or has no watch data. Synthetic fixture:
  `fixtures/personal-api/usersummary_daily_early_morning.json`.
- *A day the watch was not worn*: the sync skips days without data, so this shape is **not captured yet**. The
  classifier treats a missing record, all-null counters and `includesWellnessData: false` alike; the assumed
  shape (flag off, counters null, BMR for the whole day) is the synthetic fixture
  `fixtures/personal-api/usersummary_daily_no_wellness.json`. Re-check on a real account and update the fixture.
- `lastSyncTimestampGMT` is filled by the unofficial API but `null` in the committed Personal API fixture (whose values are
  synthetic, so this is not conclusive). Until a real Personal API capture shows it, the hint card does **not**
  show "Last watch sync" (never guess a sync time).

## 4. Today, card by card

Fixed order (`ux-home.md` §4) with **one slot** for the hint, directly under the steps: steps → **hint slot** →
activity → Body Battery and intensity → calories → sleep → vitals → the rest. When a whole-day hint shows (`TodayNothingSynced`, `NewUser`, `Offline…`,
`Failed…`, `RecentDayNoData`, `OldDayNoData`) it **stands in for the sleep card** (sleep is part of what is
missing). `TodaySleepMissing` uses the sleep card's own morning variant in the same slot.

| Card / value | Synced data | Today, not synced | Past day, no data | Offline / error, no cache |
|---|---|---|---|---|
| **Steps** | value | `0` + "of 10,000" | `0` + "of 10,000" | `—` + "of 10,000" |
| **Intensity** (week) | value | the week's known sum (earlier days) + today's 0; `0` if nothing | same rule for that week | `—` |
| **Body Battery** | value, its time, the curve | `—` + "not synced", no curve | `—` + "no reading", no curve | `—` + "offline" (or "not loaded"), no curve |
| **Calories** | total + bar + legend | `0 kcal`, no bar, caption "Active and resting appear after a sync" | Garmin's total if any (often resting only); caption "Resting only: Garmin's estimate" when active is 0; else `0` | `—`, no bar, no caption |
| **Distance on foot** | value | left out | left out | left out |
| **Step goal** ("of 10,000") | the day's `dailyStepGoal` | the latest known goal from the 28-day context; hidden if none | the day's goal, else latest known | latest cached goal, else hidden |
| **Sleep card** | as `ux-home.md` §5.5 | replaced by the hint card | replaced by the hint card | replaced by the hint card |
| **Sleep, after 12:00 / past day with other data** | — | compact card (56 dp): moon, "Sleep", "No sleep recorded last night", chevron → Sleep detail | compact: "No sleep recorded for this night" | — |
| **Resting HR / HRV / Stress tiles** | value + context | all three kept: `—` + "not synced" | `—` + "no reading" | `—` + "offline" (or "not loaded") |
| **Activity** | the day's list | "Latest activity · ‹date›" (as now); `NewUser`: card with "No activities yet. Time to catch a wave?" | hidden (as now) | hidden |
| Heart rate, Body Battery change and stress split, blood oxygen, weight | shown with data | hidden | hidden | hidden |
| **Fitness** (VO2 max, fitness age) | as now ("as of ‹date›") | as now: last known value with its date; hidden if none | as now | from cache, else hidden |
| Attribution | "Data from Garmin", with the age when it is old (§1.1) | same (Saltboard's fetch time, not the watch's) | "Data from Garmin" | "Data from Garmin" |

A tile or card with `—` stays tappable and opens its metric detail (history may exist even when today has none).
The vitals row always keeps its three tiles.

### 4.1 Hint card

- **Look (Android, M3E):** an outlined card (`OutlinedCard`, 1 dp `outlineVariant`, `shapes.extraLarge`) on
  `surface`, full width, padding 16–20 dp. Leading 40 dp circle: `secondaryContainer` with a 24 dp icon in
  `onSecondaryContainer` for "info" states (watch with sync arrows), `surfaceContainerHighest` + `onSurfaceVariant`
  for errors (CloudOff, ErrorOutline). Title `titleMedium`, body `bodyMedium` in `onSurfaceVariant`, then one action.
  **Open Garmin Connect** is an `OutlinedButton` with a trailing 18 dp "open in new" icon; Retry is a
  `FilledTonalButton` with a refresh icon; "Go to today" is a `FilledTonalButton`. The caption under the button is
  `bodySmall`.
- **Welcome variant** (`NewUser`) adds the surf postcard on top: the full-mode scene (`SurfScene`, the `Postcard`
  variant) as an 84 dp band clipped to the card's top corners, text below it, never on it
  (`ux-art.md`1–3). With "Surf art" off the band is left out.
- **Open Garmin Connect** launches `com.garmin.android.apps.connectmobile` (its launcher intent, found through the
  `<queries><package/>` entry; Android 11+ hides the package without it), then a Connect link handed to the app; if
  it is not installed, its Play Store page, then the Connect website (`garminConnectTargets`, `core/ui/Browser.kt`). It is a link out, never a write (`AGENTS.md`).
- **Never dismissible**: it goes away when its state ends. It is not a snackbar and not a banner.
- No emoji in hint copy (TalkBack would read them aloud).

### 4.2 Copy (English, `strings_today.xml` / String Catalog)

| State | Title | Body | Action | Caption |
|---|---|---|---|---|
| Not synced yet | Not synced yet | Wear your watch — once it syncs with Garmin Connect, your data shows up here. | Open Garmin Connect | Then pull down to refresh. |
| Welcome | Surf's up! Your first wave is on its way | Wear your watch and sync it with Garmin Connect. Steps, sleep and Body Battery show up here after the first sync. | Open Garmin Connect | — |
| Sleep missing (morning) | Sleep | Last night isn't in Garmin yet. Open Garmin Connect to sync your watch, then pull to refresh. (existing) | Open Garmin Connect | — |
| Recent day, no data | Nothing from your watch yet | If you wore it on ‹Thu, 3 Dec›, sync it with Garmin Connect and pull down to refresh. | Open Garmin Connect | — |
| Old day, no data | No watch data for this day | Your watch sent nothing for ‹Tue, 3 Nov›. A day off the water? | Go to today | — |
| Offline, no cache | You're offline | Today's numbers load when you're back online. Nothing on this phone yet. | Retry | — |
| Failed, no cache | Couldn't reach Garmin | Garmin didn't answer. Your data is safe there — try again in a moment. | Retry | — |
| Rate limited, no cache | Garmin needs a pause | Too many requests for now. Saltboard tries again at ‹14:05›. | (none; Retry is disabled until then) | — |

Reason lines of cards and tiles: "not synced", "no reading", "offline", "not loaded" (failed). Calories captions: "Active and resting appear after a sync", "Resting only: Garmin's estimate".
Week/Month and detail copy is in §6–7.

## 5. Week and Month

No full-screen "No data for this period". The period's cards keep their frames:

- **Hint card** (same component) under the attribution, at the top, only when the **whole** period has no data:
  - current period: **"Nothing synced this week yet"** / "…this month yet" — "Wear your watch — once it syncs with
    Garmin Connect, your week fills in here." (month: "your month") + Open Garmin Connect.
  - past period: **"No watch data this week"** / "…this month" — "Your watch sent nothing for ‹2–8 Nov›." +
    "Go to this week" / "Go to this month" (the existing `currentLabel` action).
  - offline / failed / rate limited with no cache: the Today copy with "this week" / "this month".
  - new user: the Welcome variant.
- **Totals card:** counters show `0` (intensity `0` with "Goal 150 min", activities `0`); per-day averages show `—`
  with "no days yet".
- **Charts** (steps, sleep, resting HR, stress…): axes, day labels and the goal line stay. Days with data are bars;
  0-step days are a 2 dp baseline tick; days without a record are empty columns. **Future days** of the current
  period keep their label at 45% `onSurfaceVariant`, have no bar, and are not counted as missing. Under the chart,
  one line when useful: "Today so far: 0 steps. Later days fill in as they come."
- **Measurement cards** (Sleep, Recovery): `—` + "per night · no nights synced yet" / "no readings this week".
- **Month calendar:** all cells drawn; days without data are plain (no tint); future cells not clickable (as now).
- Fitness, Weight and Insights cards stay hidden when they have nothing.
- **Loading** (§2): each card shows its own skeleton, with the lines of the loaded card, until its own parts arrive
  (TalkBack "Loading sleep"), also on a page of which nothing has arrived yet (the calendar skeleton with the
  month's week rows, the totals grid, the insights slot), so the page never changes layout. A change line ("vs last
  week") or "usual" line still waiting for the previous period or the 28-day baseline keeps its height with a grey
  placeholder and fills in later; a card without a value has no such line, so it gets no placeholder, and neither does
  a day metric on the first day of a week or month (`health.md` §2, "Comparisons use completed days"). The insights
  keep their slot at the top with a skeleton ("Loading insights") until their parts arrive; with no insight the slot
  leaves with a fade while the cards below move up smoothly. Fitness, Weight and activity types (below the fold)
  appear once loaded. The hint card, the empty totals and calendar frames and the "partial data" note are decided
  only after the period's parts, the baseline and the previous period's weigh-ins have arrived, so they never
  flash.
- A **partly** empty period shows no hint card; empty days simply show as gaps, and averages say "‹3› of 7 days".
- **Unknown is not empty** (#144): a part that failed with nothing cached is unknown, never 0 or "no readings".
  - A card that reads it shows "Couldn't load ‹card›" with Retry (`FailedCard`, as on Today) in its slot; the
    totals, whose daily summaries failed while the activities loaded, keep their frame with `—` and
    "couldn't load" in the steps and intensity tiles; failed activities alone turn the activity time tile into
    `—` + "couldn't load", and the calendar's legend says the activities couldn't be loaded (no dot is not "no
    activity"). Activity types, Fitness and Weight show "Couldn't load" when their own part failed.
  - No change line compares with a comparison period whose part failed or is still pending (never with 0), and no
    insight is read from a failed part.
  - When the whole period has nothing to show and the hint card says offline / failed / rate limited, the cards
    whose parts failed are left out under it (its Retry covers them); before the parts have settled they show their
    skeleton, so no "Couldn't load" flashes.

## 6. Metric detail

- **Hero for the selected day:** counters show `0`; measurements show `—` (no unit) and the reason
  ("Not synced yet" for today, "No reading for this night/day" for past days, "Offline" without cache).
- **Range with no data:** the chart frame keeps grid lines and date labels; a centred label on a `surface` chip
  inside the chart area: "No ‹HRV› readings in these ‹30› days" + "Pick a longer range to look further back."
  (on 1Y: "Nothing in the last year"). Lowest / Average / Highest show `—`. The range buttons stay active.
- **Metric with no history at all** (no value in the last 365 days, known after the 1Y range or the context has
  loaded): a neutral hint card ("Why is ‹metric› empty?") under the stats, factual and Garmin-sourced, never advice:

| Metric | Body |
|---|---|
| HRV | Garmin measures HRV overnight on watches that support it. It needs a few nights of sleep tracking before the first value. |
| SpO2 | Pulse Ox readings appear when Pulse Ox is on in your watch settings and your watch supports it. |
| Respiration | Respiration comes from watches that measure it during the day or sleep. |
| Sleep score | Garmin scores sleep on watches that support sleep scores, after a night worn in bed. |
| Weight | Weigh-ins from a Garmin Index scale or entered in Garmin Connect show up here. |
| VO2 max | Garmin estimates VO2 max after outdoor runs or rides with heart rate. |
| Fitness age | Garmin works out fitness age from your profile, activity and VO2 max. |
| Steps, intensity, calories, Body Battery, stress, resting HR | (no "why" card: these come from any Garmin watch; the day-level hint applies) |

  Action: Open Garmin Connect. The card is hidden as soon as any value exists.

## 7. TalkBack

- `—` is never read as "dash": the content description uses the reason.
  - Zero: "Steps, 0 of 10,000. Not synced yet. Double-tap to view trend."
  - Unknown: "Body Battery, not synced yet. Double-tap to view trend."
  - Tile: "Resting heart rate, no reading for this day. Double-tap to view trend."
  - Calories: "Calories so far, 0 kilocalories. Active and resting appear after a sync." (the bar is excluded)
- **Hint card:** one merged node for title + body, title marked as a heading
  ("Not synced yet. Wear your watch — once it syncs with Garmin Connect, your data shows up here."); the button is
  separate: "Open Garmin Connect, opens another app". The caption is part of the merged text.
- When a refresh replaces the hint with data, a polite announcement: "Today updated." When the hint appears after a
  failed refresh, the reason is announced once instead of a snackbar (`RefreshMessages`).
- Losing the connection and getting it back are announced once each, politely. A screen opened offline announces
  nothing: its attribution line says so.
- Focus order: top bar → attribution → steps → hint card → the cards in the order of `ux-home.md` §4.
- Week charts: "Steps this week. No days with data yet." / "Steps this week, 3 of 7 days with data, total 24,310."
- Metric chart: "HRV, last 30 days. No readings."
- Font scale 2.0: the hint body wraps freely; the button goes full width; no truncation.
