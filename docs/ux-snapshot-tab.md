# Snapshot tab

A calm view of the slow-moving health signals: fitness (VO2max, fitness age), sleep, recovery (resting HR, HRV) and
weight with body composition, each compared with the person's own recent past. Not today's steps. Read with
`ux-fitness-metrics.md` (Fitness card, VO2max / fitness-age details), `ux-metric-detail.md` (the detail screen every
card opens), `health.md` (wording, neutral weight, no population norms) and `android/docs/design.md` (M3E, metric
icons). Why the windows are what they are: `docs/adr/0005-snapshot-windows.md`. All values below are made up.

## 1. Tab

### 1.1 Placement, layout, window

- **Tab**: `TopLevelDestination.Snapshot` between Month and Activities: Today · Week · Month · **Snapshot** ·
  Activities. Label "Snapshot" (at most 10 characters in every language), icon "viewfinder swell" (`tools/generate_snapshot_icon.py`), outlined / filled. No badge.
  Relaunch rule (`ux-period-navigation.md` §6) unchanged.
- **Not date-scoped**: no ‹ ›, no period title. Pull-to-refresh refreshes the current chunks only.
- **Top to bottom (412 dp)**: top bar "Snapshot" + Settings; attribution "Data from Garmin · ‹device›"; window
  toggle; **1 Fitness** (VO2max · Fitness age tiles); **2 Sleep** (full width); **3 Recovery** (Resting HR · HRV
  tiles); **4 Weight** (full width); footer (`health.md` §1). Heights ≈ 110 + 56 + 190 + 230 + 180 → the Weight
  card's title sits above the fold (≈ 827 dp) at 100 % font; below it at ≥ 1.3.
- **Window toggle**: M3E connected button group `Weeks · Months`, single select, under the attribution;
  DataStore key `snapshot_window` (`WEEKS` | `MONTHS`, default `MONTHS`). It changes every card at once.

| Window | Recent | Baseline | Chart | Recent valid if | Baseline valid if |
|---|---|---|---|---|---|
| **Weeks** | last 7 days | the 28 days before | last 12 ISO weeks, one point per week (current week hollow) | ≥ 4 of 7 days with a value | ≥ 14 of 28 (`health.md` §1) |
| **Months** | last 30 days | the 90 days before | last 12 calendar months, one point per month (current month hollow) | ≥ 15 of 30 | ≥ 45 of 90 |

"Days" end today for sleep (the night that ended this morning counts) and **yesterday** for resting HR (today's is not
final). A day with no value is left out (missing ≠ zero).

- **Tiles and cards** use one "trend tile" anatomy: `MetricGlyph` + title + chevron; hero `headlineMedium` with
  `metricNumber`; up to two `labelMedium` lines (*since when*, *direction*); a 40 dp sparkline with the **baseline
  band** (baseline mean ± threshold, `surfaceContainerHighest` fill) behind an `onSurfaceVariant` line and one
  4 dp `primary` dot on the latest point; caption `labelSmall` ("12 months" / "12 weeks"). Half tiles go full width
  at font scale ≥ 1.5 or when the partner tile is hidden. Tap opens the metric detail at 1Y (Months) or 90D (Weeks).
  M3E shapes and `MaterialTheme.motionScheme`; experimental APIs only via `SaltboardExpressive.kt`.

### 1.2 Cards

Direction wording (all cards): "higher / lower than the ‹28 / 90› days before", "about the same as the ‹…› days
before", "up / down ‹n› since ‹date›". Never "improved", "worse", "lost", "gained", "good", "bad", "risk",
"abnormal", "warning". Colour only on the arrow glyph (blue = favourable, amber = attention, `health.md` §6), never
on text or containers; **weight never coloured**.

**1a. VO2max** (half tile)

