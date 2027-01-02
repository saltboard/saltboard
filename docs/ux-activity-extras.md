# Activity extras: sweat loss, playful comparisons, laps, share image

The activity detail and the view of joined sessions: the numbers, sweat loss and playful comparisons (§1), laps and
splits (§2), the share image and joined sessions (§3), charts and time in heart-rate zones (§5), the calories breakdown
(§6) and the waves of a water sport (§7). Read it with `android/docs/design.md` (tokens, §10 Surf art) and `ux-art.md`.

**The page, from top to bottom:** the bar with the name, the date, the time and the place; the Garmin attribution;
"Session 2 of 3" for a sport recorded more than once that day; the strong card with the numbers (§1.0); the offer to
join sessions (§3.6); the chips (§2.3); the map; notes; the charts and the time in zones (§5); the table of the laps or
waves (§2.5, §7); every other number (§1.2.1). **Share** stands in full width at the bottom, always in reach. The end of
the bar opens the activity in Garmin Connect; when it can be joined with another session, a menu holds both. There is no
scene (`ux-art.md` §6).

## 1. Numbers, sweat loss and playful comparisons

### 1.0 The strong card

One card in the sport's strong tone (`android/docs/design.md` §2.1) with one large number and up to four more, two in a
row, or one below an effective width of 240 dp. They are the numbers the share image chooses, from the same function
(`activityMetrics`, the table in §3.2), plus one: maxima stand last, because those of joined sessions name their part.
Its first lines say what the numbers belong to: "Running" with "Whole run · 9 laps", or "Lap 3 of 9 · Fastest" with its
time of day. Both take two lines, so a choice moves nothing.

- **Nothing is twice, nothing is lost:** what the strong card shows is not in the card of the other numbers
  (`detailNumbers`). With waves, "Fastest wave" is the best speed on a wave, while Garmin's "Max speed", which can be the
  boat's, and "Session", the length of the recording, stay below.
- **Explanations:** a number with a sheet (§1.2.1) opens it from here as well, with an ⓘ after its label.
- **TalkBack** stops once on the card, or on the first lines and on each number when one of them opens a sheet. A choice
  is announced from here ("Lap 3 of 9, Fastest. Stats show this selection only.").
- The detail writes exact times ("1:11:32"): none of them stands beside a time of day.

### 1.1 Data

`waterEstimated` (ml) is in the Personal API activity summary (`ActivitySummary.waterEstimated`, already parsed). Typical values
range from 49 ml (a 5-min wakesurf set) to 2,014 ml (a 3-hour walk). It is Garmin's estimate. The API
gives a total only, not a value per lap or wave.

### 1.2 The sweat-loss tile

- **Where:** a regular tile **in the stats grid** (`StatsGrid`), right after the Intensity tile so it shares its row,
  or at the end of the grid when there is no Intensity tile (`withSweatLossTile`). Shown in **session scope only**.
  With one wave or lap chosen it is hidden, because we don't pro-rate Garmin's total. There is no separate sweat-loss card.
- **Hidden** when the value is missing or 0, like every activity detail stat; never a "—" placeholder
  (`android/docs/design.md` §4 "States for all tabs").
- **Tile:** value "988 ml" like every other tile; label "Sweat loss" with the coconut icon (18 dp; the full-colour
  coconut with Surf art on, the mono glyph otherwise) and a small ⓘ after the label. No coconut conversion: the
  coconut is only the icon.
- **Info sheet** (tap the tile; `ModalBottomSheet`): the icon and "Sweat loss", then "988 ml · Garmin estimate" (the
  attribution belongs to Garmin's ml value, so it sits here, not on the tile), then plain copy with no medical tone:
  "Sweat loss is Garmin's estimate of the fluid you lost during this activity. Treat it as a rough
  guide. It is not a drinking recommendation."
- **Unit:** always ml with a thousands separator ("1,085 ml"), or fl oz in imperial (`ux-units.md`). This matches
  the API and `data/tables` (`_ml`), and it avoids "1.1 L" hiding precision.
- **TalkBack:** one merged node "Sweat loss, 988 millilitres" with the click action "Show details".

### 1.2.1 The other numbers

One neutral card at the end of the page (`StatsGrid`), three tiles in a row, two below an effective width of 340 dp
and one below 240 dp.

- Every tile has the same parts: the value on top (one line, `titleLarge` metric style), then the icon and the label
  (`bodyMedium`, top-aligned so the icon stays level with the first line), then nothing else. Rows
  are filled in order (`statRows`), tiles in a row are top-aligned, so the values of one row share a baseline.
- **Nothing extra inside a tile:** comparisons and notes never add a line. The value and its unit ("2:05 /500 m") are one
  line that shrinks to fit a narrow tile rather than cut or wrap the unit.
- **TalkBack reads a tile as one text** ("label, value[, caveat]"): the tile clears its children's semantics
  (`clearAndSetSemantics`), so the visible number and symbol are never read after it. A pace per meters or yards is read in words:
  "Average pace, 3:04 per 100 meters", "Average split, 2:05 per 500 meters" (`StatValue.per`, `spokenPacePerLength`).
- **Rowing** (`indoor_rowing` on the machine, `rowing_v2` on the water): an **Avg split** tile, the pace per 500 m from
  the average speed (`2:05 /500 m`, meters in both unit systems), comes right after the distance and the time,
  which move to the front (`withSplitTile`), so a chosen lap leads with them too: rowers and the rowing machine's monitor judge a session by these three.
- **Moving** (`movingTimeOf`): the time the average pace or speed counts (`health.md` §5), right after it on runs, walks,
  rides and rowing, and only where it reads differently from the duration. Swims and other water sports have it whenever the
  API gives a usable one.
- **One ⓘ rule:** an ⓘ on a tile **always** means the tile is tappable and opens its info sheet;
  a tile with nothing to explain has no ⓘ. The ⓘ is the same everywhere: 12 sp `Icons.Outlined.Info` in
  `onSurfaceVariant`, inline right after the label's last word (inline text content, so it follows the text even
  when the label wraps). The whole tile is the touch target (≥ 48 dp) with a ripple in the tile's `small` shape;
  TalkBack reads "label, value[, caveat]" and "double-tap to show details". Tiles with a sheet (`StatInfo`):

  | Tile | Sheet |
  |---|---|
  | Avg HR / Max HR of a water sport (dimmed) | "Wrist heart rate is less accurate in water", why (water and fast arm movements disturb the optical sensor; a chest strap is more accurate) and what Avg / Max mean |
  | Elev. gain with unreliable altitude (dimmed) | "The watch recorded invalid altitude, so the elevation gain is unreliable." |
  | Sweat loss | "988 ml · Garmin estimate" and how to read it (§1.2) |
  | Elev. gain / open-water Distance with a comparison, Surf art on | the palm or pool comparison and what one unit is (§1.3) |

- **No separate banners for these caveats:** the "Wrist heart rate is less accurate in water" and "invalid altitude"
  note rows under the title are gone; the dimmed tiles carry them behind their ⓘ (less clutter, one place to
  look). The HR chart's own subtitle still says it. Notes that belong to no tile (approximate GPS distance in
  open water, HR not recorded, hot-season run) stay as note rows.
- Short labels so they fit one line at 100 % font in three columns: "Intensity" (not "Intensity min"), "Elev. gain",
  "Session" / "Moving" / "Active" (not "… time"; the stopwatch icon says it is a time). With large text the grid has fewer
  columns and a label wraps.

### 1.3 Comparison rules (all analogies)

1. **The plain number is always shown first and at full size.** The comparison lives in the tile's info sheet and never replaces, rounds or hides the number.
2. Always prefix "≈" and always add a unit word ("palm trees", "pool lengths").
3. **Rounding:** below 2 units, round to the nearest ¼. From 2 to 10, round to the nearest ½. Above 10, round to a whole number.
   Below 0.5 units, show no comparison (10 m of climbing shows just "10 m").
