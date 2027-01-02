# Metric detail screen

One reusable `MetricDetailRoute(metric, date, range)`; the calories also take what they open with ([Two parts](#two-parts)). It is pushed on the current tab's stack, the nav bar is hidden, and predictive back works.

## Structure

```text
┌ ← Resting heart rate    ‹  › ┐ top bar, "Wed, 3 Dec" under the title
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

- **Top bar:** the one of `ux-period-navigation.md` §1, with a back arrow. ‹ › name the day they go to, and › is disabled on today.
- **Hero status:** Garmin's qualifier where one exists (HRV status, sleep qualifier, stress band). Otherwise it is the Δ against the 28-day usual, following health.md §2.
  A qualifier without its value is neither shown nor read: the reason for the missing value stands alone.
- **Range:** connected `ToggleButton`s inside the History card, right under its title (it belongs to that chart; the card stays
  with a placeholder or the empty text while a range loads or has no data), default 30D. 1Y plots weekly means. The selected date is full `primary`, and other bars are `primary` at 40%; bars in two parts do not fade.
- **Range selector placement** (see below): one History card holds everything the range
  controls.
- **Usual band:** the History chart draws the person's usual range as the baseline band (`android/docs/design.md`
  §5; rules in `UsualBand`, `MetricDetailMath.usualBand`), with a legend under the chart and "Usual range ‹low› to
  ‹high›." at the end of its TalkBack description:

  | Metric | Ranges | Band |
  |---|---|---|
  | Resting HR | all | 28-day usual ± 3 bpm; needs ≥ 14 of 28 valid days, otherwise the note "Building your baseline" |
  | HRV | all | Garmin's balanced range of the latest night on or before the selected date |
  | Sleep | 90D, 1Y | 28-day usual ± 20 min (`health.md` §2.1), behind the duration bars; needs ≥ 14 of 28 nights |
  | VO2max | 90D, 1Y | mean of the estimates in the shown range ± 1; needs ≥ 2 estimates (`ux-fitness-metrics.md` §3). On 1Y this is the 12-month mean; on 90D a 12-month mean would need requests the range does not make, so the band is the range's own average and the legend says so ("average of this range") |

  No other metric has a band (weight never). Sleep and VO2max draw it only on the trend ranges (90D, 1Y), where a
  usual range reads over weeks and months; on 7D/30D a sleep band would sit on the 7 h and sleep-need lines, and a
  30-day VO2max mean is the line itself. The small lines of
  Trends have a band of their own (`ux-trends.md` §6): the usual of the 28 days before the period, by the same thresholds.

## Facts of the range

On 7D and 30D the History card says in words, under Min / Avg / Max, what the range means (`RangeFacts`). One quiet line
each, without colour; a line that has too little data is left out. The day details hold here what explains a number of Trends.

| Line | Metrics | Rule |
|---|---|---|
| "last 7 days 8,622, before 13,064" with "−34%" | all with a history but VO2max, fitness age and weight | the last 7 or 30 full days (nights for sleep, HRV and the overnight charge, the last one included) against as many before them; at least half of both must have a value; intensity minutes as sums, all others as averages. Below the threshold (`health.md` §2) the two values stand without a difference |
| "Average score 78" with "+6" | Sleep | the same nights; the difference from 5 points on |
| "Last 7 nights: 3 under 7 hours" | Sleep | `health.md` §4, rule R4, for the seven nights up to the shown day; the sentence of Today |
| "Balanced on 24 of 30 days" | HRV | `health.md` §2, HRV status share |
| "Usually 23:20–07:05 · varies by about 40 min" | Sleep | `health.md` §2, sleep timing |
| The hot-season note | Resting HR, sleep | `health.md` §2, hot-season note |

The change on 30D needs 60 days, one or two 28-day blocks more than the chart. They are read once the chart is there, in a job
of their own (`MetricDetailMath.comparedWindow`): neither the chart, the hero nor the refresh indicator waits for them, and
they are quiet reads (a 429 or a running cooldown fails at once). Without them only the line about the change is missing.
Trends and Me read the same blocks, and settled ones are read once. 7D needs no more than the 28-day usual.
While the shown days are loading or failed no line shows: unknown is not empty. On 90D and 1Y the chart itself is the trend.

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
  `Dec 2025 – Dec 2026`; `weekly · …` for sampled metrics; when both do not fit on one line, as in German or French
  at 200 % font, the range moves under the title, and neither breaks inside a word) → button group → chart (with its reference labels) → stats tiles
  → metric-specific notes (e.g. the VO2max legend). Padding 16, 12 dp between the blocks.
- **Buttons:** M3E connected `ToggleButton`s (`ButtonGroupDefaults.connected*ButtonShapes()`), equal weight, full card
  width, 40 dp high with 48 dp touch targets, a check icon on the selected one, and a `SegmentTick` haptic on change.
  Only the ranges valid for the metric are shown (VO2max and fitness age: 30D/90D/1Y/All, `ux-fitness-metrics.md`).
- **Stats tiles move into the card** (`surfaceContainer` on the neutral card) because they are per range.
  Three share the row; where a third is too narrow for a value with its unit or for a word of a label (200 % font on a
  small phone), they stand below each other at the full width. All three values have one size, the largest at which every one
  fits: a long number never makes one of them smaller than its neighbours.
- **While a range loads:** the card keeps its size; the chart area shows the skeleton, and the date label already shows the
  new range. Empty: grid lines, date labels and the "No ‹HRV› readings in these ‹30› days" chip in the chart area,
  buttons still active (§ States).
- **Day card** keeps no range control. Its header says `Day · Wed, 3 Dec`.
- **TalkBack:** the header is a heading ("History, 4 November to 3 December"); buttons "Last 30 days, selected"; after a
  change, the chart summary is announced (polite live region). The summary counts the values, not the days: "Heart rate, 2
  points" for a month with two readings (`historySummary`).

## Per metric

| Metric | Day chart | History | Band / reference line |
|---|---|---|---|
| Heart rate | line, 720 pts, area fill | resting HR line | usual band: 28-day mean ± 3 bpm |
| Resting HR | (same screen as Heart rate) | line | usual band: 28-day mean ± 3 bpm |
| HRV | line of ~77 overnight readings | nightly line + `weeklyAvg` dashed | usual band: Garmin's balanced range |
| Body Battery | stepped line through ~6 points, **with 4 dp points**; event list below ("Sleep +42") | **Daily range · Overnight charge** switch: low–high range bars, or the overnight charge per wake-up day as bars ([Body Battery](#body-battery)) | — |
| Stress | stacked bar: rest/low/medium/high durations | daily avg bars | — |
| SpO2 | 24 hourly bars | avg line, lowest dotted | — (never red) |
| Sleep | stage bar (primary tones, awake `tertiary`) + bedtime–wake; below it the Garmin Sleep Coach card (`ux-sleep-coach.md`) | 7D/30D: duration bars; 90D/1Y: a line (1Y: weekly means) over the usual band; score line below ([Sleep chart](#sleep-chart)) | dashed "7 h" on every range; dotted "Garmin sleep need" (Garmin's `sleepNeed` of the selected night) on 7D/30D; usual band on 90D/1Y; no label on the chart, a legend under it |
| Steps | — | bars | dashed goal up to 90D: Garmin's goal of the day, else the last one before it; none without a goal |
| Intensity min | — | bars in two parts (1Y: weekly sums) | "150 / week" in 1Y |
| Calories | — | bars in two parts, or the active calories alone (1Y: weekly means) | — |
| Distance | — | bars | — |
| Weight | — | weigh-in dots + solid 14-day average line | — |

Units per health.md §2; colors `primary` only, but for the metrics in [two parts](#two-parts). Fetch newest chunks first within endpoint limits (28 d / 31 d / 1 y) and draw them as they arrive.

## Interaction

- **Scrubbing:** tap or drag shows a 1 dp guide, an `inverseSurface` tooltip ("Tue 2 Dec · 54 bpm", or a clock time on Day charts) and a haptic tick on each step.
- **Changing the date:** the History tooltip has a "Show day" `TextButton` (≥ 48 dp) that changes the selected date, the hero and the Day chart.
- **Swiping between days** (#142): every metric detail pages through its days like Today, in the shared period pager
  (`SaltboardPeriodPager`, `android/docs/design.md` §2.4): older days on the left (mirrored in RTL), the same settle
  spring, edge stretch at today and at the oldest day (3 years back), haptics (`android/docs/design.md` §8) and
  "Remove animations". The swipe moves the page under the top bar, whose second line names the new day, and
  TalkBack announces it (metric and day are one polite live region). The arrows, the picker
  and "Show day" spring the pager to their day. A day opens at the reader's place (`PagedScrollMemory`).
- **Gestures on one page:** a horizontal drag that starts on a chart scrubs the chart and never changes the day (the
  chart consumes its own drag, as on Trends); a drag anywhere else, the range buttons and the Weight metric
  switch included, changes the day once it passes the touch slop, and a tap on a button still selects it. These rows are
  connected button groups that fit the card and do not scroll; a group whose labels do not fit whole (German, French,
  200 % font; `android/docs/design.md` §4.1) scrolls instead and, like a chip row that scrolls, keeps its own drag and
  edge stretch (`EdgeSpring`) and never pages. TalkBack users change the day with ‹ ›.
- **The History card on another day:** the range (7D/30D/90D/1Y/All), the VO2max sport and the Weight metric switch stay
  as chosen; the window slides with the day and still ends on it. The chunks already loaded are reused, so a day next to
  the shown one is drawn from memory.
- **Loading while swiping** (`android/docs/architecture.md` §10): the neighbouring day is drawn during the swipe from
  memory and the cache: the hero and the History card from the loaded history, the Day card from the cache (its own
  placeholder, never a page skeleton, when it is not cached). A day goes to Garmin only after it has stayed for
  300 ms, so days swiped past cost nothing; settled days are never fetched again, and stale cached data refreshes
  behind the wavy bar. Prefetch loads the one request of the two neighbouring days that the history does not cover:
  the Day card's (heart rate, HRV, Body Battery, stress, sleep) or the fitness age of the day.

## States

### Sleep chart

One clear reading per range (#135). **7D and 30D** read night by night: a bar per night on a 0–12 h axis, the dashed
**7 h** line (the adult guideline, `health.md` §2) and the dotted **Garmin sleep need** of the selected night. **90D
and 1Y** read the trend: the nights (1Y: weekly means) as an `onSurfaceVariant` line over the usual band (28-day
average ± 20 min, the baseline band of every banded chart, `android/docs/design.md` §5) with the `primary` dot on the
latest point, on an axis fitted to the nights (three whole-hour gridlines), so the ± 20 min band is a visible strip
instead of a sliver behind bars; the dashed 7 h line stays. The sleep need is not drawn there: one night's need across
90 nights or a year would read as a constant target. No label sits on the chart: a **legend** under it names each
mark with a swatch drawn like it (dashed, dotted, band), so labels never cover a bar, and the marks differ by shape,
not colour alone. TalkBack reads the chart's summary, the usual range when the band shows, and "Dashed line at 7 h.
Dotted line: Garmin sleep need, 7h 15m." when the need line shows.

### Two parts

The calories and the intensity minutes of a day are the sum of two parts, and one chart shows both (#505, #506): active and
resting calories, moderate and vigorous minutes. The rules are in `TwoParts.kt`, the words and the legend in
`TwoPartsText.kt`. The daily summaries hold both parts for every range, so they cost no request.

- **At the top** the total of the day and under it its parts: "211 active · 1,126 resting", "20 moderate · 4 vigorous ×2".
- **Bars**: the first part (active, moderate) stands on the baseline, the other on top of it, the vigorous minutes with the
  height they count for. The top of a bar is exactly its total. The drawing is in `android/docs/design.md` §5.
- **Legend** under the chart, with the numbers of the range and a word that says what they are: the calories as a "Daily
  average" ("Active 430 kcal", "Resting 1,690 kcal"), the minutes "In total" ("Moderate 200 min", "Vigorous 4 min ×2"). The
  vigorous minutes are those that passed, "Vigorous 0 min" without any; "Vigorous minutes count double" stands once under
  them.
- **What is not known is never 0.** A total without its parts is one plain grey bar, "Total only" in the legend, and its day
  has no second line at the top. Moderate minutes without an answer about the vigorous ones are such a total. Active calories
  without a total have no bar, and the page says why instead of 0 kcal. A part that is 0 is left out of the bar.
- **1Y** shows weeks. A week has parts only when every day that counts in it has both.
- **The same numbers everywhere**: `DayCalories` rounds for Today and for this page, and the resting part is the rounded total
  less the rounded active one, so the parts add up to what is shown.
- **TalkBack** reads the total and both parts, at the top, in each bar and in the legend: "Tuesday 2 December, 2,120
  kilocalories: 430 active, 1,690 resting", "208 intensity minutes: 200 moderate, 4 vigorous, counted double".

**Calories: All · Active.** The choice stands above the number at the top, because it changes that number too, and with it the
usual, the lowest, average and highest value, the facts of the range and the chart. Neither is better: more or less has no colour.

- All is the default, from Today and from the list of all metrics. The tile of Trends shows the active calories, so it opens
  Active. The choice holds on every day while the page is open and is not stored.
- The day that is still running says "today so far" in All. Its resting part grows until midnight, so it is in no
  minimum, average or maximum, in no week of 1Y that has another day, and is not compared with the usual. In Active it counts.

The intensity minutes have no such choice. Their weekly goal is not at the top, where it would be read as the goal of a day.

### Body Battery

**The hero of a running day** is the level Today shows, large, with "now" or its time (`ux-home.md` §5.3): a tap on "55 now"
opens 55. Under it stands the day so far, "high 88 · low 31". There is no comparison, because the usual is a mean of daily
highs and says nothing about the level of a moment. Level, time, high and low come from the day's summary that Today has
left in the cache; without it from the history, which gives no time. Only a pull asks Garmin for that summary, one request, so
the number does not stay behind the charts that the pull renews. **On a day that is
over** the highest value is large, with the same line under it and the comparison with the usual high. TalkBack reads
"Body Battery, 55, now, highest 88, lowest 31".

The History card has a connected button group **Daily range · Overnight charge** (#48) under the range selector,
not persisted (it opens on Daily range and keeps the choice while the screen is open, on every day of the pager).
**Daily range** is the day's high and low as range bars; **Overnight charge** is the charge of the night that ends on
the day (the wake-up day) as bars, with its own Min / Avg / Max. The charge is the impact of the day's `SLEEP` events
in the daily summaries the card already loads (`dailysummaries`, `bodyBattery.activityEvents`), so the switch costs no
request; naps (`NAP`) and the day's other charging are left out, and a night without a sleep event is a gap, not 0.
The switch shows only when a loaded day has a charge. The Personal API gives the Body Battery level at wake-up only in
the one-day summary (`usersummary/daily`, one request per day), so the detail and Trends show the overnight charge,
not the wake-up level. No judgement: no "recovered", "fatigue" or colour beyond the series colour; the info text says
it is Garmin's estimate, not a medical measurement.

Missing days are gaps, excluded from min/avg/max. No intraday data: no Day chart.

**Failures** are said once, with one "Retry" (`ux-empty-states.md` §1.1):

| What failed | What the page shows |
|---|---|
| The first load of the Day card | "Couldn't load ‹Sleep›" with "Retry" in its place. When days of the history are missing too, this card speaks for both and its Retry asks for both |
| Days of the history that were never read | "Some days couldn't load" with "Retry" (fitness age: "Some weeks couldn't load") |
| A pull, with everything still on the page | the snackbar with "Retry"; the Day card, the Sleep Coach and the history stay |
| An automatic refresh | nothing; what is shown stays, and the next return to the page asks again |

A return to the page also asks again, quietly, for whatever failed.

Empty range: grid lines and date labels stay, with a centred "No ‹HRV› readings in these ‹30› days" chip and `—` stats (`ux-empty-states.md` §6). Offline: cache, and "Offline · showing saved data" in the attribution line.

## Weight

Garmin Index scales report body fat %, body water %, skeletal muscle mass, bone mass and BMI from foot-to-foot
bioimpedance (BIA); manual entries usually have weight only. A single BIA reading can be off by several percentage
points and moves with hydration, but **change** over weeks, averaged over several weigh-ins under the same conditions,
tracks well. So Saltboard shows body composition only as a gated trend, told in **kilograms of fat mass and muscle**
(body fat % alone falls when muscle rises at the same fat), with neutral words and no colour. Why the gates are what
they are: `docs/adr/0004-body-composition-trend-gates.md`.

**Readings**: per day, the last weigh-in with a weight; its body fat % (2–75, else dropped), muscle mass (kg,
> 0 and < weight, else dropped) and body water % (20–85, else dropped). Fat mass = weight × body fat % / 100 of the
same weigh-in.

| Part | Rule |
|---|---|
| Hero | latest weigh-in of any age on or before the selected day (kg/lb), picked by `LatestWeighIn` from the loaded chunks' weigh-ins and the weigh-in Garmin names before each chunk (`weightHistory`) and, when they hold none on or before that day, the backwards search (`WeighInSearch`, below); + its change against the weigh-in before it, from 0.1 kg on ("−0.4 kg · Lower than on 2 Dec"), never coloured; + **"Last weigh-in ‹date›"** (`Format.shortDate`: year when not this year), never implying it is the selected day's; small line "Body fat 25.1 % · Muscle 41.6 kg · Body water 55.2 %" of that weigh-in when present. **Out of date** (more than 30 days before the selected day, `WeighInAge`): muted value and the decorative history icon before the date line; the "Add a weigh-in in Garmin Connect" hint under the hero only when the selected day is today. TalkBack reads the value with its unit word and the date. |
| Backwards search | only when the loaded chunks and the weigh-in Garmin names before them hold no weigh-in on or before the selected day, in its own job (the chart, the range's numbers and the refresh indicator never wait for it). `WeighInSearch` reads epoch-aligned blocks of 364 days (13 × 28, inside Garmin's 365-day limit) up to the day before the 28-day bucket that holds the selected day (`WeighInSearch.endBefore`), one request each (`weighInBlock`), **newest first, until they cover 5 full years back from the selected day** (`WeighInSearch.LOOK_BACK_YEARS`, **at most 6**), and stops at the first block with a weigh-in. A block request is always the whole aligned block, cut only at the day before today's 28-day bucket (`WeighInSearch.settledEnd`), never at the search's end, so every search of a day, here or on Me's weight row (`ux-me.md` §2), asks for the same keys and one fills the cache for the other. Every block is cached for good once its last day has settled, never asked again, also not on a pull-to-refresh (on the first day of a 28-day bucket the newest block ends yesterday, so it is read once more after yesterday settles); the newest block's cut moves once per 28 days and its earlier cuts are pruned (`WeighInSearch.leftoverKeys`). A search with the same end and the same look-back start that answered is not run again while the screen is open; an earlier day with the same end looks further back and searches again. The blocks are quiet reads (`GarminRepository.quietly`, `android/docs/architecture.md` §10.2): a 429, or a running cooldown, fails the search at once, without a retry or a sync-status message. No other request than the existing `weight/range` calls |
| Hero while loading | while the history or the search runs and no weigh-in is known: `—` and, in place of the date line, a `labelLarge` skeleton pill (`SkeletonLine`), as tall as the date line, the "No weigh-ins" line or the "Couldn't load weigh-ins" line it turns into, so the hero does not grow |
| No weigh-in found | the search found none in its look-back, on today: hero `—` and "No weigh-ins in the last 5 years" (`weight_none_years`, a plural of `WeighInSearch.LOOK_BACK_YEARS`; the look-back is bounded, so never "no weigh-ins at all") plus the "Add a weigh-in in Garmin Connect" hint under the hero. On a past day the hero keeps the usual reason under `—` (`ux-empty-states.md` §6), since "the last 5 years" would not count from that day |
| Failed | the search failed and nothing for the hero is cached: hero `—` (`onSurfaceVariant`, no unit) and "Couldn't load weigh-ins" (`weight_load_failed`) in place of the date line, and Retry at the end of the hero row (a text button no taller than the hero, so the hero keeps its height), which runs only the search again (the chart and the rest of the screen stay); no hint. **Never** "No weigh-ins in the last 5 years": the account may have weigh-ins. A failed history chunk keeps the screen's "Some days couldn't load" row with its own Retry |
| TalkBack | the hero is one merged node: "Weight, 80.4 kilograms, Last weigh-in 14 January, … Muscle 41.6 kilograms …"; "Weight, No weigh-ins in the last 5 years"; "Weight, Couldn't load weigh-ins" (Retry is its own button). Icons are decorative |
| Show weight | off: no Weight detail entry point, so nothing of it is shown or requested |
| Metric switch | M3E connected button group **Weight · Body fat · Muscle · Body water** under the range selector; a choice shows only when the loaded history has a value of it, and the switch only with two or more; a long label wraps to two lines between words, and when a label does not fit whole the switch scrolls (`android/docs/design.md` §4.1); not persisted (opens on Weight). |
| Chart | one metric at a time (no dual y-axis), day axis for every range (7D/30D/90D/1Y): dots = daily weigh-ins (series colour), a **solid** `onSurfaceVariant` line = 14-day average where ≥ 3 weigh-ins with the value fall in those 14 days. The line joins two neighbouring averages in the range that are at most 14 days apart (`BodyCompositionMath.trendLine`, which the chart, the legend and TalkBack follow); an average alone gets no mark, because a dot would look like a weigh-in and a dash like a flat trend. Solid, because a dashed line through a dense cluster of weigh-ins (a few weeks on 1Y) breaks into scattered strokes (#136). Legend under the chart: a dot swatch "Weigh-ins" and, with a line, a line swatch "14-day average"; without one the text "Too few readings close together in this range for a 14-day average line.", the same for all four values and never a request to weigh in. The text shows once every day that the averages count was read (`isAverageRead`: the blocks of the page and the days before them, below), and a pull keeps it; until then, and while days failed, it is neither shown nor read, but keeps its room. TalkBack reads the chart's summary and, with a line, "Latest 14-day average: 80.4 kilograms.", the end of the line. x through `PlotSpan` (RTL mirrors). |
| Days before the range | the first averages count weigh-ins of up to 13 days before the range. When those lie in the block of 365 days before the range's blocks and it is not read, `AverageDaysLoader` reads only the days that the average of the range's first weigh-in misses, after the chart is there: at most 1 more request, cached for good (`android/docs/architecture.md` §10.2 rule 2). With fewer than two weigh-ins in the range no line is possible, so nothing is read and the text shows at once. They count for the line alone: never for the dots, Min / Avg / Max, the count, the composition change or the hero. Cached days are drawn together with the block; otherwise the line can change once when they arrive, because the card never waits for them. A 429 or another failure leaves the line without them and says nothing; the next load tries again |
| Min / Avg / Max | of the selected metric's weigh-ins in the range (%, kg/lb), and under them how many they count ("5 weigh-ins"), not while days are loading or failed. |
| Empty metric | "No body fat readings in these 30 days" / "Nothing in the last year" + "Body fat, muscle and body water come from a Garmin Index scale. Manual entries have weight only." |
| Composition change card | ranges 30D, 90D, 1Y: mean of the **first 3** vs the **last 3** weigh-ins with body fat in the range, groups' mean dates **≥ 28 days** apart (else "Needs 6 weigh-ins with body fat, 4 weeks apart"). Rows: Fat mass, Muscle (only when all 6 have muscle), Weight — arrow + signed amount + "lower / higher / about the same" (band **±0.5 kg**), and "‹date› – ‹date›". When weight is about the same, fat mass lower and muscle higher: one more line "Weight about the same, with less fat mass and more muscle". No colour. |
| About | weight text + "Body fat, muscle and body water are estimates from your scale's bioimpedance. A single reading can be off by a few percent and moves with hydration, meals and exercise. The trend over weeks, weighed under the same conditions (for example in the morning before eating), is more reliable." |

**The latest weigh-in of any age** is shown here and on Me's weight row (`ux-me.md` §2), each with the same backwards search
(`QuietWeighInSearch` on Me: the same blocks and cache keys, so one fills the cache for the other) and the same "Last
weigh-in ‹date›" line and out-of-date rule. Trends shows only a weigh-in of its own period and never searches.
Shared images show only the weigh-ins of the shared day or period, never the latest of any age (an image of a week
must not carry a weigh-in from months before).

**Body water** is shown like body fat: a percentage of the weigh-in's weight, neutral (no colour, no target, no
healthy range), as a chart choice and in the hero's composition line; it has no row in the composition change card.

**Not shown**: bone mass and BMI charts; reference ranges; goals; colour; notifications. Rules also in
`health.md` §2.2.

### Sources

- Tinsley et al., Br J Nutr 2022: BIA tracks change much better than single readings,
  <https://pmc.ncbi.nlm.nih.gov/articles/PMC10404482>.
- Eur J Clin Nutr 2012: individual fat-free-mass changes under 5 kg need caution,
  <https://www.nature.com/articles/ejcn2012163>.
- Houston Methodist 2022: hydration is the main confounder; weigh under the same conditions,
  <https://www.houstonmethodist.org/blog/articles/2022/apr/are-body-composition-scales-accurate/>.
- Garmin Index S2 manual: fields, measuring conditions, last reading of the day,
  <https://www8.garmin.com/manuals/webhelp/GUID-0BADEBCF-960D-4961-856C-86B9204BC169/EN-US/GUID-CB348359-1E39-491B-86B5-79CB12FB6A8C.html>.
- Cleveland Clinic: recomposition shows over weeks to months, <https://health.clevelandclinic.org/body-recomposition>.

## Entry points (the date is kept)

- **Today:** each card, tile and row (steps, Body Battery, intensity, calories, sleep, RHR, HRV, stress, heart rate, SpO2, a new VO2max estimate) opens its metric at **30D**. Distance opens from Week and Month.
- **Me:** VO2max opens over **all years** (90D while the card has no chart), the tiles at the metric's default range, the weight at **30D**. **All metrics** opens every metric at its default range.
- **Week:** each card and totals cell opens at **7D**, ending on the week's last day (or today).
- **Month:** each card and totals cell opens at **30D**, ending on the month's last day (or today).

## Tappable affordance

- **Cards:** the whole `Card(onClick)` is clickable, with ripple in the card shape. The title row ends with a 20 dp `chevron_right` in `onSurfaceVariant`.
- **Tiles:** each is its own clickable (≥ 48 dp, `shapes.small` ripple), with a 16 dp chevron after its label.
- **Info:** ⓘ stays a separate 48 dp `IconButton` that opens the explanation sheet.

## TalkBack

- **Cards:** one merged node with `onClickLabel` "View trend", e.g. "Resting heart rate, 52 beats per minute, 3 below usual. Double-tap to view trend".
- **Range buttons:** "Last 30 days, selected".
- **Charts:** a summary per health.md §6, plus `customActions` "Previous point" and "Next point".
- **Hero:** one text with everything it shows, units in words ("Resting heart rate, 58 beats per minute, 8, higher than
  your usual (50)"), and `liveRegion = Polite`, so date changes are announced.