| | |
|---|---|
| Data | `GET /metrics-service/metrics/maxmet/daily/{start}/{end}` (≤ 28 days per call), `generic.vo2MaxValue` / `vo2MaxPreciseValue` / `calendarDate`; cycling only when there is no running value at all. `GarminRepository.maxMetrics` |
| Hero | latest `vo2MaxValue` (integer) + "ml/kg/min" |
| Line 1 (since when) | last integer change: "41 → 42 on 12 Nov"; if none in 12 months: "No change since ‹first date in range›" (`FitnessMath.vo2Status`, shared with the VO2max detail, `ux-fitness-metrics.md` §3) |
| Line 2 | "Last estimate 26 Nov · run" — and when the latest estimate is > 60 days old: "No new estimate since 26 Sep" + info-sheet text "Garmin updates VO2max after outdoor runs or walks with heart rate. Water sports do not update it." |
| Direction | net change of the precise value, window start → now (Weeks: 28 days, Months: 90 days), threshold ±1; shown as "Up 2 since 7 Sep" **only** when it differs from line 1's single step; arrow ↑ favourable |
| Chart | weekly / monthly mean of daily estimates; band = 12-month mean ± 1 |
| Sparse | never estimated: tile shows "No estimate yet" + the same info-sheet text; Fitness row keeps fitness age alone (full width) |
| TalkBack | "VO2max, 42 millilitres per kilogram per minute. Changed from 41 to 42 on 12 November. Last estimate 26 November from a run. Double-tap to view trend." |

**1b. Fitness age** (half tile)

| | |
|---|---|
| Data | `GET /fitnessage-service/fitnessage/v2/{date}` (one day per call): today, and the window start day (28 or 90 days ago). `fitnessAge`, `chronologicalAge`, `lastUpdated` |
| Hero | `round(fitnessAge)` + "years" |
| Line 1 | rounded window-start value vs now: "36 → 35 since 7 Sep" if they differ (±1), else "About the same since 7 Sep" |
| Line 2 | "Actual age 35" |
| Chart | none (one request per day; too costly) |
| Sparse | null → tile hidden; VO2max goes full width |
| TalkBack | "Fitness age, 35 years, down from 36 since 7 September. Actual age 35. Double-tap for details." |

**2. Sleep** (full width)

| | |
|---|---|
| Data | `GET /sleep-service/sleep/dailySleepSummariesByDate` (≤ 31 nights per call): `sleepTimeSeconds`, `sleepScores.overall.value`, `sleepStartTimestampLocal`, `sleepEndTimestampLocal`. `GarminRepository.sleepSummaries` |
| Hero | mean sleep duration of the recent window, "7 h 12 min", caption "average of the last 30 nights" / "last 7 nights" |
| Line 1 (direction) | mean vs baseline mean, ±20 min: "18 min more than the 90 nights before" / "About the same as …"; arrow ↑ favourable up to 9 h, neutral above (`health.md`) |
| Line 2 | "Nights of 7 h or more: 17 of 30" (no colour) |
| Line 3 | score: "Sleep score 79 · about the same" (mean vs baseline, ±5; no Garmin qualifier word for a mean) |
| Line 4 (timing) | "Usually 23:20 – 07:05 · varies by about 40 min": median start and end (local clock, circular median across midnight); variation = SD of the sleep midpoint, rounded to 5 min, needs ≥ 5 (Weeks) / 15 (Months) nights. No direction, no judgement. Same rule and wording as the Week/Month Sleep card (`SleepRegularity`, `health.md` §2) |
| Hot-season note | Hot-season rule (§1.3), `labelSmall`: "Hot months can shorten sleep." Same rule and wording as the Week/Month Sleep card (`HotSeason`, `health.md` §2) |
| Chart | weekly / monthly mean duration; dashed 7 h reference; band = baseline ± 20 min |
| Not here | stages, last night, the nightly score label, sleep need (Today and the Sleep detail own them) |
| Sparse | baseline invalid → hero + "Building your usual · 9 of 14 nights"; recent invalid → "Not enough nights in the last 7 days" (no hero number) |
| TalkBack | "Sleep, average 7 hours 12 minutes over the last 30 nights, 18 minutes more than the 90 nights before. 17 of 30 nights 7 hours or more. Sleep score 79, about the same. Usually 23:20 to 7:05, varies by about 40 minutes." |

**3a. Resting HR** (half tile, card title "Recovery" over both tiles)

| | |
|---|---|
| Data | `GET /usersummary-service/v2/dailysummaries` (≤ 365 days per call), `restingHeartRate`. `GarminRepository.dailySummaries` |
| Hero | recent mean, integer bpm |
| Line 1 (direction) | vs baseline mean, ±3 bpm: "3 bpm lower than the 90 days before"; arrow ↓ favourable |
| Line 2 (since when) | when a direction holds: "since ‹date›" = first day the 7-day mean left the band and stayed out; else nothing |
| Info sheet | "Heat, illness, alcohol, poor sleep or a hard training week can raise resting heart rate for a while." + `health.md` footer. No thresholded doctor prompt |
| Hot-season note | Hot-season rule (§1.3): "Hot months often raise resting heart rate." Same rule and wording as the Week/Month resting HR card (`HotSeason`, `health.md` §2) |
| Chart | weekly / monthly means; band = baseline ± 3 |
| TalkBack | "Resting heart rate, average 52 beats per minute, 3 lower than the 90 days before, since 20 November." |

