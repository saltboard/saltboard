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

## 2. Metric reference (Today / Week / Month)

Δ-color: **↑good** = a rise is favorable, **↓good** = a fall is, **Neutral** = arrow and number only. Changes within the threshold show as "about the same", uncolored.

| Metric | Tooltip (one sentence) | Unit / rounding | Week & Month aggregate | Compare with | Δ-color (threshold) |
|---|---|---|---|---|---|
| Steps | Steps counted by your watch today. | steps, integer, thousands separator | Daily **average** (primary) + **total** | 28-day daily average; their goal (10,000) | ↑good (±10%) |
| Distance | Distance covered on foot today, including activities. | km, 1 decimal | Total + daily average | 28-day average | ↑good (±10%) |
| Active calories | Energy burned through movement, on top of your resting burn. | kcal, integer | Daily average + total | 28-day average | Neutral (estimate) |
| Intensity minutes | Minutes of moderate activity plus double the vigorous minutes. | min, integer | Weekly **total** (Mon–Sun, same as Garmin); Month: mean per week | WHO target 150/wk (their Garmin goal) | ↑good (vs goal) |
| Resting HR | Your lowest typical heart rate at rest, measured over the day. | bpm, integer | **Mean** of daily values | 28-day mean | ↓good (±3 bpm) |
| HRV (overnight) | Variation between heartbeats while you sleep. Higher than your usual generally means you are well recovered. | ms, integer | Show Garmin `weeklyAvg` + `status`; Month: mean of nightly values | Garmin `baseline` band (`balancedLow`–`balancedUpper`) | Use Garmin status: BALANCED = good, UNBALANCED/LOW = attention, POOR = attention |
| Sleep duration | Total time asleep last night, excluding awake time. | h + min (7 h 24 min) | **Mean** per night + count of nights < 7 h | Adult recommendation ≥ 7 h; their Garmin sleep need | ↑good up to the need, neutral above 9 h |
| Sleep score | Garmin's 0–100 rating of last night's sleep. | integer + Garmin qualifier (Excellent/Good/Fair/Poor) | Mean | 28-day mean | ↑good (±5) |
| Sleep stages | Time in deep, light and REM sleep and time awake. | h + min and % | Mean per night | Garmin's per-stage optimal range (from `sleepScores`) | Use Garmin qualifier text only |
| Stress (avg) | Garmin's 0–100 estimate of how hard your body is working, based on heart-rate variability. | integer; bands 0–25 rest, 26–50 low, 51–75 medium, 76–100 high | Mean | 28-day mean | ↓good (±5) |
| Body Battery | Garmin's 0–100 estimate of your energy reserves. | integer; show high / low of the day | Mean of daily high; mean of overnight charge | 28-day mean | ↑good (±10) |
| SpO2 (avg) | Average blood-oxygen estimate from the wrist sensor. | %, integer | Mean | 28-day mean only | Neutral (wrist SpO2 is noisy; never color red) |
| VO2max | Garmin's estimate of your aerobic fitness. | ml/kg/min, integer | **Latest** value + change over the period | His own 6–12-month trend | ↑good (±1) |
| Fitness age | Garmin's estimate of your body's age based on fitness measures. | years, integer | Latest | His previous value | ↓good (±1) |
| Weight / body fat | Your most recent weigh-in. | kg, 1 decimal; % 1 decimal | Latest + mean of the period's weigh-ins | His previous month | **Neutral** (show the arrow only, no color, no judgment) |

Notes:

- Intensity minutes: Garmin counts **moderate + 2 × vigorous**, in bouts of at least 10 continuous minutes on older firmware ([Garmin manual](https://www8.garmin.com/manuals/webhelp/fenix5/EN-US/GUID-63522E07-AD5E-4D2D-B680-3129A2300238.html)). Compute `moderate + 2*vigorous` from the daily summary. Do not add activity intensity minutes again, because they are already included.
- HRV: no population ranges. If `status` is null, show the nightly value labeled "building baseline" or "not available on this device".
- HRV status share (Week/Month, Snapshot): "Balanced on 24 of 30 days", the days of the period up to today with the
  latest Garmin status; Garmin's word, no judgement of ours. Week/Month show it with at least 4 (week) / 15 (month)
  days that have a status, otherwise the line is left out (`HrvStatusMath`).
- Sleep timing (Week/Month, Snapshot): "Usually 23:20–07:05 · varies by about 40 min", the circular medians of the
  local start and end times (across midnight) and the standard deviation of the sleep midpoint, rounded to 5 min.
  It needs at least 5 nights with both times in a week or 7-day window and 15 in a month or 30-day window, otherwise
  the line is left out (missing is not zero). No direction, no judgement, no colour (`SleepRegularity`). TalkBack
  reads the times and the variation as words: "Usually 23:20 to 07:05, varies by about 40 minutes". When the
  variation rounds to 0 min, Week/Month show only the times ("Usually 23:20–07:05").
- Nights of 7 h or more: Week/Month count the nights **under** 7 h in the Sleep card's header ("8 of 25 nights under
  7 h"); a night of exactly 7 h is not short. The Snapshot Sleep card counts the same nights from the other side
  ("Nights of 7 h or more: 17 of 30").
- Hot-season note (Week/Month, Snapshot): "Hot months often raise resting heart rate." on the resting HR card and
  "Hot months can shorten sleep." on the Sleep card, `labelSmall`, no colour, under the change lines. It shows when
  the shares of May–Sep days (the R8 months) in the shown days and in the days they are compared with differ by
  50 points or more, exactly 50 included: Week/Month compare the period's days up to today with the previous
  period (the comparison of the change lines), Snapshot the recent window with its baseline. Dates only, no
  weather (`HotSeason`).

### 2.1 Snapshot tab (`ux-snapshot-tab.md` §1)

Slow signals against the user's own usual, in rolling windows: **Weeks** = last 7 days vs the 28 before, **Months** =
last 30 days vs the 90 before. Days without a value are left out (missing ≠ zero); resting HR ends yesterday.

| Rule | Value |
|---|---|
| Window validity | Weeks: recent ≥ 4 of 7 days, baseline ≥ 14 of 28; Months: ≥ 15 of 30 and ≥ 45 of 90. Recent invalid → no number ("Not enough nights…"); baseline invalid → number + "Building your usual · x of y" and no direction |
| Thresholds (exactly at the threshold counts) | resting HR ±3 bpm, sleep ±20 min, sleep score ±5, VO2max ±1, fitness age ±1 (rounded), **weight ±0.5 kg (neutral, never coloured)** |
| "Since" | first day of the current run outside the band (baseline mean ± threshold) on the daily 7-day mean; reset when it re-enters; none for weight |
| Weight direction | only with ≥ 3 weigh-ins in each window (means compared); otherwise vs the previous weigh-in with its date. Body composition: §2.2 (fat mass / muscle over 90 days); no BMI |
| HRV | Garmin's status only (no ms delta of ours), "since" date of the status run and the share of days with it |
| Hot-season note | when the shares of May–Sep days in the recent window and the baseline differ by ≥ 50 points: "Hot months often raise resting heart rate." / "Hot months can shorten sleep." (R8 months) |
| Never | notifications, badges, streaks, goals, scores, summaries, a thresholded "see a doctor" |

### 2.2 Body composition (`ux-metric-detail.md` "Weight")

Body fat %, muscle mass and fat mass (weight × body fat %) from a bioimpedance scale. Single readings are off by
several points; changes over weeks under the same conditions are far more reliable, so only smoothed trends and
group comparisons are shown. Neutral like weight: arrow + number + words, never colour, never "lost/gained".

| Rule | Value |
|---|---|
| Readings | per day the last weigh-in with a weight; body fat only within 2–75 %, muscle only > 0 and < weight; 0/null (manual entries) = not measured |
| Chart (Weight detail) | Weight · Body fat (%) · Muscle (kg/lb) switch, one metric at a time; dots = weigh-ins, dashed line = 14-day mean where ≥ 3 weigh-ins fall in those 14 days |
| Change | mean of the first 3 vs the last 3 weigh-ins with body fat, mean dates ≥ 28 days apart; fat mass, muscle (only when all 6 have it), weight; "about the same" within ±0.5 kg (exactly 0.5 counts); Weight detail: the shown range (30D+); Snapshot: the last 90 days |
| Recomposition line | weight about the same, fat mass lower, muscle higher |
| Never | water % or bone mass trends, BMI, reference ranges, goals, colour; all of it hidden with "Show weight" off |
| Accuracy note (About) | estimates from bioimpedance; a single reading can be off by a few percent and moves with hydration, meals and exercise; the trend over weeks, weighed under the same conditions, is more reliable |

## 3. Evidence-based reference points (the only ones to use)

| Topic | Reference | Source |
|---|---|---|
| Physical activity | 150–300 min moderate **or** 75–150 min vigorous aerobic activity per week, plus muscle strengthening on ≥ 2 days | WHO 2020 guidelines: <https://www.who.int/publications/i/item/9789240015128> |
| Sleep | Adults: ≥ 7 h per night on a regular basis | AASM/SRS consensus (Watson et al., 2015): <https://jcsm.aasm.org/doi/10.5664/jcsm.4758> |
| Steps | Benefit rises up to about 8,000–10,000 steps/day for adults under 60. Treat this as context, not a pass/fail target | Paluch et al., Lancet Public Health 2022: <https://doi.org/10.1016/S2468-2667(21)00302-9> |
| Heat | Exercise in heat raises HR and perceived effort. Adapt intensity and hydrate | ACSM position stand, exertional heat illness (2023): <https://doi.org/10.1249/MSS.0000000000003154> |

Do not show a reference range for HRV, SpO2, respiration, stress, Body Battery, VO2max or body composition.

## 4. Local insight rules

Evaluate daily after sync. Show **at most 2**, highest severity first, 3-day cooldown per rule. Severity: `info` (ℹ), `positive` (✓), `attention` (⚠ amber, never red). Baseline = 28-day mean excluding today.

| # | Condition | Message | Severity |
|---|---|---|---|
| R1 | RHR ≥ baseline + 5 bpm **and** (HRV status ∈ {UNBALANCED, LOW, POOR} **or** last-night HRV < `balancedLow`) | "Your resting heart rate is up and HRV is below your usual. Your body may be under strain, so consider an easy day." | attention |
| R2 | RHR ≥ baseline + 5 bpm for 3 days in a row (HRV not low) | "Your resting heart rate has been higher than usual for a few days. Rest, heat or a busy week can all play a part." | info |
| R3 | Sleep < 6 h last night | "You slept under 6 hours. An earlier night could help you recover." | attention |
| R4 | ≥ 3 of the last 7 nights < 7 h | "Several short nights this week. Most adults do best with 7+ hours." | info |
| R5 | Weekly intensity minutes ≥ 150 | "You've hit 150 intensity minutes this week. Nice work!" | positive |
| R6 | It is Thursday or later, the week is < 75 min, and 150 is still reachable | "{n} intensity minutes to go to reach 150 this week." | info |
| R7 | HRV status BALANCED and RHR ≤ baseline for 3+ days | "Your recovery signals look steady compared with your usual." | positive |
| R8 | Run, walk or cycle logged in May–Sept and start time between 10:00 and 17:00 local | "Dubai summer heat raises heart rate and effort. Early morning or evening sessions are easier. Drink well." | info |
| R9 | Run in May–Sept, any time | Add this footnote on the activity: "Hot-season run. Pace and HR aren't directly comparable with cooler months." | info |
| R10 | Stress average ≥ baseline + 10 for 3 days | "Your stress level has been higher than usual. A walk or some quiet time might help." | info |
| R11 | VO2max up ≥ 1 over 90 days | "Your VO2max estimate has improved over the last 3 months." | positive |

Weather is not available in the Personal API. The heat rules use the month only (May–September = hot season in Dubai). Water sports are excluded from R8.

Never generate insights from SpO2, respiration or a single HR spike.

## 5. Activity screens

Common to all activities: duration, distance (if > 0), avg/max HR, active calories, **time in HR zones** (bar per zone, labeled "Z1 Warm-up … Z5 Max", using the zone boundaries in `hr_zones`), and intensity minutes. Use **moving time** for pace and speed, and show elapsed time alongside it.

| Type | Show | Derive / caveat |
|---|---|---|
| Running | Pace (min:ss /km from `averageMovingSpeed`), avg HR, cadence (steps/min), stride length, elevation gain, km splits from FIT/laps, zones | Optional **aerobic decoupling** (speed:HR ratio, 1st half ÷ 2nd half − 1) for steady runs ≥ 40 min; < 5% = "steady" |
| Open-water swim | Distance (m), pace **/100 m** (from moving speed), SWOLF, total strokes, stroke rate (spm), distance per stroke, water temp (`averageTemperature`) | GPS drifts in water: label distance "approx." Wrist HR in water is unreliable: grey out HR/zones with ⓘ "Wrist heart rate is less accurate in water" (the ⓘ opens the tile's info sheet, `ux-activity-extras.md` §1.2.1) |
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

- **Never use color alone.** Every delta has an arrow (▲/▼/▬), a signed number ("+4 bpm") and a word ("higher than usual"). Severity has an icon (✓, ℹ, ⚠) as well as its color.
- Use a color-blind-safe pair for good and attention (blue/amber, not green/red), and meet WCAG 2.2 AA contrast (4.5:1 text, 3:1 graphics).
- Give charts a TalkBack text summary ("Resting heart rate, last 28 days: average 57, today 54, 3 below usual"), with units spelled out.
- Support font scaling to 200% without truncating numbers. Open tooltips from a labeled ⓘ button, not hover or long-press only.
