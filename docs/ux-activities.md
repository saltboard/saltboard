# The activity list

Everything recorded, newest first: the chips of the sports, the months with their totals, a row per activity in the
colour of its sport. Platform-neutral. Colours and components: `android/docs/design.md` §2.1 and §6; joined sessions:
`ux-activity-extras.md` §3.6; the filter that survives a relaunch: `ux-period-navigation.md` §6.

```text
Activities
Newest first
⌚ Data from Garmin
[📅 Period ▾] [All 312h 05m] [🏄 Water sports 49h] [🏃 Run 86h 20m] … [More sports ▾]
312 activities · 1,240 km · 312h 05m · 96h 10m in the water · 98,450 active kcal
December 2026                                  13 activities, 13h 21m
╭ ✿ Pool swim                                          5:17 /100 m  › ╮  the swim's colour
│   Wed, Dec 23, 7:30 AM                                 Avg pace     │
╰   1h 19m, 1,500 m                                                   ╯
╭ ✿ Wakesurf                                           22.4 km/h    › ╮
│   Sat, Dec 19, 5:24 PM                                Max speed     │
╰   40m, 10.1 km                                                      ╯
  ⋮ 2 wakesurf sessions, 30 min apart
  ⋮                      Keep separate   ( Join )
╭ ✿ Wakesurf …                                                        ╮
```

## 1. A row

- **The colour means the sport.** Each of the app's seven sports has a pale card in its own colour with a badge in the
  full colour. The colour never stands alone: the badge has the sport's icon, the name stands beside it, and TalkBack
  reads the sport. The tones are paler than the topics' cards, so a list of one sport stays calm. Everything else on the
  screen is neutral.
- **Name, start, duration and distance**, and at the end **the one value that matters for the sport** with its name: maximum
  speed for water sports, pace for swims, runs and walks, split for rowing, average speed for rides, average heart rate
  for the others and wherever the first is missing (`RowMetric`). A value that Garmin did not send is left out, never "–".
- **The duration is in hours and minutes** ("22m", "1h 05m", "<1m"), as on Today: "22:26" beside a start time reads like
  a time of day. The seconds stand in the detail. A date, a start time, a duration and a distance never break across two lines, in
  Japanese, Chinese and Korean either (`unbroken`).
- **Laid out by the width that text really has** (window ÷ font scale): under 340 dp the chevron goes and the value stands under the
  facts where it does not fit beside them; under 240 dp the badge stands above the name and nothing stands beside anything:
  date and time, duration and distance, the value, its name, each across the whole card. The facts go first: the name of the
  value takes a second line before a fact does, so the rows of a list have about one height.
- **Joined sessions** are one row with a double badge; **the offer to join** stands between its two rows without a card of
  its own, tied to both by a dotted line in the sport's colour. With an activity of another sport between the two it is a card.
- One TalkBack stop: name, sport, start, duration, distance, value, all in words.

## 2. The months

A header per month stays at the top while its rows scroll by: the month and, at its end, the number and the time of its
activities. They count the recorded activities, joined or not, and follow the filter: with "Swim" chosen, the swims of
the month. A month that the period cuts counts its shown part.

## 3. The chips

1. **Period:** this week, this month, last 30 days, this year, a year with data, or a range of days.
2. **All**, then **a chip for each sport** with its time in the period, or in the whole history without one. The sports of
   the last 90 days come in the order of their time in those days, so what a person does now comes first, whatever they did
   for years. A tap shows that sport alone; a tap on the shown one, or on "All", shows every sport.
3. **More sports** opens the rest: the sports that are over, several sports at once, and single types ("Wakesurf",
   "Trail run") with their number. While the choice was made there, this chip names it ("Wakesurf +2").
4. **Clear** removes sports and period at once.

The chip of the choice is scrolled into view, also when the list opens filtered; without a sport the row is at its start,
where "All" is. Another choice starts the list at its top.

**A sport is over** without an activity in the last 90 days (`SportsInUse`). It has no chip and stands first under "More sports";
Me names it under "Not recently" (`ux-me.md` §8). Neutral words, because a break is nobody's fault:

- Somebody whose every activity is older has no sport that is over: all keep their chips, and Me has no row.
- A period that ended before those 90 days has a chip for each of its sports.
- What is not known is not said: a sport is over only when the index reaches back past the 90 days.

## 4. The totals of the list

