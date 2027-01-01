# Units setting (metric / imperial, 12/24-hour time)

Platform-neutral spec. Garmin's Personal API is always metric (meters, m/s, kg, ml, °C); Saltboard
converts only for display, in one units layer, so every screen shows the same numbers.

## 1. Two systems

| Quantity | Metric | Imperial | Rounding |
|---|---|---|---|
| Distance | km, below 1 km whole m | mi, below 0.1 mi (161 m) whole ft | 1 decimal (2 in activity stats, laps and the share image); none from 100 up |
| Pace | m:ss /km | m:ss /mi | whole seconds |
| Speed | km/h | mph | 1 decimal |
| Weight | kg | lb | 1 decimal |
| Volume (sweat loss) | ml | US fl oz | whole ml; fl oz 1 decimal below 100, whole above |
| Temperature (water) | °C | °F | whole degrees |
| Elevation, stride, short lengths | m | ft | whole (stride 2 decimals) |

Exact factors: 1 mi = 1,609.344 m, 1 yd = 0.9144 m, 1 ft = 0.3048 m, 1 lb = 0.45359237 kg, 1 US fl oz = 29.5735295625 ml,
°F = °C × 9/5 + 32.

Not converted: steps, kcal, bpm, ms, %, minutes, scores, VO2max (ml/kg/min is the unit Garmin and the
literature use in every country). The **rowing split** (pace /500 m) and the distances of rowing laps stay in
meters: rowers and rowing machines measure in meters in every country.

**Open-water swims follow the person.** Metric: whole meters at any length ("1,500 m", "3,800 m"), the way swimmers
name their distances, and pace /100 m. Imperial: whole yards below one mile ("1,640 yd") and miles from there on
("1.15 mi"; one decimal in the list and on Today), with pace /100 yd at every length. Someone who trains in yards
compares paces per 100 yd, and swims races of a mile and more in open water; meters are the unit of neither. The lap
distances, "Auto lap every 547 yd" and what screen readers say are in the same units.

**Pool swims follow the pool**, never this setting: pool length ("Pool 25 m", "Pool 25 yd"), swim distance, pace
(/100 m or /100 yd), intervals ("6 × 100 yd") and stroke distance are in the unit Garmin recorded for the pool. The
pace is converted, not only relabelled: 100 yd = 91.44 m, so 1:49 /100 m is 1:40 /100 yd.

- **Source**: `pool_length_unit` (field 46, type `display_measure`: 0 metric, 1 statute) of the FIT file's `session`
  message, in Garmin's FIT profile; `pool_length` (field 44) itself is always in meters. A file without the unit means
  meters: it is never guessed from the length.
- **Where**: the activity detail (stats, laps, lengths, lap chart), the share image and what screen readers say
  ("1:40 per 100 yards").
- **Meters in the rows** of the Activities list and Today, because no
  known field of the list response carries the pool's unit (the reference responses hold no pool swim) and the app
  does not download a FIT file for a row.
- **Until the FIT file is read** (the first time an activity is opened), and when Garmin has none, the detail shows
  meters. The file then changes the values in place, in the same tiles; the parsed file is cached and read
  before a pool swim is first drawn, so the next visit opens in yards. The share image reads the file before it draws.

## 2. Default

Until the user chooses, the default comes from the phone's region (the country of the first entry of the phone's
own language list; a language chosen for the app does not change it, so a US phone with Saltboard in Polish keeps
Imperial, `ux-i18n.md` §3.1):

- **Imperial**: United States (US), Liberia (LR), Myanmar (MM).
- **Metric**: everywhere else.
- **United Kingdom**: metric. The UK mixes miles on roads and stones for body weight with metric for everything
  else (°C, ml, gym weights, race distances such as 5K and 10K). Neither preset matches the mix and metric
  matches more of it; UK users who think in miles switch to Imperial. A "UK" preset (mi + st/lb + °C) is
  possible later and needs no change to the layer below.

The default follows region changes until the user picks a system; the choice is then stored (DataStore
key `units` = `metric` | `imperial`). It is not a secret and
survives sign-out; "Reset to defaults" removes it.

## 3. Where it is chosen

- **Login**: a small "Units [Metric | Imperial]" connected toggle under the sign-in buttons, preselected from
  the region default. A tap is stored at once, so the first screen after sign-in already uses it.
- **Settings → Units**: "Measurement system", hint "Distance, pace, speed, weight, volume, temperature and
  elevation", the same toggle. Applied at once on every screen, no restart, no reload from Garmin.
- Screen readers: each button is a radio button read with its examples ("Metric, km, kg, ml, °C").

## 4. One units layer

