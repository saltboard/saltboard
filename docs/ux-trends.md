# Trends

The Trends tab: how one week or one month went. The values in the examples are made up. Colours, type and shapes:
`android/docs/design.md` §2; the thresholds and what counts as a completed day: `health.md` §2; the choice between
week and month, swipe and pickers: `ux-period-navigation.md`; empty, loading and failed cards: `ux-empty-states.md` §5.

## 1. The page

```text
  ⌚ Data from Garmin [device model] · as of 15:42
 [      Week      |     Month      ]
╭ 👣 Steps         1 of 2 full days at goal ╮  amber, the one strong card
│ 8,622 a day                               │
│ Mon – Tue: 34% less than the week before  │
│ Total 21,269, today included so far       │
│ - - - - - - - - - - - - - - - - - - - - - │  bars of a week, or the calendar of a month
│  ▇10,702  ▅6,541  ▢4,026                  │
│   M   T   W   T   F   S   S               │
│ - - Goal 8,000                            │
╰───────────────────────────────────────────╯
╭ On foot ─────────╮ ╭ Active kcal ────────╮  neutral
╰──────────────────╯ ╰─────────────────────╯
╭ Intensity ───────╮ ╭ Activity time ──────╮  neutral · water block
╰──────────────────╯ ╰─────────────────────╯
╭ Compared with the week before ───────────╮  neutral, at most three rows
╭ Sports ──────────────────────────────────╮  neutral
╭ Sleep ───────────────────────────────────╮  sleep block
╭ Resting HR ──────╮ ╭ HRV ────────────────╮  neutral
╭ Body Battery ────╮ ╭ Stress ─────────────╮  energy block · neutral
╭ Weight ──────────────────────────────────╮  a quiet row, only with a weigh-in of the period
```

- The order is the same for both lengths and for every period, so a swipe never moves a card.
- **Colour:** the amber steps, one water block (activity time), the sleep block and one energy block (Body Battery). All
  others are neutral with a topic badge, so no window shows more than three topic colours, also not at 840 dp.
- Every card and tile opens the detail of its metric over the shown length; the activity time opens all activities of the
  period and a sport those of its group (`ux-period-navigation.md` §6).
- **There is no hint card for insights.** What the rules of `health.md` §4 have to say stands in the card it is about.
- **Numbers are said once.** Two places compare with the period before: the sentence in the steps and the comparison card.
  The tiles name their value and, for measurements, where it lies against the person's usual.

## 2. Steps

- **Headline: the average of the completed days** ("8,622 a day"). Today is not over, so it is in no average
  (`health.md` §2). On the first day of a week or month there is no completed day: the headline is today's own number,
  "4,026 today so far", without a comparison and without a total, which would be the same number.
- **Days at goal** count the completed days with steps, plus today once it has reached the goal: nothing can take that
  back, and until then today is not missed. While today is open and below the goal the line says "1 of 2 **full** days at
  goal", else "2 of 3 days at goal". The filled days of the bars and of the calendar are the same days. Without a step
  goal there is no line, no legend for it and no such count.
- **Each day has its own goal**, as on Today: the goal in the API's answer can change from day to day. A day without one takes the
  latest earlier one, up to 28 days before the period; a day without either has no share and is not counted. This holds for
  the count, the line, the calendar and what TalkBack reads. The goals come with the daily summaries, so they cost no
  request. The steps detail (`ux-metric-detail.md`) draws one line, at the goal of the selected day.
- **The sentence** compares the completed days with the same days of the period before: "Mon – Tue: 34% less than the week
  before", "Dec 1 – 22: much like the month before". A period that is over is compared whole and names no days. Each case
  is one string per language. With days that were not worn in one of the two periods it says how many count, "Mon – Wed
  (2 of 3 days): …", and with fewer than half of them there is no sentence. A change under 10% is "much like". The percent is that of the two shown numbers.
- **Total:** "Total 21,269, today included so far"; without the addition when today has no steps or the period is over.
- **Week, bars** (`PeriodBars`): from zero. Every bar has its value inside, or on top when the bar is too low, and the bars grow
  for it down to a narrow gap; where the widest value does not fit (320 dp, large text) none has one, and the touch and TalkBack
  say it. The goal line never crosses a value: the value moves under it, or the line stops for it. Today is
  an outline, a day with 0 steps a tick at the ground, a day without a record a gap. The goal is a dashed line over the width
  of its day, so equal goals make one line and a changed one a step. Each stretch starts and ends with a whole dash, with a
  small gap at a step. Days to come have the latest known goal. The legend names it, "Goal 8,000", or only "Goal" when the
  days have different ones. Every day up to today is a button that opens the day.
- **Month, calendar** (`MonthCalendar`): a day at goal is a filled shape (`heroDay`) with its number in it; another day has a ring
  whose thick part is its share of the goal; a dot marks an activity; today has a frame. So nothing is told by colour alone,
  and every shape has a contrast of at least 3:1 to the card (`TopicColorsTest`). The legend says "Goal of 8,000 met", or
  "Goal met" when the days have different goals. Without a goal all rings are plain. A cell
  is 48 dp high and a seventh of the card wide. A month has its own four, five or six rows, and its loading card has the
  same, so nothing jumps when it arrives.
