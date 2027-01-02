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
│  · ·· ────  ·──··──  ··─────  ·····────  │
│  2022    2023    2024    2025    2026    │
│ Dots are estimates, lines the typical …  │
│ Typical value per year                   │
│ 2022 44.3  2023 45.1  2024 46.4  …       │
│ Show earlier                             │
╰──────────────────────────────────────────╯
╭ Fitness age ──────╮╭ Resting HR ─────────╮
│ 35.4 years        ││ 52 bpm              │
│ ──○──●─────•──    ││ average of 28 days  │
│ Actual age 41     ││ ∿∿∿∿∿∿∿∿            │
│ Achievable 32.0   ││ 53           51     │
╰───────────────────╯╰─────────────────────╯
╭ Your watch is still getting to know you ─╮  first weeks only
╭ Over the last months ────────────────────╮
│ ↗ Improving                              │
│ ◠ VO2max                          +1.2 › │
│   last 90 days 47.4, before 46.2         │
│ ↑ Higher than usual                      │
│ ✿ Steps                           +14% › │
│   last 28 days 10,180, before 8,950      │
│ ↓ Lower than usual                       │
│ ● Sleep                           −22m › │
│   last 28 nights 6h 48m, before 7h 10m   │
│ − Steady                                 │
│ ♥ Resting HR                           › │
│   last 28 days 53, before 55             │
│ ──────────────────────────────────────── │
│ ♥ HRV                                  › │
│   Balanced on 23 of 28 days              │
╰──────────────────────────────────────────╯
╭ Below the reference ─────────────────────╮  only when something is
│ ● Sleep, last 28 nights         6h 48m › │
│   Reference for adults: 7 hours or more  │
╰──────────────────────────────────────────╯
╭ ✿ You among your own months ─────────────╮  amber
│ November: more steps than in 26 of the   │
│ 35 months before                         │
│              November: 9,803             │
│        ● ●●● ●●    │                     │
│   ●  ●●●●●●●●●●●●● ✿ ○○ ○○ ○   ○         │
│ 7,000         steps a day         12,000 │
│ [Steps | Floors | Running | Intensity]   │
╰──────────────────────────────────────────╯
╭ Weight                        78.3 kg  › ╮  quiet row
╭ All metrics                            › ╮  quiet row
╭ Not recently ────────────────────────────╮  outlined like a quiet row
│ 🚲 Bike                                › │
│   Last: August 2025                      │
╰──────────────────────────────────────────╯
  Disclaimer
