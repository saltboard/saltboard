# Me

The Me tab: how a person is doing over the years, and the way to everything else: every metric and the settings. The
values in the examples are made up. Colours, type and shapes: `android/docs/design.md` §2; the design review behind
this page: `design-review/2026-12-redesign.md`; the decision for the tab: `adr/0021-me-tab.md`.

## 1. What belongs here

Today is about a day and Trends about a week or a month. Me holds what changes over months and years. It states facts:
a number, a direction with an arrow, the person's own typical values. It never grades, never compares with other
people and never advises (`health.md` §1). It has no period to step through and no scene.

## 2. The page

```text
┌──────────────────────────────────────────┐
│ (☺) Me                          DEV   ⚙ │
│     Since May 2022                       │
└──────────────────────────────────────────┘
  ⌚ Data from Garmin · as of 06:40
╭ ◠ VO2max, running                      › ╮  green, the one strong card
│   fitness estimate, Dec 21               │
│ 48 ml/kg/min                             │
│ ↑ 1.2 vs the 90 days before              │
│   Typical value of the last 90 days …    │
│ ↑ 3.7 from 2022 to 2026 (typical …)      │
│  · ·· 44.3 ──  ·45.1·──  ··46.4 ──  48.0 │
│  2022    2023    2024    2025    2026    │
│ Dots are estimates, lines the typical …  │
│ Show earlier                             │
╰──────────────────────────────────────────╯
╭ Fitness age ──────╮╭ Resting HR ─────────╮
│ 35 years          ││ 52 bpm              │
│ ──○──●─────•──    ││ average of 28 days  │
│ Actual age 41     ││ ∿∿∿∿∿∿∿∿            │
│ Achievable 32     ││ 53           51     │
╰───────────────────╯╰─────────────────────╯
╭ Your watch is still getting to know you ─╮  first weeks only
╭ Weight                        78.3 kg  › ╮  quiet row
╭ All metrics                            › ╮  quiet row
  Disclaimer
```

The order is fixed: VO2max or steps (§3), two tiles (§4), what the watch still has to learn (§5), weight, all metrics
(§6), the disclaimer. A card without data is left out; the rest moves up.

- **Top bar:** the person's glyph, "Me", the day the data starts, the label of a build that is not a stable release
  (`product.md` §1, "Channel label") and the settings. This is the only way to the settings and the only main screen
  with the label.
- **"Since May 2022"** is the earliest activity, VO2max estimate or day of the last weeks that is on the phone. It shows
  only when the activity list was read to its end (Activities does that) and, for a start within the last 28 days, when
  the 7 days before it were read and have no data. Otherwise the line is left out: the oldest day on the phone would pass
  for the first of all, and Garmin is not asked for it. The first VO2max estimate alone proves nothing, as an older watch
  may not have made any. A start at most 90 days ago names its day ("Since December 8").
- **Weight:** the latest weigh-in of any age up to 5 years, always with "Last weigh-in 30 Nov", muted with the history
  icon when it is more than 30 days old (`WeighInAge`), and its body fat. It is a fact without a comparison. With "Show
  weight" off there is no row and no request.
- **Tablet:** the same single column as on a phone (`android/docs/design.md` §4).

Colour budget: green for the VO2max card and the fitness age, purple for the sleep where it stands in; everything else
is neutral. The resting heart rate is a neutral card with a red badge.

## 3. The strong card

**VO2max** (`Vo2Card`), of one sport, which the title names: "VO2max, running" or "VO2max, cycling". Running and cycling
are never mixed; which one shows follows the detail's rule (`Vo2Trend.shownSport`): running where both have an estimate
in the last 12 months.

- **The number** is Garmin's whole number, the same as on the watch. Changes and typical values have one decimal.
- **The day** of the estimate: "fitness estimate, Dec 21". More than 60 days old, it reads "No new estimate since Sep 28"
  and the number is muted.
- **Two changes**, by the rules of `health.md` §2.3: the last 90 days against the 90 before, and the first year against
  the last. Each is left out with too few estimates; the first also while the estimate is old. An arrow, a number and
  words in the card's own text colour: no green for up, no red for down.
- **The chart**: one dot per estimate and the typical value of each year as a line with its number. It starts at the
  first estimate that is on the phone and needs more than 90 days of estimates. Up to 13 months the axis names months, above
  that years. Its axis spans at least 4 ml/kg/min (`health.md` §2.3). It is a picture: values are read off in the detail.