- **No steps and no activity:** the card is as high as its words, without empty bars or an empty calendar.
- **TalkBack:** the card is one stop (number, days at goal, sentence, total, days with an activity), then each day is one:
  "Wednesday 3 December, 8,412 steps, 84 percent of goal, activity". Days to come are silent.

## 3. The four tiles

| Tile | Week | Month | Small bars |
|---|---|---|---|
| On foot | total distance, "today included so far", "7.1 km a day" | the same | average a day |
| Active kcal | average a day, "Total 3,412, today included so far" | the same | average a day |
| Intensity | "123 of 150", "active minutes" or "Goal met", "Vigorous 34 min ×2" | average a week, "Goal of 150 met" or "Goal 150" | sum |
| Activity time | recorded time, number of recorded activities | the same | sum |

- "Active kcal" opens the calories with the active ones chosen, the number of the tile (`ux-metric-detail.md`, "Two parts").
- **Vigorous minutes** stand in the week alone, in the words of the page a tap opens (`ux-metric-detail.md`, "Two parts"); the
  split of a month is on that page. They are the minutes that passed, over the same days as the total, today included; "×2"
  says that the total counts them twice. Without any the line says "Vigorous 0 min". When a counted day does not say how many
  it had, the line is left out: missing is never 0. TalkBack reads "34 vigorous minutes, counted double" within the tile.

  ```text
  ╭ ◎ Intensity ───────╮ ╭ ◷ Activity time ───╮
  │ 123 of 150         │ │ 2h 40m             │
  │ active minutes     │ │ 3 activities       │
  │ Vigorous 34 min ×2 │ │                    │  both tiles are as high as the higher one
  │ ▃ ▇ _ ▅            │ │ ▅ ▇ _ ▃            │
  ╰────────────────────╯ ╰────────────────────╯
  ```

- "On foot" is the distance of the daily summary, the word of Today; it is not the distance of the activities.
- A bar is a day in a week and a **calendar week** in a month. Each has its own slot, also when it is empty. The first and the
  last week of a month are short, so averages, not sums, are drawn where the tile shows an average.
- The average week of a month is made of its completed days, from the first seven on. Before that the tile shows the
  minutes so far and calls them that.
- The words about today stand only while it runs and has a value; a period that is over has none.
- The activity time counts full minutes, as the activity list does. Its distance, time in the water and calories stand in that
  list's totals line, a tap away (`ux-activities.md`).
- Activities count as Garmin recorded them; sessions joined in Saltboard count one by one, as in the activity list's totals.

## 4. Compared with the period before, and sports

- **At most three rows**, the metrics that moved most against their own threshold (`health.md` §2), always in the same
  order: steps, intensity, activity time, sleep, resting HR, HRV, Body Battery, stress. A row names the days that count and
  both values ("Mon – Tue 8,622, before 13,064") with the difference at its end, and opens the metric.
- Nothing changed: one quiet sentence, "Mon – Tue: much like the week before", only when every part could be compared. No row
  is ever red or green.
- A month compares the intensity of its average week and says so ("355 min a week, before 298 min"), from its first seven
  completed days on, like the tile.
- Distance and active calories are not candidates: they move with the steps and would say the same twice. A running
  period's activity time and a running week's intensity are totals and are not compared.
- The card waits until every part it reads has arrived, so its rows do not change places. It is not there on the first day,
  without a period before, or when that could not be loaded.
- **Sports:** a row per group, the longest first, with its number of activities, its time and a bar of its share. No
  activities, no card.

## 5. Sleep

The average night with the average score as a chip, "2 of 3 nights under 7 h", and a bar per night **from zero** with the
line of 7 hours, named at its end. A night of exactly 7 h is not short. With a single night the count is left out. Tonight's sleep
counts as soon as the watch has sent it.

## 6. Recovery and weight

- **Resting HR and stress:** the average of the completed days, "average of 2 days", and "about usual", "higher than usual"
  or "lower than usual" against the 28 days before the period.
- **HRV:** Garmin's 7-day average with Garmin's word for **that** average, never for a night. Without a 7-day average the mean
  of the nights, without a word.
- **Body Battery:** the average daily high and low, "79 to 19", and the high against the usual one.
- **Small lines** (`SmallLine`): one slot per day of the period, gaps where a day is missing. Behind the line lies the usual
  range: resting HR ±3 bpm, Body Battery high ±10, stress ±5, for the HRV Garmin's balanced range. The lowest and the highest
  value stand under it, and TalkBack also reads the usual range, as a colour alone says nothing.
- **Weight:** the latest weigh-in **of the period**, as on Me. No weigh-in, no row; it has no placeholder either. With "Show
  weight" off it is never there. An older weigh-in is on Me and in the weight detail.

## 7. Where the other numbers are

Trends answers "how did it go"; what explains a number is in its detail (`ux-metric-detail.md`, "Facts of the range"): the
usual sleep times, the HRV status share, the hot-season note, the overnight charge and every change against the time before.
VO2max and fitness age are on Me.