**3b. HRV** (half tile)

| | |
|---|---|
| Data | `GET /hrv-service/hrv/daily/{start}/{end}` (≤ 28 days per call), `hrvSummaries[].weeklyAvg`, `status`, `baseline.balancedLow/balancedUpper`. `GarminRepository.hrvSummaries` |
| Hero | latest `weeklyAvg` ms + Garmin status word (translated code) with its `health.md` glyph |
| Line 1 (since when) | "Balanced since 28 Nov" (first day of the current status run) |
| Line 2 | share in the window: "Balanced on 24 of 30 days" (Months) / "6 of 7 days" (Weeks); same rule and wording as the Week/Month HRV card (`HrvStatusMath`, `health.md` §2) |
| Direction | none of ours |
| Chart | weekly / monthly mean of `weeklyAvg`, band = latest Garmin balanced range |
| Sparse | no status yet → "Garmin needs about 3 weeks of sleep data"; no HRV at all (older device) → tile hidden, Resting HR full width |
| TalkBack | "HRV, 7-day average 61 milliseconds, Balanced since 28 November, balanced on 24 of the last 30 days." |

**4. Weight** (full width, always shown unless "Show weight" is off)

| | |
|---|---|
| Data | `GET /weight-service/weight/range/{start}/{end}` (≤ 365 days per call): `dailyWeightSummaries` / weigh-ins with `weight`, `bodyFat`, local time, and `previousDateWeight` (the latest weigh-in before the range, but **only within about 31 days** of its first day, measured on the live API; null means none in those days, not none ever). A range without weigh-ins answers 200 with an empty list; summaries come newest first. `GarminRepository.weightHistory`: the weigh-ins plus `previous`, the latest real weigh-in before the range, read from every request part (an empty or 204 oldest part does not lose it); a placeholder `previousDateWeight` (null or 0 weight) is no weigh-in |
| Backwards search | only when the first-paint days, their first 28-day bucket and the ~31 days before it have no weigh-in: `WeighInSearch` asks epoch-aligned blocks of 364 days (13 × 28, inside the 365-day limit, starts on 28-day bucket starts) up to the day before that bucket, one request each (`weighInBlock`), **newest first, until the blocks cover 5 full years back from today** (`WeighInSearch.LOOK_BACK_YEARS`; the newest block is cut and can be a day long, so this takes **at most 6**), and stops at the first block with a weigh-in (its newest is the latest). A 429 or any failure stops it at once (`Failed`, blocks already answered stay cached); a 404 block is empty and cached like an empty answer. Every block is settled and cached forever, never asked again, also not on a pull-to-refresh (that re-checks only the recent days, where a new weigh-in appears). Only the newest block's key moves, once every 28 days; the cache janitor drops the moved ones (`WeighInSearch.leftoverBlockKeys`). Result: `Found`, `None` (none in the last 5 years) or `Failed` |
| Latest weigh-in | one rule, `LatestWeighIn` (`data.repository`): the latest real weigh-in on or before the day among the range's weigh-ins and `previous`. The Weight detail hero uses the same rule (§2), so the two never disagree |
| Hero | **latest weigh-in** of any age (kg, 1 decimal, units setting) |
| Line 1 (since when) | "Weighed 14 Jan · 10 months ago" (date + relative; the date through `Format.weighInDate`: the year when not this year, "Weighed 3 Mar 2025 · 21 months ago") |
| Line 2 (direction) | **enough data** (≥ 3 weigh-ins in the recent window **and** ≥ 3 in the baseline): mean of recent weigh-ins vs mean of baseline weigh-ins, ±0.5 kg: "0.8 kg lower than the 90 days before" / "About the same as …"; **otherwise**: vs the previous weigh-in with its date: "0.6 kg lower than on 2 Dec" (or nothing when there is none). Arrow + number, **no colour, no judgement words**. Hidden when out of date |
| Line 3 | body fat of the latest weigh-in when > 0: "Body fat 25.1 %"; line 4 the body-composition change (§2), hidden when out of date. No BMI, bone, water on this tab |
| Out of date | latest weigh-in **more than 30 days** before today (`WeighInAge.WEIGHT_HINT_DAYS`, one rule in `core/metric`, shared with the Weight detail): still shown, never hidden. Hero in `onSurfaceVariant` (muted, as a stale VO2max); line 1 starts with a decorative 18 dp `Icons.Outlined.History` (the state is never colour alone); body fat kept; direction (line 2) and composition (line 4) **hidden**, because they would compare old data as if it were current; the hint below. No "Time for a new weigh-in" or other prompt: that reads as coaching (`AGENTS.md`), the existing neutral action is enough |
| Hint | out of date, or no weigh-in found: quiet text button "Add a weigh-in in Garmin Connect" with a trailing `Icons.AutoMirrored.Rounded.OpenInNew` (it leaves Saltboard) → `openGarminConnectApp`; supporting text "In Garmin Connect: Health stats › Weight." Never a reminder or notification |
| No weigh-in found | every request succeeded and the search found none in its look-back: card stays, "No weigh-ins in the last 5 years" (`snapshot_weight_none_years`, a plural of `WeighInSearch.LOOK_BACK_YEARS`; the look-back is bounded, so never "no weigh-ins at all", and no arbitrary block date) + the hint |
| Failed | the weight request or the search failed and nothing is cached: hero `—` (`onSurfaceVariant`, no unit, `ux-empty-states.md`) and "Couldn't load weigh-ins" (`snapshot_weight_failed`) with Retry (reloads only the Weight card); no hint, no chart. **Never** "No weigh-ins in the last 5 years": the account may have weigh-ins |
| Loading | the Weight card loads **on its own** like every card (§1.5, `SnapshotRepository.weight`): the search never holds up the other cards. Cache first: its cached answer (stale included) shows at once and Garmin refreshes it behind; with nothing cached its own skeleton in the out-of-date layout (hero, date line, body fat, hint), one TalkBack node "Loading weight", so the real card does not push the list; a reload that fails keeps the shown card. With "Show weight" off nothing of it is requested (no weigh-ins, no search, also not by prefetch); turned on, the card loads then |
| Chart | weigh-in points over the chart span (no line, no smoothing); no band |
| Not here | weight goal (the API has it; never shown), BMI, "progress" |
| TalkBack | one merged node, amounts with unit words: "Weight, 80.4 kilograms. Weighed 14 Jan · 10 months ago. 0.6 kilograms lower than on 2 Dec. Body fat 25.1 %." Failed: "Weight, Couldn't load weigh-ins". Icons are decorative |
| 200 % font, RTL | lines wrap, never truncate; dates and values through `Format` (bidi isolates in right-to-left text) |
| Share images | show only weigh-ins from the shared day or period, never the latest of any age (an image of a week must not carry a weigh-in from months before) |

