# Activity summaries above activity lists

Platform-neutral: every list shows the same line with the same numbers.

## 1. What it is

One quiet line of totals above a list of activities, so the user sees "how much" before reading the rows:

```text
8 activities · 24.6 km · 6h 40m · 2h 10m in the water · 1,240 active kcal
```

It is a sentence, not a card: `bodyMedium`, `onSurfaceVariant`, tabular numbers, at most two lines (it wraps,
never ellipsizes). Parts are joined with " · " and a part without data is left out, never shown as 0 or "—".

## 2. Where it shows

| Place | Set summed | Parts | Shown when |
|---|---|---|---|
| Activities tab, under the filter chips | every activity matching the current Type + Period filter (no filter = the whole history), from the local activity index | count · distance · time · water time · active kcal | the index is complete (a half-built index would show wrong totals) |
| Today / Day, "Activities" section, under its title | the day's activities | distance · time · water time · active kcal | 2 or more activities (one row already says it all) |
| Week / Month, "Activities by type" card, above the type rows | the period's activities | time · distance · water time · active kcal | the card shows (1+ activity); the count stays in the card's header |

Not shown on the "Latest activity" fallback of Today (it is one old activity, not a set) or on the activity
detail (it has its own stats). Other lists were checked: the Runs list of a wakesurf session has its own summary
tiles already, so nothing else gets one for now.

## 3. Which numbers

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

## 4. Tone

Light surf tone, never at the cost of clarity: "in the water" is the one playful touch and it is also the
plainest description (time spent swimming, surfing, paddling). No emoji, no jokes in the numbers, no judgment
("great week!"): the line reports, the insights and comparisons elsewhere do the cheering.

## 5. Screen readers

The line is one focusable text with a spoken description: words for units, "of which" for the water share, and
the section it summarises:

- Activities tab: "Summary: 8 activities, 24.6 kilometers, 6 hours 40 minutes, of which 2 hours 10 minutes in
  the water, 1,240 active kilocalories".
- All in the water: "Summary: 3 activities, 2 hours 10 minutes in the water, 640 active kilocalories".
- Distance below 1 km is read in meters ("850 meters"); durations under an hour read minutes only.

It is not a heading and has no action. On Today it sits after the "Activities" heading, so it is read right after
it; on Week/Month it is read after the card title and before the first type row.

## 6. Platform notes

- **Android:** `core/metric/ActivityTotals.kt` (pure aggregation, unit-tested) and the shared
  `ActivityTotalsLine` composable in `core/ui/components`; the Activities index stores each activity's active
  kcal (index format 2, rebuilt once after the update).