- **"Show earlier"** opens the detail, whose button of the same name loads a year at a time
  (`ux-fitness-metrics.md` §3). It is there while there can be earlier estimates: not once the search has reached the
  first one or its end in 2012. What the detail has loaded shows here afterwards.
- A tap opens the detail over all years, or over 90 days where the card has no chart.

**Steps** (`StepsHeroCard`) lead while there is no VO2max estimate in the last 12 months: a new account, or a watch that
does not estimate it. The average of the last 14 full days with a bar for each; today is not over and does not count.

## 4. The tiles

| Tile | Value | Under it |
|---|---|---|
| Fitness age | Garmin's fitness age, `35 years` | the achievable (ring), own (large dot) and actual age (dark dot) on one scale, and both others in words; "Updated 30 Nov" and muted when it is of one of the 7 days before |
| Resting HR | the mean of the last 28 full days | "average of 28 days", the course of these days, its first and last value with their days |
| Sleep | the mean of the last 28 nights | "average of 28 nights" and a bar for each |

The sleep takes the place of a fitness age that Garmin does not give, and stands beside the resting heart rate while the
steps lead. The two tiles share a row under the rules of every pair (`android/docs/design.md` §4.1).

## 5. "Your watch is still getting to know you"

In the first weeks a card says what is missing and why, so an empty place does not look like a fault:

| Row | There while | Text |
|---|---|---|
| Higher or lower than your usual | fewer than 14 of the last 28 full days have a resting heart rate (`health.md` §1, baseline validity) | "Learning your usual, 9 of 14 days" and a bar |
| HRV status | no night of the last 28 days has a status from Garmin | "After about three weeks of nights, 9 of 21 so far" and a bar |
| VO2max | no estimate yet | "After a few outdoor runs or brisk walks with heart rate, if your watch supports it" |
| Fitness age | none in the last 8 days | "Once Garmin has enough of your weeks, if your watch supports it" |

- Every row comes from data that is there. A request that is running or failed says nothing, so it has no row.
- **The card goes** once the usual and the HRV status are there, whatever else is missing: a watch without VO2max
  must not keep it for ever. Garmin does not say what a watch can do, so these two rows name the condition. HRV is
  measured every night, so a watch without a value in 3 nights gets no row for it.
- It never promises a date. The bars are neutral: they are no goal.

## 6. All metrics

A pushed screen with every metric that has a detail (`DetailMetric`), grouped by topic: activity, fitness, heart, sleep,
energy, body. Each row has its badge, its name and, where the phone has one, the latest value with its day ("Yesterday",
"Dec 20", with the year when it is not this one). It is the day's value: for today the number that Today shows (Body
Battery now, not the day's highest), except the intensity minutes, which Today adds up over the week. A tap opens the
detail of today at its default range.

The list **asks Garmin for nothing**: it reads the cache, also when it is old, and each detail loads its own data. A
metric without a value on the phone has only its name. With "Show weight" off the weight is not listed.

## 7. Loading, empty and error states

`ux-empty-states.md` §1 and §2 apply. Every card loads, fails and hides on its own; a pull reads yesterday and today again,
never the years.

| State | What shows |
|---|---|
| First opening, nothing cached | The skeletons of the VO2max card and two tiles in their size; the learning card appears once it is known |
| Opened again | Everything from the cache at once, then what is stale behind it |
| A request failed | Its card with Retry; a value that was there stays |
| Nothing could be loaded | One hint card with the reason and Retry, and "All metrics" |
| A new account without data | Only the learning card and "All metrics" |

What is asked for and when: `android/docs/architecture.md` §10.1.

## 8. Accessibility

- **TalkBack:** top bar → attribution → the cards in their order, each one stop in words: "VO2max, running, 48
  millilitres per kilogram per minute, fitness estimate, December 21, 1.2 higher vs the 90 days before, …" with the
  typical value of each year; then "Show earlier". "Resting heart rate, 52 beats per minute, average of 28 days, from 53 on
  November 23 to 51 on December 20". Each row of the learning card is read once with its numbers.
- **Font scale:** nothing is cut at 320, 360 and 411 dp and at 100, 130 and 200 % in any language (`MeCardsFitTest`).
- Colour is never the only cue: names, arrows, badges and their shapes say the same.
