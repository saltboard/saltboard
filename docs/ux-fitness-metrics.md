# VO2max and fitness age

VO2max and fitness age with history charts. They are two `DetailMetric`s. Read it with `ux-me.md` (where
the two values stand), `ux-metric-detail.md` (the screen these details reuse) and `health.md` §1–3 (wording, no population norms).

## 1. Data (Personal API)

| | VO2max | Fitness age |
|---|---|---|
| Endpoint | `GET /metrics-service/metrics/maxmet/daily/{start}/{end}` (range, **≤ 28 days per call**) | `GET /fitnessage-service/fitnessage/v2/{date}` (**one day per call**; no range endpoint) |
| Fields | `[].generic.{calendarDate, vo2MaxPreciseValue, vo2MaxValue, sport, subSport}`, `[].cycling` (same shape or null) | `fitnessAge` (decimal), `chronologicalAge`, `achievableFitnessAge`, `previousFitnessAge`, `lastUpdated`, `components.{rhr, vigorousMinutesAvg, vigorousDaysAvg, bodyFat \| bmi}` with `value`, `targetValue`, `potentialAge`, `priority`, `stale`, `lastMeasurementDate` |
| Not available | `maxMetCategory` (Garmin's "Good/Excellent"), heat/altitude acclimation, the per-activity `vO2MaxValue` | Garmin's coaching prose |
| How often it changes | Only on days with an estimate: after outdoor runs/walks with HR, or rides with power (`health.md` §2.5) | The answer has one value a day |

**Fetching**

- VO2max: newest chunk first, 28-day chunks. 90D = 4 calls, 1Y = 14 calls, All (3 years, the app's history limit) = 40
  calls, fetched lazily only when that range is chosen. Chunks that end before yesterday are final and cached forever.
  The 180 days that the hero compares are read behind the chart on the shorter ranges. Years before the three only on
  request ("Show earlier", §3), 13 calls each.
- Fitness age history = **weekly samples**: today + every Sunday back to the range start (30D = 5 calls, 90D = 14, 1Y = 53,
  All = 157), plus the last day of the range. One request at a time, newest first, drawn as they arrive. Past days are cached
  forever, so a range is only ever fetched once. 1Y and All are fetched lazily, and a 429 stops the fill (the chart shows what
  it has + "Some weeks couldn't load · Retry"). This follows the prefetch/budget rules in `AGENTS.md`.
- Trends shows and asks for neither: a week or a month is too short to move them. Today reads the VO2max of its day alone, for the row of a new estimate (`ux-home.md` §5.8).
- Me (`ux-me.md`) reads the VO2max of the last 180 days, the rest of the last 12 months only when those hold no
  estimate, and shows the older years that are on the phone; the fitness age of today, else of the days before it, newest
  first and stopping at the first value, at most `FitnessMath.AGE_LOOK_BACK_DAYS` = 7 days back (`fitnessage` answers
  one day per request; a day without a value is cached like one with it, so each costs a request once). The requests:
  `android/docs/architecture.md` §10.1.

## 2. Where they stand

Me has the strong card of VO2max over the years and the tile of the fitness age (`ux-me.md` §3, §4) with their change under
"Over the last months"; Today has a row on the day of a new VO2max estimate (`ux-home.md` §5.8).

- The number is Garmin's own whole number, `vo2MaxValue`.
- **Stale VO2max:** no estimate for more than 60 days before the shown date (`FitnessMath.STALE_DAYS`; 60 days is not stale,
  61 is). The number is muted and "No new estimate since 26 Sep" stands in place of the change. The ⓘ of the detail says why:
  "Garmin updates VO2max after outdoor runs or walks with heart rate, or rides with a power meter. How long and how hard
  they need to be depends on your watch: see its manual." (`health.md` §2.5) No nagging, no colour.
- **Fitness age:** `fitnessAge` with one decimal everywhere, a whole one too (`41.0`), with the actual age
  (`chronologicalAge`, whole years) and the achievable one (`achievableFitnessAge`, one decimal). No colour: the comparison with the actual age is a fact, not a grade. A value of an earlier day
  is muted and says `Updated 30 Nov` (`fitness_age_updated`), so it never reads as today's.
- Their details open over 30D or longer; 7D is not offered.

## 3. VO2max detail

Same screen as every metric (`ux-metric-detail.md`), with these differences:

```text
┌ ← VO2max                       ‹  › ┐
│ Data from Garmin · fēnix 7 Pro Solar│
│ 42 ml/kg/min                        │ hero: vo2MaxValue
│ ↑ 1.2 vs the 90 days before         │ change between medians, trend colour
│ Typical value of the last 90 days   │ the two medians, labelMedium
│   42.0, before 40.8                 │
│ Changed from 41 to 42 on 12 Nov     │ last integer change, labelMedium
│ Running estimate · last updated     │ labelMedium, onSurfaceVariant
│   Wed, 26 Nov                        │ (stale: "No new estimate since 26 Sep" ⓘ)
│ ╭ About VO2max                     ╮│
│ ╭ History  running · 5 Sep – 3 Dec ╮│ the sport and the resolved dates
│ │ [30D |✓90D | 1Y | All]           ││ connected ToggleButtons
│ │      •─•─•──•───────•─•──● - - - ││ points + line, dashed carry-forward
│ │ Dots = days Garmin updated …     ││ one-line legend, labelSmall
│ │ Lowest 40.6 · Highest 42.3 · Updates 10 ││ stats tiles
│ ╰──────────────────────────────────╯│
└──────────────────────────────────────┘
```

- **No Day chart** (no intraday data).
- **Change** (hero, `Vo2Trend.recentChange`): the median of the last 90 days against the median of the 90 days before,
  the same on every range, with both medians under it. At least 3 estimates in each half, else no change line; below ±1
  "About the same as in the 90 days before". One single estimate against another would exaggerate. The headline stays
  Garmin's whole number; medians and changes have one decimal, and the change is the difference of the shown medians.
  No change line while the estimate is out of date (below). The 180 days are read behind the chart like the last change,
  and the line shows only once all of them were read, so it never compares a part. The app says "typical value", not
  "median".
- **Change over the years** (hero, on All, `Vo2Trend.yearsChange`): the first year's median against the latest year's,
  `↑ 3.7 from 2022 to 2026 (typical value per year)`. Only years with estimates in at least three different months take
  part (`Vo2Trend.MIN_MONTHS`, `health.md` §2.3); the first weeks with a watch would pass for their whole year.
- **Last change** (hero, below the change lines; not on All next to those changes): the last change of Garmin's integer value (running or cycling,
  following the Running / Cycling toggle) within 12 months before the shown date (`FitnessMath.LAST_CHANGE_DAYS`),
  `Changed from 41 to 42 on 12 Nov`; without one, `No change since <first estimate within the 12 months>`, and no
  line at all when the latest estimate is older than 12 months (`No new estimate since` names its date). The
  12-month bound makes the line the same on every range, however much older history is loaded. When the loaded
  chunks hold no change (or no estimate) of the shown sport, older 28-day blocks are read newest first, one at a
  time, until its change is found or the 12 months are covered; switching the toggle searches for the other sport.
  The blocks are settled and come from the cache when they can; the others are quiet reads
  (`GarminRepository.quietly`): a 429 or a running cooldown fails at once, with no retry and no sync-status
  message, and any failure stops the search. Only the hero waits for it. The rule is `FitnessMath.vo2Status`.
- **Estimate age** (hero, last line): when the latest estimate on or before the shown date is more than 60 days
  old (`FitnessMath.STALE_DAYS`; 60 days is not stale, 61 is), `No new estimate since 26 Sep` replaces
  `Running estimate · last updated …`, with an ⓘ button ("Why VO2max is not updating", ≥ 48 dp, outside the
  hero's TalkBack node) that opens a sheet with the text of §2. No colour, no prompt.
- **Ranges:** 30D, 90D (default), 1Y, All (3 years, and the earlier years read on request). 7D is hidden: there would
  usually be 0–2 points.
- **All years** (All): one dot per estimate without a line between them, and the median of each calendar year as a solid
  `onSurface` line from the first to the last estimate of that year (`yearLevels`, `ChartLevel`), on a labelled axis
  fitted to the data, without a filled area.
  The dots show through the line, so each one is seen whole, also in a year whose estimates lie close to its median.
  Dots that would crowd (more than one per 4 dp) are 3 dp at 80 % instead of 4 dp. Each year's label stands in the middle
  of its year; where they do not fit, every second or third stays, and a year with a few weeks has none.
  The medians are written under the chart (`2024 41.2`, `Vo2YearList`, which Me shows too), one TalkBack stop. A year has a median only with at least
  3 estimates and when all its days from 1 January on were read: the last weeks of a year, or a year with a refused
  request in it, would pass for the whole year. A year with estimates in a few weeks only keeps its median and a line as
  short as they are. The tooltip names the year; "Show day" shows only for days the screen can open (3 years).
- **Show earlier** (All, under the chart): reads one more year (13 blocks of 28 days, one request each), newest first,
  as quiet reads, after the usual history has loaded. While the screen is hidden no further request starts. The first failure, a 429 included, stops it: what arrived stays, the reason shows above the button,
  and the next tap goes on from there. The chart changes once, at the end. The oldest day read is remembered on the
  device (`Vo2HistoryDepth`, forgotten on sign-out and by "Reset to defaults"); the next time the years come back from the cache alone, so a settled
  year is never requested again. If the cache lost a part, the history ends there and "Show earlier" reads on.
- **An empty year:** a long break looks the same as the start of the history, so an empty year does not end the search:
  the button stays, each tap reads one more year, down to 2012 (`Vo2History.OLDEST`); then it goes. Once a whole year
  before the shown sport's first estimate was read and is empty, the card says only what was searched:
  `First estimate found: 12 Mar 2022. Searched back to 9 Nov 2020.`, without any estimate `No estimate found. Searched
  back to 9 Nov 2020.` The chart then starts with the first estimate's year.
- **Chart (`HistoryChart.Points`):** a point (4 dp, `seriesSteps`) on each estimate day using `vo2MaxPreciseValue`, joined by a
  2 dp line (no gaps: the value is defined between estimates; All has dots only, above). From the last estimate to the range end, a **dashed**
  2 dp segment at the same level ("no new estimate since"). The selected date's point is 6 dp with a 2 dp surface ring.
  The Y axis has 3 whole numbers around the middle of the values and spans at least 4 ml/kg/min (`health.md` §2.3): a level
  chart, not a quantity, so it does not need to start at 0. No population categories (health.md §3). On 90D and 1Y the person's own **usual band**: the mean of
  the estimates in the range ± 1 (≥ 2 estimates), drawn as the baseline band (`ux-metric-detail.md` "Usual band"),
  with the legend "The shaded band is your usual VO2max (average of this range ± 1)." On 1Y that is the 12-month
  mean. On 90D a 12-month mean would need requests the range does not make, so the band is the range's own average,
  as the legend says.
- **Running and cycling** are never merged; the History header names the shown one. A connected toggle
  `Running | Cycling` appears above the chart only while both have an estimate in the 12 months up to the shown date
  (`Vo2Trend.CURRENT_DAYS`, in what is loaded): one old ride does not keep it. Without a toggle the current sport shows,
  cycling for a person who only rides (running counts as over once the 12 months were read without a run). On All the
  sport that is over stays reachable with a button under the chart ("Show cycling estimates").
- **Scrubbing:** the tooltip reads `Wed 26 Nov · 42.3 (running)`. Scrubbing snaps to estimate days only.
- **Stats:** Lowest, Highest (precise, one decimal) and the number of updates in the range.
- **Hero for a past selected date:** the latest estimate on or before that date, with `Estimate from <date>`.
- **About** (a card above the History card, so the word is explained before the details): "Garmin's estimate of the most oxygen your body can use at full effort, per kilogram of body
  weight per minute. Your watch estimates it from heart rate during outdoor runs and walks (or rides with a power
  meter). Higher generally means fitter; compare it with your own trend." Sources: [Garmin](https://www.garmin.com/en-AU/blog/?p=2605),
  [Garmin manual](https://www8.garmin.com/manuals/webhelp/vivoactive4_4S/EN-US/GUID-5C6CB6AA-3603-4708-89FB-C819F065A5B0.html).
  Then the health.md §1 footer.
- **Insight R11** (health.md) is the change under "Over the last months" on Me.

## 4. Fitness age detail

```text
┌ ← Fitness age                  ‹  › ┐
│ Data from Garmin · fēnix 7 Pro Solar│
│ 34.2 years                          │ hero: fitnessAge, one decimal
│ ↓ 1.6 in 90 days                    │ vs the first sample of the range, trendGood when down
│ Actual age 35 · achievable 31.0 ·    │ plain, onSurfaceVariant
│   Garmin's estimate                 │
│ ╭ History     weekly · Sep – Dec   ╮│
│ │ [30D |✓90D | 1Y | All]           ││
│ │ ‾‾‾|_ _|‾‾‾|____  _ _ actual age ││ step line; dashed reference lines
│ │ ............... achievable       ││
│ ╰──────────────────────────────────╯│
│ ╭ What Garmin looks at ───────────╮│ components, sorted by Garmin's priority
│ │ Vigorous minutes / week      55 ││ "6-week average · Garmin's target 75"
│ │ Vigorous days / week          2 ││ "6-week average · Garmin's target 3"
│ │ Resting heart rate       59 bpm ││
│ │ Body fat                  28.5% ││ "Index scale, 20 Jan 2025 · older reading"
│ ╰──────────────────────────────────╯│
│ ╭ About fitness age             ⓘ ╮│
└──────────────────────────────────────┘
```

- **Ranges:** 30D, 90D (default), 1Y, All (3 years). There is no 7D. The range label says `weekly · Sep – Dec` because the
  points are weekly samples (§1).
- **Hero:** `fitnessAge` with one decimal + `years`. The change line compares with the range's first sample, one decimal: `↓ 1.6 in
  90 days` (`trendGood`), `↑ …` (`trendWarn`), `About the same` (|Δ| < 1; health.md ±1). Then a plain line: `Actual age 35 ·
  achievable 31.0 · Garmin's estimate`.
- **Chart:** a **step line** (2.5 dp, `seriesSteps`): the value holds between samples. Two dashed reference lines in
  `onSurfaceVariant`, each labelled at its end with the overlap-free placement from `69a55bc`: `Actual age 35`
  (`chronologicalAge`, 4/4 dash) and `Achievable 31.0` (2/4 dots). The Y axis spans both lines and the data ± 1 year.
  Tooltip: `Sun 23 Nov · 34.3 years`.
- **What Garmin looks at:** one row per `components` entry, ordered by `priority` (missing priority last).
  - Vigorous minutes / days: the value (`vigorousMinutesAvg.value` rounded, `vigorousDaysAvg.value`) and the subline
    `<numOfWeeksForIm>-week average · Garmin's target <targetValue>`.
  - Resting heart rate: the value only (`… bpm`).
  - **Body fat or BMI: the value only, no target, no potential age** (health.md: body composition is neutral and never
    judged). Subline: the source and date (`lastMeasurementDate`), plus `older reading` when `stale` is true. With "Show
    weight" off the row is left out, and the card with it when no other row is left.
  - Unknown component keys are skipped.
  - No colour on any row; Garmin's targets are labelled as Garmin's.
- **About (ⓘ sheet):** "Garmin's estimate of how your fitness compares with people of different ages. Newer watches use
  how intense your activity is, your resting heart rate and body fat or BMI; some others use your VO2max. Treat it as a
  trend, not a measurement." Sources: `health.md` §2.5 and [Garmin](https://www.garmin.com/en-GB/blog/?p=11062).
  Then the health.md §1 footer.

## 5. Units, formatting, wording

| | VO2max | Fitness age |
|---|---|---|
| Unit shown | `ml/kg/min` | `years` |
| Spoken unit | "millilitres per kilogram per minute" | "years" |
| Hero | integer (`vo2MaxValue`; else round(precise)) | one decimal |
| Chart, tooltip, stats | one decimal (precise) | one decimal |
| Change threshold | ±1 → "About the same" | ±1 → "About the same" |
| Good direction | up | down |
| Never | categories (Poor…Superior), population tables, "you should run more" | "biological age", "risk", a body-fat target |

Attribution: every screen shows "Data from Garmin" under the top bar (`DataSourceLine`). Titles and
about texts say **"Garmin's estimate"**. No Garmin or Firstbeat logos.

## 6. TalkBack

- Card tiles: "VO2max, 42 millilitres per kilogram per minute. ‹change line›. Updated 26 November · run.
  Double-tap to view trend." (the change line reads its arrow in words: "1.7 higher in 90 days"); stale: "VO2max, 42 millilitres per kilogram per minute. No new estimate since
  26 September." (dates read with the month spelled out) / "Fitness age, 34.2 years. Actual age 35. Achievable 31.0."
  (an earlier day's value adds "Updated 30 November")
  The ⓘ button is its own node: "Why VO2max is not updating".
- VO2max detail hero: "VO2max, 42 millilitres per kilogram per minute, 1.2 higher compared with the 90 days before,
  Typical value
  of the last 90 days 42.0, before 40.8, Changed from 41 to 42 on 12 November, Running estimate · last updated Wed, 26 Nov"; stale: "…, No change since 1 July, No new estimate
  since 26 September". Dates in the new lines are read long (`DateSkeleton.DAY_MONTH_LONG`). While the value loads, both
  fitness heroes show "—" and read "VO2max, loading"; without a value they read the text they show, "Offline" without a
  connection and "not loaded" for any other failure, as the daily metrics do.
- Charts: a summary ("VO2max over 90 days: 10 estimates, from 40.6 to 42.3, latest 42.3 on 26 November", then
  "Usual range 40.4 to 42.4 millilitres per kilogram per minute." when the band shows) and
  `customActions` "Previous estimate" / "Next estimate".

## 7. States

- **Never had an estimate:** the tile is hidden. If the user opens the detail from elsewhere: "No VO2max estimate yet. Garmin
  estimates it after outdoor runs or walks with heart rate."
- **Range without estimates but older ones exist:** draw the dashed carry-forward across the range from the last older value,
  with the note `No new estimate in this range`.
- **Partial fetch** (fitness age weeks): draw what loaded + "Some weeks couldn't load · Retry".
- Offline: cache, and "Offline" in the attribution line (as for every detail).

## 8. Dev checklist

1. `DetailMetric.Vo2Max` (`HistorySource.MaxMet(28)`, `HistoryChart.Points`, `HigherIsBetter`, threshold 1.0) and
   `DetailMetric.FitnessAge` (`HistorySource.FitnessAgeWeekly`, step line, `LowerIsBetter`, threshold 1.0).
2. `DetailRange.All` (3 years; VO2max reads earlier years on request), offered only for these two. Hide 7D for them.
3. `FitnessAge` model: add `components` (+ `numOfWeeksForIm`, `lastMeasurementDate`, `stale`, `priority`, `potentialAge`,
   `targetValue`), `achievableFitnessAge`, `chronologicalAge`, `previousFitnessAge`, `lastUpdated`. Synthetic fixture exists
   (`fixtures/fitness_age_day.json`).
4. Weekly-sample loader with sequential requests, newest first, cancellable, cached forever for past days. Unit tests
   for sample dates, carry-forward and the change line.
5. Replace the VO2max card with the shared Fitness card.