- Every measured value is converted and labelled in one place (Android: `core/units/UnitSystem.kt` for the
  conversions, `core/ui/Format` for numbers and symbols, `core/ui/UnitsText.kt` for spoken units). Screens,
  models and charts never multiply by 3.6 or 1,000 or append unit symbols themselves.
- **Screen readers** never get symbols: "6.4 kilometers", "1 mile", "5:32 per mile", "77.2 fluid ounces",
  "82 degrees Fahrenheit", "154 beats per minute" (`spokenBpm`), "8 minutes 32 seconds" (`spokenActivityDuration`; stats tiles,
  Today's distance and weight, totals lines, activity rows, lap and run rows, chart
  descriptions, metric detail, vitals tiles).
- **Charts**: the values are converted before drawing, so axes, tooltips, min/avg/max and reference lines are in
  the chosen units (activity speed chart in km/h or mph, metric detail distance in km or mi and weight in kg or
  lb, lap chart in s/km or s/mi). Unit-less reference lines stay as they are (10,000 steps, 150 intensity
  minutes, 7 h sleep).
- **Laps**: computed splits are per km or per **mile** (both are computed when the activity file is parsed, so a
  change of units needs no new download); "Auto lap every 1 mi", columns "mi", "Pace /mi", "mph"; ascent and
  descent in ft.
- **Swims** have one function for every distance (`swimDistance`, `rowDistance` for the rows) and one for the unit of
  the pace (`PaceLength.of`), so the list, Today, the detail, its laps, the joined view and the shared image agree (§1).
  Totals over several activities are km or mi like those of any sport.
- **Comparisons** keep their count: a palm is 25 m ≈ 82 ft, an Olympic pool is 50 m in both systems. The sweat loss tile shows ml or fl oz with no coconut count.
- **Share image** follows the setting at the time it is made (distance, pace, speed, elevation, sweat line); a pool
  swim follows its pool (§1).

## 5. Tests

Unit tests cover the conversions and region defaults, every formatter in both systems (including the
sweat volume, palm and pool sizes), activity stats, laps and mile splits, the share image metrics, the activity list
key metric, the metric-detail history conversion and the activity detail rebuilding its stats when the setting
changes. Pool swims: the unit read from a yard and a meter pool's file, a missing unit, and the detail
before its file is loaded. Open water: both systems, the mile and the yard before it, and that the row, the detail and
the share image agree (`SwimDistanceTest`).

## 6. Time format (12/24-hour)

Every time of day in the app (Home's sleep header and Tonight window, the Sleep detail's "Bedtime · Wake" line and
Sleep Coach card, Day-chart axes, tooltips and events, activity start times in Today's rows, the Activities list
and the activity header, the time of a lap or wave on the strong card, "updated at" and "tries again later" notes, the build
time in Settings) follows one setting:

- **Time format: System | 12-hour | 24-hour**, default **System** = the phone's own 12/24-hour setting, re-read
  whenever the app comes back to the foreground, so a change in the system settings applies without a restart.
  12-hour and 24-hour override the phone for Saltboard only. Stored like the units (DataStore key
  `clock_format` = `system` | `12h` | `24h`); not a secret, survives sign-out; "Reset to defaults" removes it.
- **Where:** Login, a "Time [System | 12-hour | 24-hour]" connected toggle under the units toggle, System
  preselected and stored on tap; **Settings → Units**, "Time format" under "Measurement system", hint "Bedtime,
  wake-up and start times. System follows the phone's setting." Screen readers: each button is a radio button
  read with the title and an example in that format ("Time format, 12-hour, for example 1:05 PM"; System gives the phone's current form).
- **Locale-aware:** the formatting locale (`ux-i18n.md` §3.1: the shown language with the phone's region) decides
  separators, padding and where the AM/PM marker
  goes (`13.05` in Finnish, `1:05 pm` in British English, `오후 1:05` in Korean, `ප.ව. 1.05` in Sinhala); the setting only switches
  the hour cycle (as Android's `DateFormat.getTimeFormat` does).
- **Windows** share one marker when both ends are in the same half of the day (`1:00–1:20 AM`), on the side
  where the locale writes it (`오전 1:00–1:20`); otherwise both ends carry it (`11:40 PM–12:20 AM`).
- **Compact chart axes** drop the minutes: `13` (24-hour) or `1 PM` (12-hour); tooltips and event rows show the
  full time to the minute. Overnight axes wrap onto the clock (24 → `12 AM` / `0`).
- **Not affected:** durations (`7h 27m`, `1:12:04`), paces and dates.
- Tests (Android `TimeFormatTest`, `ClockFormatTest`, `AppPreferencesTest`, `ActivityRowTimeTest`,
  `RunScopeClockTextTest`): resolution of the three choices against both phone settings, persistence, every
  clock formatter in both modes and several locales, and the Today row and lap-span mappings.