4. Comparisons appear only in the activity detail (and, optionally, on the share image). **Never in charts, tables, lists or the totals of Trends.**
5. They are part of the **"Surf art"** setting (`ux-art.md` §4). When it is off, the sheet has no comparison (a
   tile with nothing else to explain is not tappable) and the sweat tile shows the mono coconut instead of the colour one.
6. No motion beyond the card's own appearance; comparisons do not count up.

### 1.4 Catalogue: what gets a comparison and what deliberately doesn't

| Value | Comparison | Where | Why |
|---|---|---|---|
| Sweat loss (ml) | **none** | — | A coconut count (1 = 330 ml) added nothing; the coconut stays as the metric icon |
| Elevation gain (m) | **Palm trees tall**, 1 = 25 m (a tall coconut palm) | info sheet of "Elev. gain": a 24 dp mono palm + "≈ 1½ palms" + "For scale: a tall coconut palm is about 25 m." (82 ft in imperial; the size is formatted like the elevation gain) | Height ↔ height is honest. Only for walk, hike, trail run, run and ride, only when gain is at least 12.5 m, and never when the elevation is unreliable (§2.1) |
| Open-water swim distance (m) | **Olympic pool lengths**, 1 = 50 m | info sheet of the distance of open-water swims, on the strong card: "For scale: one Olympic pool length is 50 m." (the pool is 50 m long in both unit systems) | A swimmer's own unit. Pool swims already show lengths, so they get no comparison |
| Calories | **none** | — | Food comparisons ("= 2 donuts") push diet culture and can hurt people with eating disorders. Calories already have the active/resting bar (`ux-activity-extras.md` §6) |
| Duration, speed, distance on land, steps, HR | **none** | — | No honest, familiar unit at these scales ("1.3 marathons", "faster than a turtle" add noise, not meaning) |

### 1.5 Icons

Original art on a 48×48 artboard, plain paths. Palm and pool are generated into
`core/ui/art/ComparisonIcons.kt` by `tools/generate_comparison_icons.py` from `design/comparisons/`; the coconut lives
in `design/icons/metrics/` and is generated into `MetricIcons.kt` with the metric icon family
(`tools/generate_metric_icons.py`, `android/docs/design.md` §10.1). Change the generators rather than the Kotlin.

- **Coconut, color.** A brown husk sphere (gradient `#A8713F` → `#6B4221`, dark `#B98352` → `#7A4E2B`) with three faint fiber
  lines and a soft highlight. It has a cut-open top (cream `#FFF6E6` rim, aqua `#CFF3EC` coconut water) and a coral `#FF6B5B` straw with
  cream stripes and a sharp elbow. Coral and amber come from the icon's boards. The husk is 7.8:1 against the card
  in light and 4.9:1 in dark, so graphics are well above 3:1. Fixed palette with light and dark paints, like the sport art and activity colors: it
  does not follow dynamic color.
- **Coconut, mono.** One evenodd path for 24 dp next to Material Symbols. A rim gap around the opening and two
  husk-rib gaps make it read as a coconut. The straw is **straight with an angular elbow**, separated from the body by a gap.
  A curved straw reads as a cartoon bomb with a fuse.
- **Palm.** A leaning trunk, six fronds and two coconuts. It has a height tick in `outlineVariant` beside it, so "how tall" reads at a glance.
- **Pool.** A rounded rectangle with three coral lane ropes. The mono version uses cut-out ropes.

---

## 2. Laps, splits and intervals

### 2.1 Data

The Personal API has **no splits or laps** . The original FIT file has them, and the app
already downloads and parses it for wakesurf runs (`data/fit/FitRuns.kt`, FIT `split` messages). Extend the same
pipeline, which parses once per activity, caches the result as JSON next to the runs and bumps `FORMAT_VERSION`:

| FIT message | Used for | Key fields |
|---|---|---|
| `lap` (19) | laps of every sport | start time, `total_timer_time`, `total_distance`, avg/max speed, avg/max HR, `total_ascent`/`descent`, avg cadence, avg power, `total_calories`, `lap_trigger` (manual, distance, time, …), `intensity` (active, rest, warm-up, cool-down, recovery, interval), `wkt_step_index` |
| `length` (101) | pool lengths inside a lap | `length_type` (active/idle = rest), `total_timer_time`, `swim_stroke`, `total_strokes` |
| `session` (18) | the pool | `pool_length` (m), `pool_length_unit` (metric or statute = yards: the unit the swim is shown in, `ux-units.md` §1) |
| `workout_step` (27) | step names for structured workouts | `wkt_step_name`, `intensity`, duration/target |
| `record` (20) | computed per-km splits; the lap's map segment and chart window; the whole track when the details have none | time, position, distance, HR, altitude |
| `split` (312) | wakesurf runs (already done) | as in `ActivityRuns` |

Check the field numbers against the FIT SDK profile when implementing. Units follow the existing model: seconds, metres and m/s.

**Lap window.** A lap runs from `start_time` to `start_time + total_elapsed_time` (elapsed includes pauses, so the window
covers the lap's wall-clock span; the lap's own duration stays `total_timer_time`). The lap `timestamp` is only a fallback
(when after the start), then the next lap's start: some watches write the session start into every lap's `timestamp`,
which gave lap 1 an empty window (no track, "15:18–15:18").

**Invalid altitude.** A `record` altitude at or below −499 m is the FIT "no value" (raw 0 = −500 m). A change between two
records larger than 20 m + 10 m/s × the seconds between them is impossible; jumps less than 5 min apart form one invalid
stretch, widened by 30 s on both sides. Invalid altitude is dropped before per-km splits, the elevation profile and lap
elevation use it, and a lap that overlaps it gets its ascent/descent recounted from the valid records (2 m hysteresis)
instead of the watch's lap totals. The activity's elevation is **unreliable** when Garmin's summary min elevation is
≤ −499 m, the FIT has sentinel values or a jump of 100 m or more within 10 s: the "Elev. gain" tile stays (Garmin's
value) but is dimmed, gets no palm comparison and an ⓘ note "The watch recorded invalid altitude, so the elevation gain
is unreliable."; the share image leaves the elevation out.

### 2.2 Which segments each sport shows

| Sport (`typeKey` group) | Card title | Segments | When there is only one lap |
|---|---|---|---|
| Run, trail run, treadmill | **Laps** | FIT laps (auto lap, usually 1 km, or the lap button) | **Splits · per km**, computed from `record` distance, labelled "Computed from GPS". Treadmill: from the watch distance |
| Walk, hike | **Laps** / **Splits** | FIT laps; same fallback | same, with an elevation column |
| Cycling (outdoor, indoor) | **Laps** | FIT laps | hide the card (per-5-km splits add little) |
| Pool swim | **Intervals** | FIT laps that have active lengths; idle lengths and rest laps are **rest rows** | always shown when there are 2 or more intervals |
| Open-water swim | **Laps** | FIT laps (often auto per 500 m or manual) | hide |
| Rowing (machine, water) | **Laps** | FIT laps (often auto per 500 m), by their split per 500 m; distances in meters in both unit systems | hide |
| Any sport with a structured workout (laps carry `intensity` or `wkt_step_index`) | **Intervals** | steps: warm-up, work, recovery, cool-down | — |
| Wakesurf and other water sports with `split` runs | **Waves** | §7 | — |
| Strength, indoor cardio without laps | — | none | — |

Show the card only with **2 or more** segments. A last stub (for example 0.04 km after 8 auto laps) is a real lap: it gets its own
row, but see the stub rule in §2.4.

