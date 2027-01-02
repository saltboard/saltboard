# Saltboard — Health data guide

For the PM, designers and developers. Saltboard is a wellness viewer, **not** a medical device.

No alerts or interpretations about medical conditions (e.g. arrhythmia, apnoea, SpO2 thresholds): that would change
the intended purpose (EU MDR) and needs a legal review in an issue first. The same wording applies to store listings
and the website.

## 1. Core principles

- **Compare a person with themselves.** The default comparison is their own baseline: the 7-day mean for "this week" and the 28-day mean or median for "usual". Use population norms only where Section 3 lists one.
- **Trust Garmin's own classifications** (HRV status, sleep score qualifiers, stress bands). Do not invent thresholds for HRV, SpO2, VO2max or respiration.
- **Missing is not zero.** If a value is null, show "—" and "No data". Leave the day out of averages and charts.
- **Baseline validity:** a baseline needs at least 14 valid days out of 28. Below that, show the value with no comparison.
- **Wording:** use "trend", "compared with your usual", "higher than your 4-week average", "may", "consider". Never use "abnormal", "risk", "diagnosis", "unhealthy", "warning" or disease names.
- **Info-sheet footer:** "Saltboard shows trends from your Garmin device, not medical advice. If you feel unwell, talk to a doctor."

## 2. Metric reference (Today / Trends)

Δ-color: **↑good** = a rise is favorable, **↓good** = a fall is, **Neutral** = arrow and number only. Changes within the threshold show as "about the same", uncolored.

| Metric | Tooltip (one sentence) | Unit / rounding | Week & Month aggregate | Compare with | Δ-color (threshold) |
|---|---|---|---|---|---|
| Steps | Steps counted by your watch today. | steps, integer, thousands separator | Daily **average** (primary) + **total** | 28-day daily average; their goal (10,000) | ↑good (±10%) |
| Distance | Distance covered on foot today, including activities. | km, 1 decimal | Total + daily average | 28-day average | ↑good (±10%) |
| Calories | The total is the energy your body uses in a day, in two parts: active calories are burned through movement, resting calories are what your body needs at rest. Trends has the active ones alone. | kcal, integer | Daily average (Trends: + total) | 28-day average | Neutral (estimate) |
| Intensity minutes | Minutes of moderate activity plus double the vigorous minutes. | min, integer | Weekly **total** (Mon–Sun); Month: mean per week | WHO target 150/wk (their Garmin goal) | ↑good (vs goal) |
| Resting HR | Your lowest typical heart rate at rest, measured over the day. | bpm, integer | **Mean** of daily values | 28-day mean | ↓good (±3 bpm) |
| HRV (overnight) | Variation between heartbeats while you sleep. Higher than your usual generally means you are well recovered. | ms, integer | Show Garmin `weeklyAvg` + `status`; Month: mean of nightly values | Garmin `baseline` band (`balancedLow`–`balancedUpper`) | Use Garmin status: BALANCED = good, UNBALANCED/LOW = attention, POOR = attention |
| Sleep duration | Total time asleep last night, excluding awake time. | h + min (7 h 24 min) | **Mean** per night + count of nights < 7 h | Adult recommendation ≥ 7 h; their Garmin sleep need | ↑good up to the need, neutral above 9 h (±20 min) |
| Sleep score | Garmin's 0–100 rating of last night's sleep. | integer + Garmin qualifier (Excellent/Good/Fair/Poor) | Mean | 28-day mean | ↑good (±5) |
| Sleep stages | Time in deep, light and REM sleep and time awake. | h + min and % | Mean per night | Garmin's per-stage optimal range (from `sleepScores`) | Use Garmin qualifier text only |
| Stress (avg) | Garmin's 0–100 estimate of how hard your body is working. | integer; the app's bands 0–25 rest, 26–50 low, 51–75 medium, 76–100 high | Mean | 28-day mean | ↓good (±5) |
| Body Battery | Garmin's 0–100 estimate of your energy reserves, not a medical measurement. | integer; show high / low of the day | Mean of daily high; mean of overnight charge (the `SLEEP` events of the night ending on the day, naps excluded; a night without one is missing, not 0) | 28-day mean | ↑good (±10) |
| SpO2 (avg) | Average blood-oxygen estimate from the wrist sensor. | %, integer | Mean | 28-day mean only | Neutral (wrist SpO2 is noisy; never color red) |
| VO2max | Garmin's estimate of your aerobic fitness. | ml/kg/min, integer; medians 1 decimal | **Latest** value + change over the period; detail: median of 90 days against the 90 before, and yearly medians (§2.3) | His own trend, up to all years | ↑good (±1) |
| Fitness age | Garmin's estimate of your body's age based on fitness measures. | years, 1 decimal | Latest | His previous value | ↓good (±1) |
| Weight / body fat | Your most recent weigh-in. | kg, 1 decimal; % 1 decimal | Latest + mean of the period's weigh-ins | His previous month | **Neutral** (show the arrow only, no color, no judgment) |