### 1.3 Rules shared by all cards

- **Validity first**: no direction without a valid recent window and a valid baseline (§1.1 table); the hero still
  shows when the recent window is valid.
- **Thresholds**: inside the threshold = "about the same", no arrow colour. Exactly at the threshold counts as a
  change (≥). Rounding happens after the comparison (compare precise means).
- **Since when**: a direction's "since" date is the first day of the current run outside the band, evaluated on the
  daily 7-day mean; reset when it re-enters the band. No "since" for weight (sparse).
- **Hot-season note**: shown when the share of days in May–Sep differs by ≥ 50 percentage points between the
  recent window and the baseline. Same month rule and switch as `health.md` R8.
- **No notifications, badges, streaks, goals, scores or summaries** anywhere for Snapshot.

### 1.4 Settings

- **Show weight** (Settings › Appearance, new switch, default on, DataStore `show_weight`). Off hides: Snapshot Weight
  card and hint, Today's Weight card, Week/Month Weight cards, the Weight metric detail entry points, weight in
  shared images. Supporting text: "Hides weigh-ins everywhere in Saltboard. Your data stays in Garmin Connect."
  Fitness age is unaffected (it is Garmin's number).
- The window is not a setting: the toggle on the tab is the setting (`snapshot_window`).

### 1.5 Data loading and cost

| Source | First paint, Months (recent 30 + baseline 90 = 120 days, + VO2max change search) | 12-month back-fill | Weeks (35 days + 12 weeks) |
|---|---|---|---|
| Sleep (31/call) | 4 | +8 | 3 |
| HRV (28/call) | 5 | +9 | 3 |
| VO2max (28/call) | 5 (+ older chunks only until the last integer change is found) | +9 | 3 |
| Daily summaries (365/call) | 1 | 0 | 1 |
| Weight (365/call, + `previousDateWeight`; the Weight card's own load) | 1 | 0 | 1 |
| Weight backwards search (364/call, only without a weigh-in in the first-paint days and the ~31 days before; settled blocks once ever) | ≤ 6 | 0 | ≤ 6 |
| Fitness age (1/day) | 2 | 0 | 2 |
| **Total cold** | **≈ 18** (+ ≤ 6 search blocks; ≈ 36 in the repository's 28-day buckets: first paint ≈ 24, the Weight card's own load 6 + ≤ 6 search blocks; ≈ 8 + the Weight card after Today's month warm-up) | **≈ 26 once per install** | **≈ 13** (+ ≤ 6 search blocks) |

Most of the Weeks set is already cached by Week/Month prefetch. Back-fill: only while the tab is visible, newest
first, one request at a time, stops on 429, 90 days only on metered networks / Battery or Data Saver (the caption then
says "90 days"); settled chunks cached forever. `PrefetchRules`: one low-priority item after current/previous month
= the first-paint set of the **remembered** window; never the back-fill.

Each card renders as soon as its own sources arrive (Fitness: VO2max, fitness age; Sleep: sleep; Recovery: HRV,
daily summaries; Weight: weigh-ins and the backwards search), each loaded by its own `SnapshotRepository` call
with its own cache-only peek, and fails on its own (`android/docs/architecture.md` §3 "Per-card loading"):

- **Cache first, per card.** A window not shown yet (the tab's first open, also after process death, and a window
  switch) first reads every card from the cache (stale included) and draws the cached ones in one step; only a
  card with nothing cached shows its skeleton. Then each card is refreshed from Garmin behind what is shown.
  A fitness age Garmin has none for (404) is cached as no data, so it never keeps the Fitness card from the
  cache.
- **Skeletons.** Each card's skeleton is the card itself drawn with typical sample values (`SnapshotSamples`:
  Fitness: VO2max with its last change, last estimate and chart beside the fitness age; Sleep: a full window;
  Recovery: resting HR with a direction beside HRV with its status; Weight: out of date with body fat and the
  hint), its texts, icons and charts laid out but drawn as `surfaceContainerHighest` blocks. So it has the
  card's lines, wraps at the same width and grows with the font scale like the card, also in stacked tiles at a
  large font. A card whose real lines differ from the sample (another state, a shorter or longer date, an extra
  note) differs by those lines only. TalkBack: one node per loading card ("Loading fitness", "Loading sleep",
  "Loading recovery", "Loading weight"); while every card is loading, one node "Loading snapshot" replaces them
  (`ux-empty-states.md` §2).
- **Failures.** A reload that fails keeps the card shown. With nothing cached, the card shows its own failure
  with an inline Retry that reloads only that card (Fitness, Sleep, Recovery: "Couldn't load ‹card›" and Retry,
  `FailedCard`; Weight: its Failed state above, with Retry); the other cards stay. Only a pull-to-refresh also
  reports a failure in the snackbar (every failed part, the Weight card's too).
- **Back-fill.** It starts once the Fitness, Sleep and Recovery loads have finished, and each source of each chunk
  updates its own card's chart as it arrives.

### 1.6 Accessibility and i18n

- Each tile/card is one merged TalkBack node with the texts above; sparklines are decorative; the toggle is a
  single-select group ("Window, Months, selected, 2 of 2").
- Every delta = arrow + signed number + words (`health.md` §6); colour never alone.
- Dates, relative ages ("10 months ago"), durations, plurals ("17 of 30 nights", "%d days") through the shared
  formatter and plural resources (`ux-i18n.md`); clock times and numbers LTR inside RTL; chart time axes mirror in RTL.
- New strings ≈ 45 (titles, lines, info sheets, setting, hint, TalkBack templates) in every shipped language in the same
  change, machine-made until reviewed; tab label ≤ 10 characters.
- 200 % font: half tiles stack; lines wrap, never truncate.

## 2. Body composition

Garmin Index scales report body fat %, body water %, skeletal muscle mass, bone mass and BMI from foot-to-foot
bioimpedance (BIA); manual entries usually have weight only. A single BIA reading can be off by several percentage
points and moves with hydration, but **change** over weeks, averaged over several weigh-ins under the same conditions,
tracks well. So Saltboard shows body composition only as a gated trend, told in **kilograms of fat mass and muscle**
(body fat % alone falls when muscle rises at the same fat), with neutral words and no colour. Why the gates are what
they are: `docs/adr/0004-body-composition-trend-gates.md`.

**Readings**: per day, the last weigh-in with a weight ; its body fat % (2–75, else dropped) and muscle mass (kg,
> 0 and < weight, else dropped). Fat mass = weight × body fat % / 100 of the same weigh-in.

**Weight detail screen** (`DetailMetric.Weight`):

| Part | Rule |
|---|---|
| Hero | latest weigh-in on or before the selected day (kg/lb), picked by `LatestWeighIn` from the loaded chunks' weigh-ins and the weigh-in Garmin names before each chunk (`weightHistory`) and, when they hold none on or before that day, the Snapshot card's backwards search (`WeighInSearch`), the Snapshot card's rule; + **"Last weigh-in ‹date›"** (`Format.weighInDate`: year when not this year), never implying it is the selected day's; small line "Body fat 25.1 % · Muscle 41.6 kg" of that weigh-in when present. **Out of date** (more than 30 days before the selected day, `WeighInAge`): muted value and the decorative history icon before the date line; the "Add a weigh-in in Garmin Connect" hint under the hero only when the selected day is today. TalkBack reads the value with its unit word and the date. |
| Metric switch | M3E connected button group **Weight · Body fat · Muscle** under the range selector; shown only when the loaded history has any body fat or muscle value; not persisted (opens on Weight). |
| Chart | one metric at a time (no dual y-axis), day axis for every range (7D/30D/90D/1Y): dots = daily weigh-ins, dashed line = 14-day average where ≥ 3 weigh-ins fall in those 14 days. Legend line under the chart. x through `PlotSpan` (RTL mirrors). |
| Min / Avg / Max | of the selected metric's weigh-ins in the range (%, kg/lb). |
| Empty metric | "No body fat readings in these 30 days" / "Nothing in the last year" + "Body fat and muscle come from a Garmin Index scale. Manual entries have weight only." |
| Composition change card | ranges 30D, 90D, 1Y: mean of the **first 3** vs the **last 3** weigh-ins with body fat in the range, groups' mean dates **≥ 28 days** apart (else "Needs 6 weigh-ins with body fat, 4 weeks apart"). Rows: Fat mass, Muscle (only when all 6 have muscle), Weight — arrow + signed amount + "lower / higher / about the same" (band **±0.5 kg**), and "‹date› – ‹date›". When weight is about the same, fat mass lower and muscle higher: one more line "Weight about the same, with less fat mass and more muscle". No colour. |
| About | weight text + "Body fat and muscle are estimates from your scale's bioimpedance. A single reading can be off by a few percent and moves with hydration, meals and exercise. The trend over weeks, weighed under the same conditions (for example in the morning before eating), is more reliable." |

**Snapshot Weight card**: line 3 stays "Body fat 25.1 %" of the latest weigh-in; new small line 4 when the last
**90 days** pass the same change rule: "Fat mass 1.2 kg lower · muscle 0.4 kg higher since 2 Sep" ("about the same"
inside ±0.5 kg; muscle part only with muscle in all 6). Neutral, no colour; read by TalkBack. Hidden when the latest
weigh-in is out of date (§1.2 Weight).

**Not shown**: water %, bone mass, BMI charts; reference ranges; goals; colour; notifications. Rules also in
`health.md` §2.2.

### 2.1 Sources

- Tinsley et al., Br J Nutr 2022: BIA tracks change much better than single readings,
  <https://pmc.ncbi.nlm.nih.gov/articles/PMC10404482>.
- Eur J Clin Nutr 2012: individual fat-free-mass changes under 5 kg need caution,
  <https://www.nature.com/articles/ejcn2012163>.
- Houston Methodist 2022: hydration is the main confounder; weigh under the same conditions,
  <https://www.houstonmethodist.org/blog/articles/2022/apr/are-body-composition-scales-accurate/>.
- Garmin Index S2 manual: fields, measuring conditions, last reading of the day,
  <https://www8.garmin.com/manuals/webhelp/GUID-0BADEBCF-960D-4961-856C-86B9204BC169/EN-US/GUID-CB348359-1E39-491B-86B5-79CB12FB6A8C.html>.
- Cleveland Clinic: recomposition shows over weeks to months, <https://health.clevelandclinic.org/body-recomposition>.