### 2.3 The chips: one selector for laps, splits, intervals and waves

A `LazyRow` of single-select `ChoiceChip`s ("Whole run" / "Whole ride" / "Whole swim", then "1" … "n"), under the strong
card. It is the only selector: the rows of the table and the bars of the chart are read, not tapped, and there is no
second bar for the choice.

- **Always in sight:** the chips scroll with the page up to the top bar and stay there, over the cards that scroll under
  them. There is one copy of them, so TalkBack reads them once; the scroll position is read while they are placed, not
  while they are composed.
- **Always possible to clear:** the chosen chip has a ✕ and a second tap on it shows the whole activity again, as the
  first chip does. The chosen chip scrolls into view.
- The page keeps its scroll position when the choice changes.

Choosing lap N drives the whole screen:

| Element | Whole activity | Lap N |
|---|---|---|
| Map | full track | full track in `outline`, opaque, 3 dp over a 5 dp casing (it stays visible as context, at least 3:1 against the land, parks, buildings and roads of both basemaps and against its casing; on light water the white casing carries it), lap N in the activity color with its own start dot and end flag; camera fits lap N, however few its GPS points (indoor drift included; a single fix gets the dot and the flag) |
| Strong card, other numbers | the numbers of §1.0, the other stats | Distance, Time, Pace (or Speed), Avg/Max HR, Elev. gain (or Avg power, or SWOLF) for the lap |
| Calories | breakdown tile | plain tile with the lap's `total_calories` |
| Sweat loss | tile | hidden (Garmin gives a total only) |
| Laps card | chart with all bars + table | the same, with lap N at full strength and the row highlighted |
| HR / pace / speed charts | whole activity | lap N's window, x from 0:00 |

The strong card reads "Lap 8 of 9 · Fastest" and under it "06:59–07:07". The chip of the fastest lap carries a `star` icon (not color alone).
A lap's GPS points are the track points whose timestamps lie between the lap's start and end (the FIT `record`s of its
window, `FitLaps`), so a lap with any fix has GPS. A selected lap, split or interval without any GPS point draws no
segment, start dot or end flag: the full track stays muted as context, framed as for the whole activity, never drawn as if
it were the lap (a wave without GPS keeps the session map, §7). The note "No GPS for this lap" explains it, in the
sport's segment noun (lap, split, interval; "wave" only for the waves of a water sport); TalkBack reads the map as "No route on the map
for lap 3" instead of "Map of lap 3", and the announcement of the choice ends with the same note (#274). With nothing
selected it reads the whole activity in the sport's noun: "Map of the whole walk" (`WholeNoun.mapOf`).
A computed split is called a **split** in the chips, the strong card, the map's label, the notes and the table's rows,
in both unit systems; the card's title ("Splits per km") and the table's first column header say how long one is.
The choice survives rotation. The charts and the other numbers cross-fade (`defaultEffectsSpec`) and the camera moves to
the lap; with animations off everything snaps.

### 2.4 Chart: diverging bars around the average

The first mockup round used zero-based bars of speed. Lap-to-lap differences (5–15%) then became a few pixels, and the pace axis got
squeezed into the top. The chart is therefore **centred on the activity's average**:

- **The zero line is the average pace or speed** of the laps (dashed, `onSurfaceVariant`, labelled on the right, e.g.
  "8:24"): their distance over their own times, which can hold stops, so each lap is compared with like. It can be slower
  than the activity's average pace, which counts the moving time only (`health.md` §5). Bars go **up for
  faster** and **down for slower**, labelled "▲ faster" and "▼ slower" at the top-left and bottom-left corners. This works for pace (lower is faster) and speed alike.
- **Bar width = lap distance** (time for time-based laps such as pool rests or time intervals). A short last lap is a narrow bar,
  so its noisy pace doesn't look as important as a full lap.
- **Span:** the half-height equals the largest |lap − average| among full laps, rounded up to 15 s/km (or 1 km/h, 2 s/100 m or yd, or 5 s/500 m for rowing).
  There are three gridlines: −span, average and +span (`android/docs/design.md` §5).
- **Stub laps** (under 50% of the median lap distance) are drawn as a dashed outline, never count as "Fastest"
  and do not set the span. One beyond the span has no bar; its tooltip and its row in the table say its value. A grey bar
  beyond the span (a slow recovery) ends in a point at the edge.
- **No fastest among equals:** when all full laps read the same at the shown precision, none has the star, the accent or
  the word, in the chips, the chart and the table. The same holds for the longest wave.
- **Color:** bars use the activity color. In the whole-activity scope the fastest bar is at 100% and the others at 55%. In lap scope the
  selected bar is at 100% and the others at 28%. Rest, warm-up, recovery and cool-down use `outlineVariant`, and rest between
  pool intervals is a 2 dp tick on the zero line. The fastest or selected bar gets a direct label ("★ 7:41").
  A label that comes within 8 dp of "faster" or "slower" moves that word to the end corner of the plot; without room there
  the word is left out. Lap numbers sit under
  each bar when it is at least 12 dp wide.
- **Interaction:** a tap on a bar shows its tooltip for two seconds, a drag scrubs through the bars with the
  `android/docs/design.md` §5 tooltip; each newly marked bar gives a `SegmentTick` haptic. The bar of the chosen lap is marked.
- **Elevation context** (hike, trail run): the elevation profile is drawn behind the bars as an `onSurfaceVariant` area at 10%,
  noted under the chart as "Shaded = elevation profile".
- Height 170 dp. TalkBack summary: "Pace compared with the average of 8:24 per kilometer. Fastest: Lap 8, 7:41 per kilometer, 43
  seconds faster than average. Slowest: Lap 6, 8:44 per kilometer." The rows of the table give every lap.

### 2.5 Table

- Rows are read, not tapped (the chips choose, §2.3); only a pool interval opens its lengths. They are 48 dp or taller. The row starts with a number disc in the activity color, like run rows; the fastest lap's
  disc uses the longest wave's accent, and the row shows "★ Fastest" as text, whole in
  every language: beside the disc, or under the row's values where the lap column is too narrow for it, and always there in a pool's table. The marked row has the inner tone (`SaltboardTopicColors.inner`). A unit never parts from its number or its slash (`unbroken`, `unbrokenUnit`). Numbers use `tnum`,
  are right-aligned and use `bodyLarge` (`titleSmall` weight in the selected row). Column headers use `bodyMedium` in `onSurfaceVariant`.
- Below an effective width of 340 dp (a small phone, large text) a row keeps its first two columns on the first line and
  wraps the others under it, each with its label.
- **Columns adapt so nothing is shown twice:**
  - Uniform auto laps (every lap except the last has the same distance): **Lap · Pace · vs avg · Avg HR** (the pace per
    km or mile, "Pace /100 m" for swims, and for rowing the split "Split /500 m": rowers call it the split, and
    "pace" (Polish "Tempo", Russian "Темп") reads as stroke rate to them; a wider column, and headers wrap to two
    lines rather than lose the unit). Time would equal pace, so it is dropped.
    The lap distance is in the subtitle ("Auto lap every 1 km").
  - Mixed distances (lap button): **Lap · Dist. · Time · Pace/Speed · Avg HR**.
  - Cycling: **Lap · Dist. · Time · km/h · Avg W**. The power column appears only when a power meter recorded it.
  - Walk and hike: **km · Time · Elev. ↑ / ↓ · Avg HR**.
  - Pool: **Interval · Time · vs avg · SWOLF** plus a chevron. Every interval shows its distance beside its number, or
    in all rows under it when the widest one does not fit beside it in a selected row's bold text. Expanding an interval lists its lengths (time, stroke, SWOLF) as
    32 dp sub-rows. Between intervals there is a non-interactive "Rest 0:30" divider row.
  - Structured workouts: step names ("Warm-up", "1 · Run", "Recover", …). Work steps use `bodyLarge` at 48 dp, other steps
    use `bodyMedium` in `onSurfaceVariant` at 36 dp (not tappable).