Notes:

- Averages and comparisons use completed days (Trends, the period before and "your usual" alike): a day that is not over
  would read as a fall. Totals and charts still show today, and a total says so; every average and every comparison
  leaves it out (`comparableDays`, `PeriodDays.headline`). Before the first completed day today's own number stands there and is named "today so far".
  - The running week compares its completed days with the same weekdays of the week before, the running month with the
    same first days of the month before (with all of it when it is shorter: on 31 March, 30 days against February's 28).
    On the first day of a week or month no day is completed, so nothing is compared.
  - **Worn days only, the same in both:** a day without a value in one of the two periods is left out of both, so a Monday is
    not compared with a whole week. At least half of the days must be left, otherwise nothing is compared. Days that are
    left out are said: "Mon – Wed (2 of 3 days): 25% more than the week before" (`PeriodComparison`).
  - A past week or month compares whole with whole. The text always says "the week before" / "the month before", and in a
    running period it names the days that count ("Mon – Tue").
  - **Days at goal** count the completed days with steps, and today once it has reached the goal, each against its own goal (`ux-trends.md` §2).
  - **Completed at midnight**, because the value grows or moves during the day: steps, distance, active calories,
    intensity minutes (Month), resting HR, stress and the Body Battery high.
  - **Final once the watch has sent them**: the metrics of the night that ends on the day, sleep duration, sleep
    score, HRV and the overnight charge. Today counts as soon as it has a value, also on the first day.
  - The totals of a running period (a week's intensity minutes, the activity time) are not compared at all. VO2max and
    weight compare single readings, not days.
- Intensity minutes: Garmin counts **moderate + 2 × vigorous**, in bouts of at least 10 continuous minutes on older firmware ([Garmin manual](https://www8.garmin.com/manuals/webhelp/fenix5/EN-US/GUID-63522E07-AD5E-4D2D-B680-3129A2300238.html)). Compute `moderate + 2*vigorous` from the daily summary. Do not add activity intensity minutes again, because they are already included.
- HRV: no population ranges. If `status` is null, show the nightly value labeled "building baseline" or "not available on this device".
- HRV status share (HRV detail, 7D and 30D): "Balanced on 24 of 30 days", the days of the range with the
  latest Garmin status; Garmin's word, no judgement of ours. It shows with at least 4 (7D) / 15 (30D)
  days that have a status, otherwise the line is left out (`HrvStatusMath`).
- Sleep timing (sleep detail, 7D and 30D): "Usually 23:20–07:05 · varies by about 40 min", the circular medians of the
  local start and end times (across midnight) and the standard deviation of the sleep midpoint, rounded to 5 min.
  It needs at least 5 nights with both times in 7 days and 15 in 30 days, otherwise the line is left out (missing
  is not zero). No direction, no judgement, no colour (`SleepRegularity`). TalkBack
  reads the times and the variation as words: "Usually 23:20 to 07:05, varies by about 40 minutes". When the
  variation rounds to 0 min, the line shows only the times ("Usually 23:20–07:05").
- Nights of 7 h or more: Trends counts the nights **under** 7 h in the Sleep card ("8 of 25 nights under
  7 h"); a night of exactly 7 h is not short. This count, R3 and R4 take a night in the whole minutes it is shown
  in: 6:59:40 is "7h 00m" and not short (`ShortNights.isShort`).
- Hot-season note (resting HR and sleep detail, 7D and 30D): "Hot months often raise resting heart rate." and
  "Hot months can shorten sleep.", no colour, under the comparison. It shows when
  the shares of May–Sep days (the R8 months) in the shown days and in the days they are compared with differ by
  50 points or more, exactly 50 included: the detail compares the last 7 or 30
  full days or nights with as many before them; without a comparison there is no note. Dates only, no weather (`HotSeason`).

- Averages on Me: the resting heart rate over the last 28 full days, the sleep over the last 28 nights, the steps over the
  last 14 full days. Days without a value are left out and the text says how many counted. They are the person's level,
  not a comparison: no change, no colour.

### 2.1 Usual range

The person's own usual, drawn as the baseline band behind a chart (`UsualBand`; which charts draw it:
`ux-metric-detail.md` "Usual band"). Days without a value are left out (missing ≠ zero).

| Rule | Value |
|---|---|
| Band | the usual ± a fixed threshold; HRV uses Garmin's own balanced range, no band of ours |
| Thresholds (exactly at the threshold counts) | resting HR ±3 bpm, sleep ±20 min, Body Battery high ±10, stress ±5, VO2max ±1; changes of these metrics below them are "about the same" everywhere (detail, Trends, Me) |
| Never | population ranges, notifications, badges, streaks, goals, scores, a thresholded "see a doctor" |

### 2.2 Body composition (`ux-metric-detail.md` "Weight")

Body fat %, muscle mass and fat mass (weight × body fat %) from a bioimpedance scale. Single readings are off by
several points; changes over weeks under the same conditions are far more reliable, so only smoothed trends and
group comparisons are shown. Neutral like weight: arrow + number + words, never colour, never "lost/gained".

| Rule | Value |
|---|---|
| Readings | per day the last weigh-in with a weight; body fat only within 2–75 %, muscle only > 0 and < weight, body water only within 20–85 %; 0/null (manual entries) = not measured |
| Chart (Weight detail) | Weight · Body fat (%) · Muscle (kg/lb) · Body water (%) switch, one metric at a time; dots = weigh-ins, solid line = 14-day mean where ≥ 3 weigh-ins fall in those 14 days, drawn between two such means at most 14 days apart |
| Change | mean of the first 3 vs the last 3 weigh-ins with body fat, mean dates ≥ 28 days apart; fat mass, muscle (only when all 6 have it), weight; "about the same" within ±0.5 kg (exactly 0.5 counts); Weight detail: the shown range (30D+) |
| Recomposition line | weight about the same, fat mass lower, muscle higher |
| Body water | shown like body fat: a percentage, neutral, no healthy range or target; BIA water moves with drinking, meals and exercise, so the About text names it as an estimate |
| Never | bone mass trends, BMI, reference ranges, goals, colour; all of it hidden with "Show weight" off, also the body fat and BMI rows of the fitness age detail |
| Accuracy note (About) | estimates from bioimpedance; a single reading can be off by a few percent and moves with hydration, meals and exercise; the trend over weeks, weighed under the same conditions, is more reliable |

### 2.3 VO2max over time (`ux-fitness-metrics.md` §3)

A single estimate moves with heat, sleep, terrain and wrist heart rate, so the detail compares **medians**, never one
estimate with another:

| Rule | Value |
|---|---|
| Recent change | median of the last 90 days against the 90 days before |
| Change over the years | median of the first calendar year against the latest one, of the years whose estimates lie in at least 3 different months (`Vo2Trend.MIN_MONTHS`): a few weeks, such as the first with a watch or a January, do not stand for their year. Without two such years there is no change |
| A year with fewer months | keeps its median in the list of years and its line in the chart; it is only not compared |
| The line of a year | from its first to its last estimate, on Me and in the detail: it says nothing about the months without one |
| Least data | 3 estimates in each half or year, and every day of it read (a year from 1 January on): no median of a part |
| Threshold | ±1 ml/kg/min on the shown medians; below it "about the same" |
| A sport that is over | no estimate in the last 12 months: no Running / Cycling switch; the two are never merged |
| The number itself | Garmin's own whole number of the latest estimate (`vo2MaxValue`, the precise value rounded half up only where Garmin sends none), on Me, in the detail, in the list of all metrics and in Today's row alike. It can lie beside a typical value of the last 90 days that is almost 1 higher or lower: one is the latest estimate, the other a median with one decimal |
| Axis of the charts | whole numbers around the middle of the values, at least 4 ml/kg/min from end to end (`Vo2Trend.AXIS_SPAN`), on Me and in the detail: changes within the threshold must look small |
| Where | the detail and Me (`ux-me.md` §3), by the same rules; Me shows both changes in the text colour of its card |
| Wording | "typical value", never "median", in the app |
| Not said | why it changed, a category, a comparison with other people |

### 2.4 The last weeks and the own months (`ux-me.md` §5, §6)

What Me compares, and from when on it says anything. Both sides are averages of days or nights (medians for the two fitness
estimates), rounded as they are shown before they are compared, so the difference is what a reader gets from the two numbers.

| Metric | Last | Before | Least data | Steady below |
|---|---|---|---|---|
| VO2max | 90 days, median | the 90 days before | 3 estimates each (§2.3) | ±1 ml/kg/min |
| Fitness age | 90 days, median of a value every four weeks | the 90 days before | 3 values each | ±1 year |
| Intensity minutes a week | 4 full weeks, Monday to Sunday | the 12 weeks before | 21 and 56 worn days | ±10% |
| Steps a day | 28 full days | the 90 days before | 14 and 45 worn days | ±10% |
| Sleep | 28 nights, the last one included | the 90 nights before | 14 and 45 nights | ±20 min |
| Resting HR | 28 full days | the 90 days before | 14 and 45 days | ±3 bpm |
| HRV | nights of the last 28 that Garmin called balanced, of those with a status | none | 15 nights with a status | no change is shown |

- The thresholds are those of the detail, of Trends and of the usual band (`DetailMetric.threshold`, `UsualBand`): one
  definition of "about the same" per metric. A change exactly at the threshold counts.
- **Means, not medians**, for days and nights: the tile of Me, Trends and the usual of the detail are means, and the same
  days must give the same number everywhere. Over 28 days one unusual day weighs little against the thresholds. Estimates
  are few and jump, so theirs are medians. The components of the fitness age are averages over weeks
  (`numOfWeeksForIm`), so a value every four weeks is enough, for a quarter of the requests of one a week.
- **Windows** never overlap. 28 days hold every weekday four times, so a weekend does not tip the comparison. A holiday, an
  illness or the season can be the whole reason of a change; the app knows none of them, so it names no cause, and only the
  numbers and the windows are shown.
- **"Improving"** only where one direction is better for every adult: VO2max up, fitness age down, intensity minutes up as
  long as the weeks before were under the WHO's 150. Both halves of the four weeks must then lie above the weeks before:
  one strong week is higher, not better. Sleep, resting heart rate, HRV and steps are higher, lower or steady: more sleep
  may be recovery or illness, a lower heart rate fitness or a new medicine, and more steps are not better for everybody.
- **Completed days only:** no average holds today, except the sleep of the night that is over.
- **Worn days only** (`WornDays`): watch data, steps above 0 and a heart rate. A watch in a drawer sends days, too, with no
  or a few steps; they are left out, never counted as low. On a watch without a heart rate the steps decide. Garmin's
  answer has no hours of wear, so a day worn for a part counts. The intensity minutes of a week are the mean of the worn
  days times 7, so a missing day is no day without exercise; in Trends a week is its plain total.
- **Below the reference** (§3): the intensity minutes and the sleep of this table when they are under 150 minutes a week and
  under 7 hours. The value, the reference "for adults" and its source, nothing else. The age is
  the actual age in Garmin's fitness age answer, which can be there without a fitness age: under 18 nothing is shown, nor
  when that request fails; without an age in the answer the rows are shown, as they say that the reference is for adults.
  Intensity minutes that are "improving" are not listed, so no metric is praised and found too low at once.
- **Own months** (`OwnMonthsBuilder`): a completed month is valid with at least 20 worn days. From 12 valid months of the last
  36 the last one is compared with those before it, unless it is more than three months old. Steps and floors are means per
  worn day, intensity minutes per week, the running distance is the sum of the recorded runs, to the tenth
  of a kilometre or mile that is shown. Never other people, never a percentile, never sleep, heart rate, HRV or weight.

### 2.5 What Garmin documents about its metrics

The only things the app and these docs say about how Garmin makes a number, with Garmin's own pages as the source
(`AGENTS.md`, "No guesses about Garmin"). What is not here is not known: the text then says only that it is Garmin's
estimate. What the API's answer itself shows (fields, units, a 404 for a day without data) needs no source.

| Metric | What Garmin says | Source |
|---|---|---|
| VO2max | Separate estimates for running and cycling. It needs heart rate and an outdoor run with GPS, or a ride with a power meter, at moderate or high intensity for some 10 to 20 minutes | [Forerunner manual](https://www8.garmin.com/manuals/webhelp/GUID-A315BE5B-E191-4238-9712-D9C368997ADB/EN-GB/GUID-3E971364-A756-4057-B22D-C41250B2A82B.html) |
| VO2max | Some watches update it with each outdoor walk or run of 15 minutes or longer | [vívoactive 3 Music manual](https://www8.garmin.com/manuals/webhelp/vivoactive3music/EN-GB/GUID-544723AB-D323-480F-8A07-911E89C043A4.html) |
| VO2max | Some watches also estimate it for indoor rowing | [fēnix manual](https://www8.garmin.com/manuals/webhelp/GUID-708A8F4D-9A78-49CF-9528-DE109BBCC472/EN-US/GUID-3E971364-A756-4057-B22D-C41250B2A82B.html) |
| VO2max | The watch needs a few runs before it shows a running estimate | [manual](https://www8.garmin.com/manuals/webhelp/GUID-3B607AEB-9EB5-4BF3-A38D-1F9926BB9F65/EN-GB/GUID-015C6746-435D-48E0-8ED8-CA2C81684E38.html) |
| HRV status | The watch needs three weeks of consistent sleep data to show it | [manual](https://www8.garmin.com/manuals/webhelp/GUID-4A2D3019-BA14-49BD-B371-4214D187D493/EN-US/GUID-9282196F-D969-404D-B678-F48A13D8D0CB.html) |
| Fitness age | Newer watches: activity intensity, resting heart rate, and body fat (Index scale) or else BMI, not VO2max. Some others: VO2max compared with people of the same sex | [Garmin technology page](https://garmin.ae/garmin-technologies/fitness-age), [manual](https://www8.garmin.com/manuals/webhelp/GUID-D3BE589F-1A6C-4B6F-9ABC-07DB9AA6C739/EN-US/GUID-6D620475-B643-4701-9953-A76A022C07A8.html) |
| Sleep need | Starts from a baseline that depends on the age; daily and longer-term activity, recent sleep, naps and HRV change it; between 7 and 9 hours | [Garmin blog](https://www.garmin.com/en-ZA/blog/fitness/five-factors-garmin-sleep-coach-uses-to-find-your-sleep-needs/), [Garmin technology page](https://garmin.com.my/minisite/garmin-technology/health-science/sleep-coach) |
| Intensity minutes | Moderate + 2 × vigorous | the note in §2 |
| Body composition | What the Index scale measures, and the last reading of the day | `ux-metric-detail.md` "Weight", Sources |

## 3. Evidence-based reference points (the only ones to use)

| Topic | Reference | Source |
|---|---|---|
| Physical activity | 150–300 min moderate **or** 75–150 min vigorous aerobic activity per week, plus muscle strengthening on ≥ 2 days | WHO 2020 guidelines: <https://www.who.int/publications/i/item/9789240015128> |
| Sleep | Adults: ≥ 7 h per night on a regular basis | AASM/SRS consensus (Watson et al., 2015): <https://jcsm.aasm.org/doi/10.5664/jcsm.4758> |
| Steps | Benefit rises up to about 8,000–10,000 steps/day for adults under 60. Treat this as context, not a pass/fail target | Paluch et al., Lancet Public Health 2022: <https://doi.org/10.1016/S2468-2667(21)00302-9> |
| Heat | Exercise in heat raises HR and perceived effort. Adapt intensity and hydrate | ACSM position stand, exertional heat illness (2023): <https://doi.org/10.1249/MSS.0000000000003154> |

Do not show a reference range for HRV, SpO2, respiration, stress, Body Battery, VO2max or body composition.

## 4. Local insight rules

Evaluate daily after sync. A rule speaks in the card it is about, never in a card of its own: on Today at most one per
card (`ux-home.md` §5.10), on Trends R5 in the intensity tile (`ux-trends.md`). R4 also stands in the sleep detail. R6 is said by the tile's
"123 of 150", on Trends and on Today; R11 is the change of VO2max on Me and in its detail. Severity: `info` (ℹ), `positive` (✓), `attention` (⚠, never red). Baseline = 28-day mean excluding today.

| # | Condition | Message | Severity |
|---|---|---|---|
| R1 | RHR ≥ baseline + 5 bpm **and** (HRV status ∈ {UNBALANCED, LOW, POOR} **or** last-night HRV < `balancedLow`) | "Your resting heart rate is up and HRV is below your usual. Your body may be under strain, so consider an easy day." | attention |
| R2 | RHR ≥ baseline + 5 bpm for 3 days in a row (HRV not low) | "Your resting heart rate has been higher than usual for a few days. Too little rest, heat or a busy week can all play a part." | info |
| R3 | Sleep < 6 h last night | "You slept under 6 hours. An earlier night could help you recover." | attention |
| R4 | ≥ 3 of the last 7 nights < 7 h | "Last 7 nights: {n} under 7 hours", on Today and in the sleep detail (7D and 30D) | info |
| R5 | Weekly intensity minutes ≥ 150 | "Goal met" in the intensity tile; month: "Goal of 150 met" when the average week reaches it | positive |
| R6 | It is Thursday or later, the week is < 75 min, and 150 is still reachable | the tile's "{n} of 150" | info |
| R7 | HRV status BALANCED and RHR ≤ baseline for 3+ days | "Your recovery signals look steady compared with your usual." | positive |
| R8 | Run, walk or cycle logged in May–Sept and start time between 10:00 and 17:00 local | "Dubai summer heat raises heart rate and effort. Early morning or evening sessions are easier. Drink well." | info |
| R9 | Run in May–Sept, any time | Add this footnote on the activity: "Hot-season run. Pace and HR aren't directly comparable with cooler months." | info |
| R10 | Stress average ≥ baseline + 10 for 3 days | "Your stress level has been higher than usual. A walk or some quiet time might help." | info |
| R11 | VO2max up ≥ 1 over 90 days | the change on Me ("↑ 1.2 vs the 90 days before") and "Improving" | positive |

Weather is not available in the Personal API. The heat rules use the month only (May–September = hot season in Dubai). Water sports are excluded from R8.

Never generate insights from SpO2, respiration or a single HR spike.

## 5. Activity screens

Common to all activities: duration, distance (if > 0), avg/max HR, active calories, **time in HR zones** (bar per zone, labeled "Z1 Warm-up … Z5 Max", using the zone boundaries in `hr_zones`), and intensity minutes. **One average pace and speed per activity**: the distance over the **moving time** (`movingDuration`), which the list and the details of the API both give, so every screen, the share image and TalkBack say the same (`core/metric/AverageSpeed.kt`). Where the distance or the moving time is missing or 0, or the moving time is longer than the duration (by more than the second a rounding can add), `averageSpeed` stands in for both, and no moving time is shown. The **duration** is `duration` everywhere and can hold stops, so distance over duration can be slower than the pace: the details show "Moving" beside it wherever the two times differ, and the share image and joined sessions offer it too. Rows have room for the duration only.

| Type | Show | Derive / caveat |
|---|---|---|
| Running | Pace (min:ss /km from the moving time), avg HR, cadence (steps/min), stride length, elevation gain, km splits from FIT/laps, zones | Optional **aerobic decoupling** (speed:HR ratio, 1st half ÷ 2nd half − 1) for steady runs ≥ 40 min; < 5% = "steady" |
| Open-water swim | Distance (m; yd or mi in imperial, `ux-units.md` §1), pace **/100 m or /100 yd** (from the moving time), SWOLF, total strokes, stroke rate (spm), distance per stroke, water temp (`averageTemperature`) | GPS drifts in water: label distance "approx." Wrist HR in water is unreliable: grey out HR/zones with ⓘ "Wrist heart rate is less accurate in water" (the ⓘ opens the tile's info sheet, `ux-activity-extras.md` §1.2.1) |
| Wakesurf | Session time, **ride count** (each ride is a separate ~5-min activity, so count that day's wakesurf activities, or laps if > 1), max speed (km/h) | Same HR caveat as swimming. No pace. Elevation is a sentinel (−500): hide it |
| Walking | Steps, distance, pace, avg HR, duration | Short auto-detected walks: list them under "Other movement", not as workouts |
| Indoor cardio | Duration, avg/max HR, zones, calories | No distance or pace |
| Cycling | Distance, avg/max speed (km/h), elevation gain, avg HR, zones | Cadence/power only if a sensor is in the FIT file |
| Balance board | Duration, avg HR | Likely logged as "other" |

Training effect/load, recovery time, readiness, training status and race predictions are **not in the Personal API**. Do not show or approximate them.

### Device and data-quality caveats

- **fenix 6 era data:** no overnight HRV, and sleep score/stages may be missing. Show "Not recorded by this device", not gaps that look like bad nights.
- The device comes from the FIT file (the Personal API summary lacks `deviceId`). Show it in activity details.
- Wrist HR is less accurate during water sports, strength work and wrist-flexing activities. Avoid HR-based insights for those sessions.
- Days with < 12 h of wear: exclude from RHR, stress and steps baselines.

## 6. Accessibility of health information

- **Never use color alone.** Every delta has an arrow (▲/▼/▬), a signed number ("+4 bpm") and a word ("higher than usual"). The severity of an insight is told by its icon (✓, ℹ, ⚠) and its words; the icon takes the message's text color. A verdict without color (Today's vitals tiles) needs only the number and the words.
- Use a color-blind-safe pair for good and attention (blue/amber, not green/red), and meet WCAG 2.2 AA contrast (4.5:1 text, 3:1 graphics).
- Give charts a TalkBack text summary ("Resting heart rate, last 28 days: average 57, today 54, 3 below usual"), with units spelled out.
- Support font scaling to 200% without truncating numbers. Open tooltips from a labeled ⓘ button, not hover or long-press only.
