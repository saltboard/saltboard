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
| Line 1 (since when) | last integer change: "41 → 42 on 12 Nov"; if none in 12 months: "No change since ‹first date in range›" |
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
| Line 4 (timing) | "Usually 23:20 – 07:05 · varies by about 40 min": median start and end (local clock, circular median across midnight); variation = SD of the sleep midpoint, rounded to 5 min, needs ≥ 5 (Weeks) / 15 (Months) nights. No direction, no judgement |
| Hot-season note | Hot-season rule (§1.3), `labelSmall`: "Hot months can shorten sleep." |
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
| Hot-season note | Hot-season rule (§1.3): "Hot months often raise resting heart rate." |
| Chart | weekly / monthly means; band = baseline ± 3 |
| TalkBack | "Resting heart rate, average 52 beats per minute, 3 lower than the 90 days before, since 20 November." |

**3b. HRV** (half tile)

| | |
|---|---|
| Data | `GET /hrv-service/hrv/daily/{start}/{end}` (≤ 28 days per call), `hrvSummaries[].weeklyAvg`, `status`, `baseline.balancedLow/balancedUpper`. `GarminRepository.hrvSummaries` |
| Hero | latest `weeklyAvg` ms + Garmin status word (translated code) with its `health.md` glyph |
| Line 1 (since when) | "Balanced since 28 Nov" (first day of the current status run) |
| Line 2 | share in the window: "Balanced on 24 of 30 days" (Months) / "6 of 7 days" (Weeks) |
| Direction | none of ours |
| Chart | weekly / monthly mean of `weeklyAvg`, band = latest Garmin balanced range |
| Sparse | no status yet → "Garmin needs about 3 weeks of sleep data"; no HRV at all (older device) → tile hidden, Resting HR full width |
| TalkBack | "HRV, 7-day average 61 milliseconds, Balanced since 28 November, balanced on 24 of the last 30 days." |

**4. Weight** (full width, always shown unless "Show weight" is off)

| | |
|---|---|
| Data | `GET /weight-service/weight/range/{start}/{end}` (≤ 365 days per call): `dailyWeightSummaries` / weigh-ins with `weight`, `bodyFat`, local time, and `previousDateWeight` (the weigh-in before the range, so the latest weigh-in ever costs one call). `GarminRepository.weighIns` + the parsed `previousDateWeight` |
| Hero | **latest weigh-in** (kg, 1 decimal, units setting) |
| Line 1 (since when) | "Weighed 14 Jan · 10 months ago" (date + relative, shared formatter) |
| Line 2 (direction) | **enough data** (≥ 3 weigh-ins in the recent window **and** ≥ 3 in the baseline): mean of recent weigh-ins vs mean of baseline weigh-ins, ±0.5 kg: "0.8 kg lower than the 90 days before" / "About the same as …"; **otherwise**: vs the previous weigh-in with its date: "0.6 kg lower than on 2 Dec" (or nothing when there is none). Arrow + number, **no colour, no judgement words** |
| Line 3 | body fat of the latest weigh-in when > 0: "Body fat 25.1 %"; line 4 the body-composition change (§2). No BMI, bone, water on this tab |
| Hint | latest weigh-in > 30 days old, or none: quiet text button "Add a weigh-in in Garmin Connect" → `openGarminConnectApp`; supporting text "In Garmin Connect: Health stats › Weight." |
| Never weighed | card stays: "No weigh-ins yet" + the hint |
| Chart | weigh-in points over the chart span (no line, no smoothing); no band |
| Not here | weight goal (the API has it; never shown), BMI, "progress" |
| TalkBack | "Weight, 80.4 kilograms, weighed 14 January, 10 months ago. 0.6 kilograms lower than on 2 December. Body fat 25.1 percent." |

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
| Weight (365/call, + `previousDateWeight`) | 1 | 0 | 1 |
| Fitness age (1/day) | 2 | 0 | 2 |
| **Total cold** | **≈ 18** (≈ 30 in the repository's 28-day buckets; ≈ 8 after Today's month warm-up) | **≈ 26 once per install** | **≈ 13** |

Most of the Weeks set is already cached by Week/Month prefetch. Back-fill: only while the tab is visible, newest
first, one request at a time, stops on 429, 90 days only on metered networks / Battery or Data Saver (the caption then
says "90 days"); settled chunks cached forever. `PrefetchRules`: one low-priority item after current/previous month
= the first-paint set of the **remembered** window; never the back-fill.

Each card renders as soon as its own sources arrive (Fitness: VO2max, fitness age; Sleep: sleep; Recovery: HRV,
daily summaries; Weight: weigh-ins), with a skeleton of its final height until then, and fails on its own
(`android/docs/architecture.md` §3 "Per-card loading"). A window switch keeps the cards whose data is cached and
shows a skeleton only for the others; the back-fill updates each card on its own.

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
| Hero | latest weigh-in on or before the selected day (kg/lb) + **"Last weigh-in ‹date›"** (year when not this year), never implying it is the selected day's; small line "Body fat 25.1 % · Muscle 41.6 kg" of that weigh-in when present. TalkBack reads the date. |
| Metric switch | M3E connected button group **Weight · Body fat · Muscle** under the range selector; shown only when the loaded history has any body fat or muscle value; not persisted (opens on Weight). |
| Chart | one metric at a time (no dual y-axis), day axis for every range (7D/30D/90D/1Y): dots = daily weigh-ins, dashed line = 14-day average where ≥ 3 weigh-ins fall in those 14 days. Legend line under the chart. x through `PlotSpan` (RTL mirrors). |
| Min / Avg / Max | of the selected metric's weigh-ins in the range (%, kg/lb). |
| Empty metric | "No body fat readings in these 30 days" / "Nothing in the last year" + "Body fat and muscle come from a Garmin Index scale. Manual entries have weight only." |
| Composition change card | ranges 30D, 90D, 1Y: mean of the **first 3** vs the **last 3** weigh-ins with body fat in the range, groups' mean dates **≥ 28 days** apart (else "Needs 6 weigh-ins with body fat, 4 weeks apart"). Rows: Fat mass, Muscle (only when all 6 have muscle), Weight — arrow + signed amount + "lower / higher / about the same" (band **±0.5 kg**), and "‹date› – ‹date›". When weight is about the same, fat mass lower and muscle higher: one more line "Weight about the same, with less fat mass and more muscle". No colour. |
| About | weight text + "Body fat and muscle are estimates from your scale's bioimpedance. A single reading can be off by a few percent and moves with hydration, meals and exercise. The trend over weeks, weighed under the same conditions (for example in the morning before eating), is more reliable." |

**Snapshot Weight card**: line 3 stays "Body fat 25.1 %" of the latest weigh-in; new small line 4 when the last
**90 days** pass the same change rule: "Fat mass 1.2 kg lower · muscle 0.4 kg higher since 2 Sep" ("about the same"
inside ±0.5 kg; muscle part only with muscle in all 6). Neutral, no colour; read by TalkBack.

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