- "vs avg" is written "−0:43" or "+0:20" (a true minus sign) and reads "43 seconds faster than average". It is never colored alone.
- More than 12 rows: show the first 10, the marked row also when it comes later, and a `TextButton` "Show all (42)" that
  expands in place.
- At `fontScale` above 1.3, each row becomes two lines (number + main value, then the secondary values), like `RunRowItem`.
  The header row then names the first two columns, and each wrapped value carries its own column label
  ("vs avg −0:29 · Avg HR 147"), so no number stands without its meaning. A line breaks only between the values, never
  inside a label, and the number's disc grows with the font.
- TalkBack per row: "Lap 8, Fastest, 1 kilometer, 7:41 per kilometer, 29 seconds faster than average, heart rate 147 beats per
  minute"; a lap's time is a duration ("8 minutes 32 seconds"), and so are a pool rest and a length ("Length 1, 27
  seconds, SWOLF 38"). The value only one table has is read too: a ride's "average power 162 watts", a hike's "ascent 50
  meters, descent 0 meters", a pool interval's "SWOLF 38". A workout step is "Interval 1, Run". A pace per
  meters or yards is read in words, never as the symbol: "2:08 per 500 meters" for a rowing lap, "1:52 per 100 meters" for a swim (`spokenPacePerLength`). The selected state is the platform's own (`selected`). The rows of waves read the same way.

---

## 3. Share image

### 3.1 Entry and flow