```

The order is fixed: VO2max or steps (§3), two tiles (§4), what the watch still has to learn (§7), the last weeks against
the time before and what lies below a reference (§5), the own months (§6), weight, all metrics (§8), the sports of
earlier times (§8.1), the disclaimer. A card without data is left out; the rest moves up.

- **Top bar:** the person's glyph, or the own Garmin profile picture when its setting is on (`product.md` §3, "Settings"), "Me", the day the data starts, the label of a build that is not a stable release
  (`product.md` §1, "Channel label") and the settings. This is the only way to the settings and the only main screen
  with the label.
- **"Since May 2022"** is the earliest activity, VO2max estimate or day of the last weeks that is on the phone. It shows
  only when the activity list was read to its end (Activities does that) and, for a start within the last 28 days, when
  the 7 days before it were read and have no data. Otherwise the line is left out: the oldest day on the phone would pass
  for the first of all, and Garmin is not asked for it. The first VO2max estimate alone proves nothing, as there can be
  days without any before it. A start at most 90 days ago names its day ("Since December 8").
- **Weight:** the latest weigh-in of any age up to 5 years, always with "Last weigh-in 30 Nov", muted with the history
  icon when it is more than 30 days old (`WeighInAge`), and its body fat. It is a fact without a comparison. With "Show
  weight" off there is no row and no request.
- **Tablet:** the same single column as on a phone (`android/docs/design.md` §4).

Colour budget: green for the VO2max card and the fitness age, purple for the sleep where it stands in, amber for the own
months; everything else is neutral. The resting heart rate is a neutral card with a red badge. The own months stay amber
whichever metric is chosen, also for the intensity minutes, whose topic is fitness: the card is about moving, a card that
changed its colour with the switch would look like another one, and so a window never holds more than three colours.

## 3. The strong card

**VO2max** (`Vo2Card`), of one sport, which the title names: "VO2max, running" or "VO2max, cycling". Running and cycling
are never mixed; which one shows follows the detail's rule (`Vo2Trend.shownSport`): running where both have an estimate
in the last 12 months.

- **The number** is Garmin's whole number. Changes and typical values have one decimal.
- **The day** of the estimate: "fitness estimate, Dec 21". More than 60 days old, it reads "No new estimate since Sep 28"
  and the number is muted.
- **Two changes**, by the rules of `health.md` §2.3: the last 90 days against the 90 before, and the first year against
  the last, of those with estimates in at least three different months. Each is left out with too few estimates; the
  first also while the estimate is old. An arrow, a number and
  words in the card's own text colour: no green for up, no red for down.
- **The chart**: one dot per estimate and the typical value of each year as a line from its first to its last estimate,
  as in the detail. The values stand under it as a
  list of years, the same as in the detail (`Vo2YearList`), never on the dots. It starts at the
  first estimate that is on the phone and needs more than 90 days of estimates. It is about half as high as in the detail, so the
  two tiles under the card are whole on the first screen of a usual phone, and its dots have the quieter text colour of the
  card, the lines the text colour: the typical value counts more than a single estimate. Up to 13 months the axis names
  months, above that years. Its axis spans at least 4 ml/kg/min (`health.md` §2.3). It is a picture: values are read off in the detail.
- **"Show earlier"** opens the detail, whose button of the same name loads a year at a time
  (`ux-fitness-metrics.md` §3). It is there while there can be earlier estimates: not once the search has reached the
  first one or its end in 2012. What the detail has loaded shows here afterwards.
- A tap opens the detail over all years, or over 90 days where the card has no chart.

**Steps** (`StepsHeroCard`) lead while there is no VO2max estimate in the last 12 months: a new account, or a watch that
does not estimate it. The average of the last 14 full days with a bar for each; today is not over and does not count.

## 4. The tiles

| Tile | Value | Under it |
|---|---|---|
| Fitness age | Garmin's fitness age with one decimal, `35.4 years` | the achievable (ring), own (large dot) and actual age (dark dot) on one scale, and both others in words, the achievable one with a decimal, the actual one in whole years; "Updated 30 Nov" and muted when it is of one of the 7 days before |
| Resting HR | the mean of the last 28 full days | "average of 28 days", the course of these days, its first and last value with their days |
| Sleep | the mean of the last 28 nights | "average of 28 nights" and a bar for each |

The sleep takes the place of a fitness age that Garmin does not give, and stands beside the resting heart rate while the
steps lead. The two tiles share a row under the rules of every pair (`android/docs/design.md` §4.1).

## 5. The last weeks against the time before

Two neutral cards of facts. The rules, windows and thresholds: `health.md` §2.4.

**"Over the last months"** (`MeChangesCard`) has a row per metric, in groups; a group without rows is not there:

| Group | What is in it |
|---|---|
| Improving | only VO2max up, fitness age down, and intensity minutes up from under the WHO's 150 a week |
| Higher than usual, Lower than usual | every other change, without a verdict: sleep, resting heart rate and steps are never "improving", because what is better depends on the person |
| Steady | a change below the metric's threshold; it names no difference |

- **A row** says its window and both values, "last 28 days 10,180, before 8,950", and the difference at its end: a
  percentage for steps and intensity minutes, else in the unit. A tap opens the detail over 30 days, or 90 days for VO2max
  and fitness age.
- **VO2max** is the change of the strong card, from the same function (`Vo2Trend.recentChange`): the two never disagree.
  The resting heart rate is the number of its tile.
- **HRV** stands alone at the end: "Balanced on 23 of 28 days", Garmin's word. It has no direction, and few balanced days
  would be no "steady", so it is in no group.
- **A row is absent** with too few days on either side, and so is the card without a row. When a request fails, the rows of
  the others stay, with "Some data couldn't be loaded. Pull down to try again."
- **Weight** is never here, whatever "Show weight" says.
- No red, no green, no praise and no advice; the glyph has its topic's colour, the text is that of a neutral card.

**"Below the reference"** (`BelowReferenceCard`): at most two rows, "Intensity minutes a week, last 4 weeks" under 150 minutes
(WHO) and "Sleep, last 28 nights" under 7 hours (AASM and SRS), each with its value, the reference "for adults" and its
source. The card is not there when neither is below, with too few days, for a person whose actual age Garmin gives as
under 18, or when the request that tells the age failed. Intensity minutes under "Improving" are not repeated here. It never
says what to do.

## 6. You among your own months

`OwnMonthsCard`, from 12 valid months on: one dot per completed month, at most 36, the last one marked and named in a
sentence. What a valid month is and how months are compared: `health.md` §2.4.

- **The switch** has steps a day, floors a day, running distance a month and intensity minutes a week. A choice is there
  only when its data is: no floors without a barometer, no running without a run or while the list of activities on the
  phone does not reach past the last month (Activities reads it). The choice lasts while the screen does; it is no setting.
- **The sentence** is one whole string per case and metric, in every language: above all months before, below all, above
  26 of 35, below 9 of 35 when it is above none, the same as all. Months that show the same number are equal.
- **The dots** lie by value on an axis with clean ends and its unit, equal ones on each other. A dot is at most 13 dp and gets
  smaller before two would touch, also at 320 dp (`dotGrid`). The marked month has a shape of its own and a label; lower
  months are filled dots, the others rings, so nothing depends on colour.
- **A dot's month:** a tap or a drag anywhere in the plot takes the nearest dot, the arrow keys go a month back or on, and
  the label names the month and its value. The card itself opens nothing: floors have no detail, and a tap belongs to the
  dots.
- **One height** for every choice: each changing text keeps the room of the longest one. Where the four choices do not fit
  in one row with whole labels, they stand two in a row, or one with large text; they never scroll out of sight.

## 7. "Your watch is still getting to know you"

In the first weeks a card says what is missing and why, so an empty place does not look like a fault:

| Row | There while | Text |
|---|---|---|
| Higher or lower than your usual | fewer than 14 of the last 28 full days have a resting heart rate (`health.md` §1, baseline validity) | "Learning your usual, 9 of 14 days" and a bar |
| HRV status | no night of the last 28 days has a status from Garmin | "Nights with HRV so far: 9 of 21" and a bar |
| VO2max | no estimate yet | "After outdoor runs or walks with heart rate, if your watch supports it" |
| Fitness age | none in the last 8 days | "Once Garmin sends one, if your watch supports it" |

- Every row comes from data that is there. A request that is running or failed says nothing, so it has no row.
- **The card goes** once the usual and the HRV status are there, whatever else is missing: a watch without VO2max
  must not keep it for ever. The API does not say what a watch can do, so these two rows name the condition. A
  watch without an HRV value in 3 nights gets no row for it. The 21 nights are the three weeks Garmin names
  (`health.md` §2.5); the row goes with the first status, however many nights there are.
- It never promises a date. The bars are neutral: they are no goal.

## 8. All metrics

A pushed screen with every metric that has a detail (`DetailMetric`), grouped by topic: activity, fitness, heart, sleep,
energy, body. Each row has its badge, its name and, where the phone has one, the latest value with its day ("Yesterday",
"Dec 20", with the year when it is not this one). It is the day's value: for today the number that Today shows (Body
Battery now, not the day's highest), and for an earlier day that of its last summary, except the intensity minutes, which Today adds up over the week. The calories are
the day's total. A tap opens the detail of today at its default range.

The list **asks Garmin for nothing**: it reads the cache, also when it is old, and each detail loads its own data. After
midnight it shows the values of the day before, or of the newest of the last 7 days that is there, under their day. A
metric without a value on the phone has only its name. With "Show weight" off the weight is not listed.

### 8.1 Not recently

The sports without an activity in the last 90 days, each with the month of its last one, the latest first. A tap opens
the activity list with that sport alone. The words are neutral, and nobody is told off: a person whose every activity is
older has no such row (`ux-activities.md` §3).

It asks Garmin for nothing and says only what is true: the activity index must have been read to its end
(Activities does that) in the last 14 days, and the lists of the days since then must be on the phone, as the sport could
be back in one of them. An index of today is enough, and a list of today on the phone is looked at as well. Otherwise the row is not there. "Other" holds what has no group of its own, so it is not named.

## 9. Loading, empty and error states

`ux-empty-states.md` §1 and §2 apply. Every card loads, fails and hides on its own; a pull reads yesterday and today again,
never the years.

| State | What shows |
|---|---|
| First opening, nothing cached | The skeletons of the VO2max card and two tiles in their size; the learning card appears once it is known |
| Opened again | Everything from the cache at once, then what is stale behind it |
| The first opening of a day | The numbers of the last day that was read, at most 7 days back, at once and with their age ("as of Dec 24, 22:40"); each card changes when its own request has answered |
| The same without a connection | The same numbers, with "Offline · saved Dec 24, 22:40": a notice, no error page. Nothing calls them "now" or "today", and the fitness age names its day |
| Scrolled down for the first time | The skeletons of "Over the last months" and of the own months, until their past is read; on Wi-Fi it is mostly there already |
| A request failed | Its card with Retry; a value that was there stays |
| Nothing could be loaded | One hint card with the reason and Retry, and "All metrics" |
| The first weeks | No card of §5 and §6 and no skeleton of them: there is nothing to compare yet |
| Garmin answers 429 for the months | Their card with Retry; the rest of the page stays |
| A new account without data | Only the learning card and "All metrics" |

What is asked for and when: `android/docs/architecture.md` §10.1.

## 10. Accessibility

- **TalkBack:** top bar → attribution → the cards in their order, each one stop in words: "VO2max, running, 48
  millilitres per kilogram per minute, fitness estimate, December 21, 1.2 higher compared with the 90 days before, …"
  with the
  typical value of each year; then "Show earlier". "Resting heart rate, 52 beats per minute, average of 28 days, from 53 on
  November 23 to 51 on December 20". The changes are a heading per group and a stop per row, "Steps, last 28 days 10,180,
  before 8,950, 14% higher". "Not recently" is a heading with a stop per sport, "Bike, Last: August 2025". The own months are one stop with the title and the sentence; its actions "Previous month" and
  "Next month" step through the months and read each with its value; then come the choices. Each row of the learning card is read once with its numbers.
- **Font scale:** nothing is cut at 320, 360 and 411 dp and at 100, 130 and 200 % in any language (`MeCardsFitTest`).
- Colour is never the only cue: names, arrows, badges and their shapes say the same.