One quiet line above the first month says "how much" before the rows:

```text
8 activities · 24.6 km · 6h 40m · 2h 10m in the water · 1,240 active kcal
```

It is a sentence, not a card: `bodyMedium`, `onSurfaceVariant`, tabular numbers, on as many lines as it needs, never cut.
No line ends inside a value (`unbroken`) or starts with a dot. Parts are joined with " · " and a part without data is left out, never shown as 0 or "—". It sums
every activity that matches the filter, and scrolls away with the rows.

**When totals show.** All totals come from the local activity index. While it is still being read (newest first), a total
shows once every activity it needs is there: a month or a period once the index reaches back past its first day, the
whole history once it was read to its end. Until then one empty line keeps its place.

**One count everywhere.** The chips, the months, this line, the sports and the calendar of Trends add up the same way
(`ActivityTotals`, `sportTotals`; `SportTotalsAgreeTest`): the same sport and period have the same number and time.

## 5. Which numbers

| Part | Rule | Format |
|---|---|---|
| Count | number of activities in the set | "1 activity", "8 activities" (plural resource) |
| Distance | sum of the distance of activities where distance means something: everything **except** strength/cardio (indoor, no real distance) and board sports at a spot (any type with "surf" or "wake": wakesurf, surf, kitesurf, windsurf, wakeboard; the GPS distance behind a boat or while paddling out is noise). Left out when the sum is 0 | the shared distance formatter: "24.6 km", "850 m" (follows the units setting, `ux-units.md`) |
| Time | sum of `duration` (as the rows show it) | the shared duration formatter: "6h 40m" |
| Water time | sum of `duration` of swims and water sports (the Swim and Water sports groups) | "2h 10m in the water" |
| Active kcal | sum of `calories − bmrCalories` per activity, using the same validity rule as the activity detail (`ux-activity-extras.md` §6: null when either is missing, resting > total, or active ≤ 0); activities without a valid split are left out of the sum; the part is left out when none has one | "1,240 active kcal" |

Time and water time together:

- **All activities in the water** (a surf-only filter, a beach day): one part, "2h 10m in the water", no separate
  total, because it would repeat the same number.
- **Mixed set:** "6h 40m · 2h 10m in the water" (total first, then the wet share).
- **No water activity:** "6h 40m" only.

Order: count · distance · time · water time · active kcal (what was done, how long, the effort).

Why active kcal and not total kcal: the total includes the resting burn the user would have burned anyway; Garmin
Connect's activity calories are total calories, so the line says "active" every time to avoid a mismatch.

QA check: count, time and water time equal the sum of the rows. Distance equals the sum of the row distances
except the wake/surf and strength rows (by design, above). Active kcal can be compared with each activity's
"Active" calories on its detail screen.

## 6. Tone

Light surf tone, never at the cost of clarity: "in the water" is the one playful touch and it is also the
plainest description (time spent swimming, surfing, paddling). No emoji, no jokes in the numbers, no judgment
("great week!"): the line reports, the insights and comparisons elsewhere do the cheering.

## 7. Screen readers

- **Top to bottom:** top bar → attribution → chips → totals → month → rows. A month is a heading, "December 2026, 13
  activities, 13 hours 21 minutes".
- **A chip** reads its sport and time ("Run, 1 hour 27 minutes") and whether it is selected; "More sports" with a choice
  reads "Type filter: Wakesurf".
- **The totals** are one text with a spoken description: words for units, "of which" for the water share: "Summary: 8 activities,
  24.6 kilometers, 6 hours 40 minutes, of which 2 hours 10 minutes in the water, 1,240 active kilocalories". All in the
  water: "Summary: 3 activities, 2 hours 10 minutes in the water, 640 active kilocalories". Under 1 km the distance is read in meters.

## 8. Platform notes

- **Android:** `feature/activities`: `ActivityList` (summary, months, rows, end), `ActivityRow` on the shared `ActivityLine`
  (Today's card uses it too), `ActivityFilterBar`, `ActivityFacets` (every number from the index, built off the main
  thread). `core/metric/ActivityTotals.kt` and `SportTotal.kt` are pure and unit-tested.
- **Speed:** the keys and content types of the rows, headers and offers stay the same when a page, a new activity or a join comes
  (`MonthSection.key`); rows are built off the main thread and drawn without any work per frame.
- **No extra request:** the index and the pages are the ones the list always read.