1. Activity detail: **Share** in full width at the bottom of the screen, as in the joined view, always in reach.
2. Tapping it pushes a full-screen **"Share activity"** route (not a bottom sheet: the preview needs the height, and predictive back
   works as usual). It contains, top to bottom (`share-flow.png`, left):
   - **Preview** on a `surfaceContainer` stage (`extraLarge`). It is rendered live from the same composable that makes the image.
     **It stays visible while the options change**: the preview is pinned above the options list. At rest it
     takes up to 62 % of the area between the top bar and the action bar (at most 420 dp); as the options scroll up it shrinks
     first, smoothly, to 42 % (at least 160 dp) and then stays pinned while only the options scroll. Pulling down at the top of
     the list grows it back, and a tap on the small preview expands it with the M3E `defaultSpatialSpec` (instant with "Remove
     animations"). Large font (≥ 150 %): 52 % / 36 %, so the options keep room; landscape gets a smaller pinned preview by the
     same fractions (`sharePreviewHeights`). Every option change redraws the visible preview at once. (No controls above the
     image: the image is what the user judges, so it leads.)
   - **Sessions** (only when the sport was recorded more than once that day): "Add session" and "Separate sessions"
     (3.5). The offer "Join 2 sessions" stands above the preview.
   - **Format:** a connected `ButtonGroup` of `ToggleButton`s, "Story 9:16" | "Post 4:5". Swiping the preview switches it too;
     each format shows its own map during the swipe (3.2).
   - **Style:** `ChoiceChip`s "Time of day" (default), "Day", "Sunset", "Night" and "Match theme" (Sunset in light, Night in dark).
     "Time of day" shows day, a low sun or night by the height of the sun in the middle of the activity (`ux-art.md` §7.7); TalkBack
     says which one ("Time of day: daylight"). A style saved for a sport stays.
   - **Scene:** `ChoiceChip`s "Automatic" (default), "City", "Forest" and "Park", only those that the sport has, and no row for a sport
     without any (`ux-art.md` §7.8). The choice is for this activity only: it outlives a rotation and the end of the process, and the
     next activity begins with "Automatic" again.
   - **Map:** a `ButtonGroup` with "Map" | "Route only" | "None". Only activities with GPS have it; without GPS, the sport scene is used.
   - **Show Saltboard** `Switch` row (on by default, remembered in the app settings for every sport): the app icon and name
     in the attribution pill. Off leaves a compact frosted label with only "Data from Garmin fenix 8 Solar": the Garmin
     attribution, with the device model whenever it is known, is required on every shared image (`AGENTS.md`, Garmin brand
     guidelines) and cannot be turned off; the hint says "The Garmin attribution always stays".
   - **Surf mode** `Switch` row, only when the local scene is not the tropical one, and beside the scene "Automatic" only (`ux-art.md` §4).
   - **Privacy** `Switch` rows: "Hide start and end" (**on** by default, with the subtitle "200 m around both ends are cut off") and
     "Show activity name" and "Show place name" (both off by default).
   - **Metrics:** tap a metric on the preview to swap it from a short list of the ones this activity has.
   - Pinned bottom bar: `OutlinedButton` "Save image" + `Button` "Share…" (`ButtonDefaults.shapes()`), one
     under the other where a long word at a large font does not fit its button. With translucent bars the options scroll
     on under it (`android/docs/translucent-bars.md`); the preview never does. Snackbars stand above it. Both buttons are
     disabled while the image is not complete: a joined part is missing (3.5), or the map of the chosen format is still to
     come (3.2).
3. "Share…" renders the PNG and opens the **Android share sheet** (`Intent.createChooser`). The app hands over a file, nothing else
   (`share-flow.png`, right).
4. Each choice (format, style, map mode, switches) is remembered per sport type for next time.
   Keyed by the share-art motif (`SportMotif`, e.g. wakesurf and kite apart; `ShareOptionsPolicy.storeKey`), cleared
   on sign-out and by "Reset to defaults". **"Hide start and end" (200 m trim)** starts **off** for boat-towed water sports that start in the water
   (wakesurf, wakeboard, water ski, tubing/towed: trimming hides nothing there) and **on** for everything else (kite,
   wing, windsurf, SUP, surf, open-water swim start from a shore). A saved choice always wins over the default.

### 3.2 Image layout

- **Sizes:** story 1080 × 1920 px and post 1080 × 1350 px, PNG.
- **Safe zones (story):** Instagram's own UI covers about the top 270 px (profile, progress bar) and the bottom 384 px (reply bar).
  Only background goes there. All content sits between them (the dashed guides in `share-formats.png`).
- **Backdrop:** the surf scene from the sport-art palette. The sky gradient is in the top 60–70%, the sun sits on the horizon, and below come layered waves
  with foam dashes. Sunset uses the light paints, the day a blue sky with a few clouds and the sun high in it, and Night a crescent moon and stars over dark water. The palette is fixed, not
  dynamic, so the image looks the same on every phone.
- **Backdrop per sport ("Surf art" on):** so not every image looks the same, the backdrop is the activity's own
  sport scene (`SportArtData`: wakesurf boat wake, kite, windsurf sail, SUP, promenade run, trail, hike, beach walk, pool
  lanes, open-water buoys, boats, cycling road, gym, courts, pitches; `shareScene`, mapped by `SportMotif`). Its top
  row (sky) and bottom row (sea, sand, road or hills) are stretched to the image edges, so there are no seams. The style
  picks its light (`SceneLight`): the day under a high sun, Sunset under a low one, Night under the moon with stars and lamps (`ux-art.md` §7.7). Time of day takes the
  light of the hour, Match theme that of Sunset or Night (`ShareStyle.light`). With "Surf art" off, or for a sport without a scene, the generic
  backdrop above stays; its horizon is where the whole sun shows (`shareHorizon`).
- **Proportions** (px, for a panel of the usual height; `ShareLayout.kt`):

| Image | Map or route | Panel | Pill | Scene |
|---|---|---|---|---|
| Post, no map | – | 720–1168 | 1194–1302 | 0–720, 53 % of the height |
| Post with a map or route | 48–448 | 474–922 | 948–1056 | the 294 px under the pill, and beside it |
| Story, no map | – | 874–1358 | 1388–1496 | 0–874, the figure below the top safe zone |
| Story with a map or route | 310–750 | 780–1264 | 1294–1402 | under the pill, the figure above the last 160 px |

  A taller panel (Arabic letters, a title on two lines, joined sessions) takes its height from the scene or the map, never
  from the text or the pill. The attribution pill of a post is above the bottom margin of 48 px, inside the 4:5 image that
  a feed shows whole.

- **Behind the text** lies one plain colour: under the panel and the pill only the stretched ground (or, with a map, the
  sky) is drawn, so no foam, line or peak shines through under the text. The panel's inks keep at least 4.5:1 over any
  colour behind it (unit-tested). Around them the ground of the scene (sand, water, snow) runs on to the image's edges.
- **Local scenes and Surf mode (`ux-art.md` §7):** the scene matches where the activity started:
  tropical (default), cool coast, countryside, winter, mountains or desert for the land sports, an open sea or a
  lake with a far shore for the water sports. Winter means that snow usually lies there in that month (`ux-art.md` §7.2). Worked out on the phone from the start point, date and elevation against a built-in
  Natural Earth table (no permission, no network); no GPS keeps the tropical scene. When the scene is not the tropical
  one, a "Surf mode" switch under the style chips brings the surf scene back; the choice is remembered (Settings →
  Appearance → Surf mode) for later shares. The person can choose a city, a forest or a park instead (`ux-art.md` §7.8); the app never does.
- **Map card** (with GPS): 60 px corners (20 dp at the preview scale) and a 9 px white rim. Tiles come from the same OpenFreeMap style as the app
  via MapLibre `MapSnapshotter` (dark style for Night, light for the others). The track uses the activity color with a casing, as in
  `android/docs/design.md` §6. **Attribution "© OpenFreeMap © OpenMapTiles © OpenStreetMap" with "openstreetmap.org/copyright" on a second line is printed small on the map card** (required by the OSM and OpenMapTiles licences; the URL is the ODbL reference an image must print).
  The snapshot is taken at the height the card is laid out with, and the tracks are fitted into it whole, with room for
  their numbers and above the credit (`shareMapCamera`); in a card under 210 px, which many joined parts lead to, they stand beside it.
  - **One map per format** (`rememberShareMaps`): that of the chosen format is taken first and the other right after it, never both
    at once, so it is there before a swipe. A map is shown only for the format, height, map style and track it was taken for;
    the track is the one after "Hide start and end", so a trimmed card never gets the map of the whole track.
  - **Kept** are the maps of the shown card, at most four (two formats, light and dark map style; about 2 MB each), so a format or
    style seen before is there at once. Another track lets go of them, and so does closing the screen.
  - **While a map is missing** its frame has the colour of the map's land (`MapStyles.land`) with the track where it will stand, in
    the same size. Without map data there is no map credit.
  - **A map that fails** (offline, or no answer within 20 seconds) leaves the route alone. It is not tried again until the
    track or the height changes or "Map" is chosen again.
- **Route only:** no basemap. The track is drawn straight on the backdrop (activity color over a soft white halo). For wakesurf the wave numbers sit on amber discs. No street or coastline is visible, so the place can't be recognised.
- **Text panel:** frosted glass, white at 88% (Sunset) or `#0E1C26` at 84% (Night), with 54 px corners. It holds:
  - "SPORT · DAY DATE" as an overline with letter spacing; with "Show activity name" the activity's name instead of
    the sport
  - one **hero metric**, large (e.g. "8.04 km")
  - three secondary metrics, each label led by its metric icon (`android/docs/design.md` §10.1, 32 px mono in the
    secondary ink)
  - optionally the sweat line (mono coconut + "1,085 ml sweat"; on when "Surf art" is on).
  Ink is `#0B3550` on Sunset and `#F2F7F8` on Night: 12.3:1 and 14.0:1 on the glass. Secondary ink is ≥ 6.7:1.
- **Attribution pill** (also frosted, so it is legible over the waves): the app icon, "**Saltboard**", and under it "**Data from Garmin fenix 7
  Pro Solar**". The model comes from the FIT device (`ActivityRuns.device`). When it is unknown the line is plain "Data from Garmin", and for a non-Garmin device it is "Data via Garmin Connect" (the attribution rule in `AGENTS.md`). No Garmin logo. Text
  straight on the sea is unreadable, hence the pill.
  **Padding:** the pill is fully round (radius 54 px: 72 px icon + 18 px top and bottom). An 18 px start padding
  would put the icon's 20 px corner too close to the round end; the start padding is `18 + 72 / 2 − 20 = 34 px`, which puts
  the icon corner on a circle concentric with the pill's end, so the gap is 18 px all round, like the top and bottom
  (`pillIconStartPadding`, unit-tested; same in story and post). With "Show Saltboard" off the pill holds only the Garmin
  line (28 px, `ink`, 40 px sides, 18 px top and bottom), on the same frosted panel, so its contrast is the panel ink's
  (≥ 12:1).
- **Hero and secondary metrics per sport:**

| Sport | Hero | Secondary (default) |
|---|---|---|
| Wakesurf / water sports, with waves | waves | Longest wave, Fastest wave, Riding time (active time) |
| Water sports without waves | duration | Max speed, distance, Avg HR |
| Run, walk, hike | distance | Duration, Avg pace, Avg HR (hike: Elev. gain instead of HR) |
| Ride | distance | Duration, Avg speed, Elev. gain |
| Pool swim | distance | Duration, Avg pace /100 m or /100 yd, Intervals ("6 × 100 m", "6 × 100 yd"), in the pool's unit (`ux-units.md` §1) |
| Open water | distance | Duration, Avg pace /100 m or /100 yd, Avg HR, in the person's unit (`ux-units.md` §1) |
| Rowing (machine, water) | distance | Duration, Avg split (`2:05 /500 m`), Avg HR; never a pace per 100 m or per km |
| Strength, cardio | duration | Calories, Avg HR, Max HR |

  A number has one name on the image and on the strong card (`labelWith`): with waves the top speed is "Fastest wave"
  on both, as "Max speed" on the detail is the whole recording's. A label too long for its third gets smaller letters.

- **Scene composition** (`shareScenePlacement`, `ux-art.md` §7.6). A scene has a **core**, the figure with its gear (boat and
  rope, kite and lines, sail, wing, bike, net), and **parts** around it (sun or moon, lamps, palms, trees, buoys, summit flag).
  - **The core** is always whole, clear of the panel, the pill and the edges, and as large as fits, up to 4.6 px per scene
    unit without a map and 3.8 with one: a standing figure is about 15 % of the height of a post without a map. It
    stands in the middle, near the bottom of its space. With a map or route, a tall core (kite, sail) stands beside the
    pill, where there is more height, if that makes it at least a tenth larger.
  - **The sun** moves along the horizon to the nearest place where it is whole, clear of the core and not cut off by a hill
    or a peak, preferably not right above the figure's head. Its reflection stays under it. Without such a place there is
    no sun. **The high sun** and **the moon** follow the same rules, higher up, where no hill hides any of them; the high sun has half its radius of free sky around it.
  - **Lamps** come next. They move at most 26 units sideways, so that those in a row stay apart, or are left out. In an image
    without the moon and a lamp, the figure wears a headlamp.
  - **Props** (palms, trees, rocks, buoys) move sideways to the nearest free place,
    shrink to 70 % where they may, or are left out. None is cut by an edge, hidden under the panel or before the sun; only
    the fronds of a palm may run out of the picture. A prop that would cover more than a third of the width of another is
    left out.
  - **Clouds** come last and move sideways to the sky that is left, clear of hills, props, the core and the light of the sun, or are left out.
  - **Landmarks** (summit flag, the glass wall behind the padel player) stay in place: they are shown when there is room beside a core
    of at least 80 % of its size, under the pill or, if only there, beside it, or when they are whole anyway, else left
    out. The small trees of a row stay too, except those that something would cut.
  - The ground runs out of the picture on purpose: a court, a road, a wave, a mountain, the windows of the hall.

  `ShareScenePlacementTest` checks these rules for every sport × scene setting × Story/Post × map/no map, with a usual and a
  tall panel and with the pill on either side; `ShareSceneRenderTest` checks them against the rendered card, and
  `ShareSceneBottomRowRenderTest` that the panel lies on one plain colour.
- **Renders:** the QA screenshots job draws the real share image (the app's `ShareCard`) with synthetic data in any sport,
  format, style, background and scene (`share-image`, `android/docs/qa-screenshots.md` "Share image"). No renders are
  kept in the repository, because they would show an older image after the next change of the scenes.

### 3.3 Privacy

- **Hide start and end** (default on) trims 200 m of track from both ends, measured along the track. For activities shorter than 1 km it trims 10% at each end.
  This applies to map and route-only modes. The stats are not changed.
- **Show activity name** is off by default: Garmin's own names often hold the place ("Lagoon Bay Running"). Off, the image
  and the text handed to the chosen app (also the preview's TalkBack description) say the sport. Choices saved
  without this switch read as off.
- **Show place name** is off by default. When on, the overline adds the city from the activity summary (never coordinates).
- **The start time is not shown** (date only). The style "Time of day" says no more than day, low sun or night, and the scene never lets the
  place be read from it (`ux-art.md` §7.4). The file name is `saltboard-<sport>-<yyyy-mm-dd>.png`, with no place in it. The PNG
  carries **no metadata** (no EXIF, no GPS).
- **Nothing is uploaded.** The only network use is the map snapshot from the tile host the app already uses
  (`tiles.openfreemap.org`), one for each format, so no new host needs a review. If tiles fail
  (offline), the screen falls back to "Route only" and says so in a note under the Map buttons.

### 3.4 Implementation

- Render offscreen: Compose content of the target size drawn into a `GraphicsLayer` (`rememberGraphicsLayer()` → `toImageBitmap()`),
  encoded to PNG. The same composable is the preview.
- Write to `cacheDir/share/` and expose it through `FileProvider`. Send `ACTION_SEND`, `image/png`, `EXTRA_STREAM` + `ClipData` (for the
  chooser thumbnail) + `FLAG_GRANT_READ_URI_PERMISSION`. Delete old share files at the next share and at app start.
- "Save image": `MediaStore` → `Pictures/Saltboard` (no permission needed on API 29+). Show the snackbar "Saved to Photos".
- The Instagram-specific "add to story" intent needs a Facebook app ID, so it is not used. The system sheet lists Instagram anyway.
- Sharing hands a file to other apps, so run the **security-audit skill** on the PR (FileProvider paths, no metadata, cache cleanup).
- Accessibility: the Share screen follows `android/docs/design.md` §8. The chooser `ClipData` label carries a text summary ("Running, 8.04 km,
  1:07:33, Sunday 22 November") for apps that use it as alt text.

### 3.5 Joined sessions

Friends take turns behind the boat, so one outing is recorded as two or three activities. They can become one share
image. Nothing changes in Garmin Connect: the join exists in Saltboard only (ADR 0018).

- **The offer.** "Join 2 sessions" stands above the preview when the same sport was recorded again on the same local
  day and each session starts 0 to 60 minutes after the end (start + elapsed time) of the one before
  (`core/metric/outingOf`). Three in a row are one offer. Overlapping sessions (two devices) and missing times give none.
- **By hand.** "Add session" lists the other sessions of the sport that day with start, time and distance, whatever the
  gap. Only the same sport: the image names one sport, and its numbers mean the same in every part.
  An activity that Garmin answered with 404 is not offered, even while the day's saved list still has it.
- **Undo** appears after joining or separating and stays until the next change. It stands above the preview, far from
  "Share…". It takes back that one change: a join made on another screen meanwhile stays, and once a later change builds
  on it, Undo is gone.
- **Other screens** (3.6): the image follows a join or a separation made there, and sessions kept separate there are not
  offered here either.
- **Low screens:** in landscape or with a large font (`shareSessionsAbovePreview`) the offer, Undo and the line about a
  missing part are the first rows of the options, so the options keep room to scroll. Below an
  effective width of 340 dp (`CompactLayout.tileForm`) the button takes a full-width line under its sentence.
- **The day's list** is the request the activity detail makes (`activitiesIn` for that day): from the cache with the
  first image, then by the usual cache rules. The activity index holds no start times and is not needed.
- **The image** says the sport and "2 parts", with the date at the end of the line. Under the metrics a strip shows a bar
  per part and a dotted line per break, true to scale (a very short part or break stays visible; a break is never
  wider than the longest part), and under it each part's number, its value of the hero metric and its time. There is no
  clock time and no length of a break.
- **Totals** (`outingTotals`): waves, riding time, distance, duration, moving time, calories and climb are sums, and a sum
  exists only when every part has the value. Max speed, max heart rate and longest wave are the best of the parts;
  with waves, only parts with waves count for the speed. Average heart rate is weighted by duration, average speed is
  the whole distance over the whole moving time. The moving time can be chosen as a number of the image where it reads
  differently from the duration. The longest wave is a distance, "Riding time" the active time of the FIT
  files, as for one activity. There is no sweat line.
- **Tracks:** one per part in its own color and line style (solid, dashed, dotted, dash and dot; from the
  fifth part on the colors repeat, each with the next style) with its number at the start, so parts differ without color too; no line crosses a break. Numbers at the same spot move side by side. Run
  numbers are left out. "Hide start and end" trims every part at both its ends.
- **Sizes:** the strip makes the panel taller, so the map card is lower (`shareTopHeight`), but at least 280 px where the panel leaves
  that much: the scene gives way first. The pill stays above the story's bottom zone. On every image the panel and the pill take the height they need first (Arabic letters are
  taller, a long title takes two lines) and the map card or the empty slot gives way, so the attribution is always
  whole. A story without a map has room for a larger panel. More than four parts continue on a second row.
- **What only holds for some parts is left out:** the name (its switch is hidden then), the place and the watch model. One
  part from another maker makes the line "Data via Garmin Connect".
- **Every part loads on its own.** Until all are there the totals read "–", and "Save image" and "Share…" are disabled: an
  image is never shared with a part left out. A part that cannot be loaded (offline, 429; for water sports also when
  only its FIT file is missing) reads "Not loaded" on the preview, and a line above it names the part, with Retry.
- **A deleted activity** leaves its outing for good, but only on Garmin's 404 for that activity; a day's list without
  it makes the app ask.

### 3.6 Joined sessions in the list, on Today and in their own view

A join shows the same everywhere at once: every screen follows the one stored state. Counts, month headers, filters,
week, month and records keep counting Garmin's activities (a join changes none of them).

**The offer.** Under the newest session of an outing (the rule of 3.5) the Activities list has a quiet row: "2 wakesurf
sessions, 30 min apart", or "3 wakesurf sessions in a row", with **Keep separate** (a text button) and **Join**. It
stands on the page itself, between its two rows, tied to both by a dotted line in the sport's color from badge to badge; with an
activity of another sport between the two it is a card.
The same offer stands as a card under the strong card of the activity detail.

- "Keep separate" is remembered; these sessions are not offered again. A session that arrives later is offered with the
  one it follows. Separating joined sessions counts as keeping them separate.
- The day of the oldest loaded activity gets its offer once the next page is there, since that page can hold another
  session of the outing.
- For TalkBack the offer comes between its two rows: one stop for the sentence, one for each button. Below an effective
  width of 340 dp each button takes a line.
- **Join with…** in the menu of the activity detail joins with any other session of the sport that day, whatever the gap.
  The menu is there only when the phone knows such a session; no request is made to find one.

**The row.** Joined sessions are one row at the place of the newest: "Wakesurf, 2 parts" with the sums and the best
values, on the list (with a double badge) and on Today. While a part is not known there (on a later page, or deleted) the row counts and adds
up the others, so its number of parts always fits its numbers. A filter that hides one part does not make the row
smaller.

**The joined view** opens from the row and right after "Join", with "2 sessions joined, only in Saltboard" and Undo.
The bar is that of the main screens: the name, under it the date and the number of parts, and at the end the menu. The
attribution line under it names the device the parts share, and says how old the data is once it is out of date, or that
the phone is offline. From top to bottom:

1. The strong card (§1.0) with the double badge; a maximum names the part it comes from ("in part 2"). "Riding time" is the active
   time of the FIT files; the sum of the recordings is "Recorded". "Longest wave" is a distance; its time is in the table.
   "Fastest wave" is the top speed on a wave; the row in the list has Garmin's top speed, which can be the boat's, and so
   a part without a wave has none here.
2. **Whole / Part 1 / Part 2** as connected buttons, which stay under the top bar while the page scrolls. A choice changes the numbers and mutes the other parts on the map
   and the chart; the places of the numbers stay. "Details of part 1" opens that activity's own detail.
3. One map with every track, each with its color, line style and number at its start; no line crosses a break. The swatch
   of a part in the legends and the table (`PartSwatch`) shows whole dashes and dots of the same style, never a cut one.
4. The heart rate over the time of day, each part counted from its own start as on its detail, with a gap for each break
   that says how long it was. A break longer than the longest part is drawn as long as that part.
5. A table of the parts and the whole with units. The row "Moving", the time the average pace or speed counts, stands under
   "Recorded" when the moving time of the whole is known and reads differently from it; a part without a stop has its whole
   duration there. Where its columns do not fit (a large font, many parts), each number
   has a line of its own. TalkBack reads one row at a time.
6. The break and the time from start to finish.
7. **Share** in full width at the bottom opens the image of all parts.

- **Menu:** "Join with…" and "Separate sessions", which leads back to the screen before, with Undo there.
- **Every part loads on its own**: its row in the list at once, then its summary, its track and its file. Without a
  part's data (offline, 429) a card names the part, with Retry; what its list row does not know is "–", and so are the
  totals that need it.
- When Garmin has deleted all parts but one, that activity's own detail opens instead.
- A sum exists only when every part has the value, as in 3.5; clock times are each part's own local time, breaks are
  counted in UTC, so midnight and a change of time zone do not matter.

---

## 4. Tests and licences

- **Tests** (pure logic):
  - lap segmentation per sport, including the stub rule, the uniform-vs-mixed column choice and pool rest detection
  - computed per-km splits
  - comparison rounding (¼ / ½ / whole, the 0.5 floor, the 6-glyph cap)
  - track trimming (200 m, or 10% under 1 km)
  - share file naming

  Fixtures must be synthetic FIT files or JSON.
- **NOTICE / licences:** the icons and backdrop are our own art. The map card's OSM / OpenFreeMap attribution is already in the
  licences screen through the map. Nothing new to add unless a library is introduced for PNG encoding (none is needed).

---

## 5. Activity charts and time in heart-rate zones

The Personal API has no
per-second streams and no zones, so everything here comes from the activity's FIT file,
through the same pipeline as laps (parsed once, cached as JSON with the laps, `ActivityRuns.FORMAT_VERSION` 7).

### 5.1 Which charts each sport gets

One card per chart, below the map. **Open** charts first, then the time in zones, then the
**folded** charts (a folded card is just its header: title, summary line and a chevron; tap to open; the state
survives rotation). X axis: distance from the start (km or mi) when the file has a distance, else minutes.

| Sport (`LapSport`) | Open | Folded |
|---|---|---|
| Run, trail run | Pace, Heart rate (trail run: Elevation open too) | Elevation, Cadence (spm) |
| Treadmill, indoor run | Pace, Heart rate | Cadence (no elevation) |
| Walk | Pace, Heart rate | Elevation, Cadence (spm) |
| Hike, mountaineering | Elevation, Heart rate | Pace, Cadence (spm) |
| Ride (outdoor) | Speed, Heart rate | Elevation, Cadence (rpm) |
| Indoor / virtual ride | Speed, Heart rate | Cadence (rpm) |
| Wakesurf and other water sports, swims, anything else | Heart rate and Speed (details-based, with a band per wave) | — |

- For water sports the FIT stream only **stands in** when the activity details have no heart-rate or speed series
  (or Garmin has no details at all, #225); their charts stay time-based with the bands of the waves (§7). The windows of a chosen wave or lap and the bands then come from the same stream.
- Where a FIT chart has the same metric, the older details-based Heart rate / Speed card is not shown (no duplicates).
- Elevation is **left out** when the elevation is unreliable (§2.1); one quiet line says "No elevation chart: the
  watch recorded invalid altitude." Stretches of invalid altitude are already dropped from the stream otherwise.
- A chart with fewer than 2 points, or only zeros, is not shown (never a "—" placeholder).

### 5.2 Cleaning the stream (pure functions, unit-tested)

1. **Pauses**: FIT `event` timer stop → next start; records inside are dropped. Gaps of more than 10 s without records
   (auto pause, lost signal) also break the line on a time axis; on a distance axis a pause has no width.
2. **Speed**: the watch's own `enhanced_speed`/`speed`, else distance change per second. Above 45 m/s is dropped.
   **GPS spikes**: Hampel filter on the 1 s speed (±5 s window; a value more than 3 robust deviations *and* more than
   1 m/s from the window median is replaced by the median), so a real sprint stays.
3. **Resampling**: points of `ceil(duration / 500)` seconds (1 s up to ~8 min, 15 s for 2 h): at most 500 points,
   mean of each value in the bucket, distance = the bucket's last.
4. **Smoothing** (centred moving average, never across a pause or into a missing value): speed ±10 s, altitude ±5 s,
   cadence ±5 s. Heart rate is not smoothed.
5. **Pace**: only while moving (on foot ≥ 0.4 m/s, on a bike ≥ 1 m/s). The axis covers the 2nd–98th percentile and
   values outside are drawn on its edge, so a few slow seconds at a crossing don't squash the chart. Ticks are clean
   steps (5, 10, 15, 20, 30, 45 s, 1, 1:30, 2, 5, 10 min). The axis is **inverted**: faster is higher.
   The average pace of a lap is the pace of the average speed, not the average of paces. The whole activity names its one
   average pace or speed (`health.md` §5), the same as its stats.
6. **Cadence**: FIT `cadence` + `fractional_cadence`; on foot ×2 to steps per minute (the FIT value counts
   one foot), on a bike rpm. Zero cadence (standing) is no value.
7. **Units** follow the units setting (`ux-units.md`): km or mi, /km or /mi, km/h or mph, m or ft.

### 5.3 Chart look and interaction

- `SaltboardLineChart` (`core/ui/chart`), 200 dp, the activity color, 2 dp line; area fill only for heart rate and elevation.
  Right-hand Y axis with 3 or 4 gridlines at round steps (`roundTicks`: 100, 125, 150 bpm, never 50, 130, 210); a pace has
  the clean steps of §5.2. X labels at clean values with the unit on the last ("3 km", "40 min"), in hours from four hours
  on ("26 h").
- **Lap boundaries**: every other lap (2nd, 4th, …) is shaded with the activity color at 8 % across the chart height
  (no vertical lines, `design.md` §5), with the note "Shaded bands: every other lap". Computed splits count as laps.
- Tap or drag: the usual marker and tooltip ("2.40 km · 5:31 /km"); TalkBack "Previous/Next point" actions.
- **Header summary line** (also on folded cards): "Avg 5:32 /km · fastest 4:58 · slowest 6:40" for pace,
  "Avg 158 bpm · low 112 · high 181" for the others.

### 5.4 Time in heart-rate zones

- **Zones**, never invented: (1) the session's FIT `time_in_zone` (`hr_zone_high_boundary`, zones 0–5 tops); else
  (2) the `hr_zone` messages; else (3) default zones — 50/60/70/80/90 % of the max heart rate from
  `time_in_zone`, `zones_target` or `user_profile` (in that order). No zones and no max heart rate, or no heart rate:
  no card.
- **Times**: the watch's own `time_in_hr_zone` totals when present, else
  counted from the 1 s records, timer time only (pauses and gaps over 10 s count nothing).
- **Card** "Time in heart rate zones", placed after the open charts. Subtitle: "Your watch's zones" or "Default
  zones from max heart rate 190 bpm", plus "Counted from the heart rate records" when the times are not the watch's,
  plus the water caveat for water sports. Then a column chart of minutes per zone (Z1…Z5, the activity color as an
  ordered ramp 35/50/65/82/100 %, so zones differ by position and label, not only by colour), then one row per zone
  from Z5 down: "Zone 4 · 160–174 bpm · 12:30 · 28 %". Time below zone 1 is a note when it is a minute or more.
- For water sports (wakesurf, SUP, swims) the card is the only addition.

### 5.5 Lap scope

Selecting a lap or split (§2.3) shows its window of the same charts, x from 0, without lap shading, and the zone
times **counted from the chart points of that lap** (the watch writes totals only for the session). Waves
keep their own charts; the zones card is shown for the whole session only.

### 5.6 Accessibility

- Each chart has one summary: "Pace over distance. Average 5:32 per kilometer, fastest 4:58 per kilometer, slowest
  6:40 per kilometer." (+ "Shaded bands mark every other lap."), with the scrub actions of `core/ui/chart`.
- The fold header is one button with "Show chart"/"Hide chart" and the state "Expanded"/"Collapsed"; ≥ 56 dp tall.
  TalkBack reads its title only while the chart is open, as the chart says the numbers, and all of them in words while
  it is folded.
- The zones chart: "Minutes in each heart rate zone. Most time in zone 3, 12 minutes."; each zone row is one node:
  "Zone 4, 160 to 174 beats per minute, 12 minutes, 28 percent".

### 5.7 Tests

- **Tests** (synthetic FIT `fit_run_charts_synthetic.zip` from `fixtures/fit/make_synthetic_fit.py run_charts`, and
  made-up values): pauses from timer events, spike removal, resampling, smoothing, raw speed fallback, the parser's
  array fields, zones from `time_in_zone` / `hr_zone` / default %max, counting with pauses, chart plans per sport,
  units, lap bands, the lap scope, pace ticks and clamping, hidden elevation.

## 6. Calories breakdown

Active and resting calories read as **parts of** the total, never as two equal tiles that look like a sum.

One tile **spans the last row** of the stats grid (3 columns, or 2 at `fontScale > 1.3`). It replaces both the Calories and the Active calories tiles.

```text
┌ stats card ──────────────────────────────────┐
│ 1:12:04     6.4 km      31 km/h              │
│ Duration    Distance    Max speed            │
│ 523 kcal                                     │ titleLarge.metricNumber + labelMedium unit
│ Calories                                     │ labelMedium, onSurfaceVariant
│ ██████████████████████████████████████ ▒▒▒   │ stacked bar
│ ■ 487 active                  ■ 36 resting   │ legend
└──────────────────────────────────────────────┘
```

- **Number and label:** identical to `StatTile` (`tnum`, unit `labelMedium` `onSurfaceVariant`, baseline-aligned, 4 dp to the label). The total is the only hero.
- **Bar:** 8 dp high, full tile width, two segments with a 2 dp gap. Each segment has fully rounded corners (4 dp), and resting is at least 4 dp wide. 8 dp from label to bar, 4 dp from bar to legend.
  - Active: the **activity color** (`android/docs/design.md` §2.1).
  - Resting: `outlineVariant`. Not `outline`, which is almost the same as the "Other" color `#5A6461`.
- **Legend:** `labelMedium`. Numbers are `onSurface` with `tnum`, and words are `onSurfaceVariant`. Each entry starts with an 8 dp swatch (2 dp corners) in its segment color. Active sits at the start and resting at the end, under its segment. A `FlowRow` with 16 dp spacing wraps it at 200%. Words carry the meaning, not color.
- **Copy:** label "Calories". Legend "487 active", "36 resting", with no unit.
- **TalkBack:** one merged node, with the bar excluded (`clearAndSetSemantics`). It reads "Calories, 523 kilocalories: 487 active, 36 resting".
- **Arithmetic:** active = round(total) − round(resting), so the parts always add up to the displayed total.

### 6.1 Edge cases

A plain 1/3 tile "523 kcal Calories", no bar, still last, when:

- Resting is missing or 0.
- Active ≤ 0 or resting > total. `activeCalories()` must return null instead of coercing to 0.
- Total missing or ≤ 0: no tile at all.

### 6.2 Placement

Always **last** in the card of the other numbers (§1.2.1), for every type. Where the calories stand on the strong card
(strength, indoor cardio), the breakdown stays here: its parts are what the strong card does not say.

Today shows the day's total the same way on its own card (`ux-home.md` §5.4).

## 7. Waves: session vs one wave

A water sport whose FIT file holds `split` messages of its active segments has **waves**: the strong card, the chips, the card
and the share image all call them so. The word "runs" would read as jogging beside other sports.

### 7.1 One choice for the whole screen

The chips of §2.3: "Session", then 1 to n, the longest wave with a star. The screen opens on **Session**. With one
wave there are no chips. There is no swipe between waves, because charts own horizontal drags, and system back leaves
the screen: the ✕ of the chosen chip and the first chip are the way back.

### 7.2 What wave N changes

| Element | Session | Wave N |
|---|---|---|
| Strong card | waves, "Riding time", longest wave, fastest wave | "Wave 3 of 5 · Longest", its time of day, distance, duration, speeds, heart rate |
| Map | grey transit + all waves, numbered markers | **only wave N**, in the activity color, with its start dot and end flag |
| Camera | fit whole track above the credit | fit wave N, same padding |
| Calories | full-width breakdown (§6) | **plain tile, total only** ("7 kcal", `split.total_calories`) |
| HR/speed charts | whole session, with waves as 12% activity-color bands | the wave's window only, x-axis from 0:00 |
| Waves card | list | list, row N marked |

- **Calories:** splits have no BMR value, so show no breakdown and no estimate.
- **Heart rate of a wave:** avg and max come from FIT `record.heart_rate` within [start, end]. They keep the water-HR caveat. Missing values hide the tile.
- **Transit** appears only with the whole session: the grey line on the map and the gaps between chart bands.
- **A wave without GPS:** keep the session map and add the note "No GPS for this wave".

### 7.3 The list

One row per wave with its number, distance, time and speeds, the longest one named; more than 12 are folded as in §2.5.
The rows are read, not tapped. The count, the longest and the fastest wave stand on the strong card, not here again.

### 7.4 TalkBack

Chips read "Whole session" / "Wave 3, Longest" with the "Selected" state. The strong card announces a choice
(`liveRegion = Polite`: "Wave 3 of 5, Longest. Stats show this selection only."). Map: "Map of the whole session" / "Map of
wave 3".
