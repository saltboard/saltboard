# QA screenshots

The **QA screenshots** workflow (`.github/workflows/qa-screenshots.yml`) renders a screen of the app with synthetic
data, in a chosen state, with chosen app settings and phone settings, or [several such sets](#several-sets-in-one-run)
in one run, and uploads the images (lossless WebP) as a zip artifact. It saves the manual work of checking a screen in many languages,
font sizes and settings on a phone, and it never needs the owner's own data: everything shown is made up.

A new screen of the job also gets a [spoken transcript](spoken-transcripts.md), what TalkBack reads on it
(`SpokenCasesTest`).

It never runs on its own: the owner (or an agent through the REST API) starts it when needed. The rendering itself is
a callable workflow, `.github/workflows/qa-render.yml` ([below](#the-callable-render-qa-renderyml)), which the QA
media repository calls for its evidence ([Destinations](#destinations)).

## Running it

**Actions tab** → **QA screenshots** → **Run workflow**, choose the branch or tag to render under **Use workflow
from** and the inputs, **Run workflow**.

Through the REST API (the workflow file has to be on `main` for GitHub to accept a dispatch):

```sh
gh api -X POST repos/saltboard/saltboard/actions/workflows/qa-screenshots.yml/dispatches \
  -f ref=main -f 'inputs[screen]=week' -f 'inputs[languages]=en, ar' \
  -f 'inputs[system]=font_scale=1.0,2.0 screen=360x800 theme=light,dark'
```

### Inputs

| Input | What | Default |
|---|---|---|
| `screen` | The screen: `today`, `week` and `month` (Trends with that length), `day` (yesterday, pushed from the Month calendar), `activities`, `activities-filtered` (the Activities list as the sports of Trends open it: the type group of the newest activity in that activity's week, Monday to Sunday), `me` (Me, with the activity index that Activities leaves on the phone), `all-metrics` (the list of all metrics, pushed from Me), `activity-detail` (the newest activity), `activity-detail-lap-<n>` (the same with lap 1 to 4 selected, below), `activity-map` (its full-screen map, turned, [below](#data-sets)), `joined-session` (the newest sessions as one, with `share_parts`; [Joined sessions](#data-sets)), `metric-<metric>` (the metric detail of today, at its default range), `metric-vo2-max-all` (VO2max of all years: the All range), `metric-body-battery-yesterday` (Body Battery of a day that is over), `metric-weight-d7` (the weight on 7D), `metric-weight-body-fat` (the Weight detail with body fat chosen in its switch; the window has to reach the History card, so at 200 % font a tall one), `metric-intensity-<range>` and `metric-calories-<range>` with `d7`, `d90` or `y1` (the two metrics in two parts on that range), `metric-calories-active`, `metric-calories-d7-active`, `metric-calories-d90-active` and `metric-calories-y1-active` (the active calories alone), `share-screen` (the Share screen of the newest activity), `share-image` (the share image alone, at its real size; [Share image](#share-image)), `arrange-today` (the page that moves and hides the cards of Today), `settings`, `settings-replace-key`, `settings-clear`, `settings-reset` and `settings-log-out` (the settings with that question open, [below](#data-sets)), `language`, `licences`, `licence-text` (the full text of the Apache License 2.0), `login`, `developer-options`, `network-log`, `network-log-entry` (the developer options and their network log with synthetic entries, below) | `today` |
| `data_set` | A synthetic data set (below) | `typical-day` |
| `state` | `loaded`, `loading`, `failed`, `offline`, `429`, `cold-start`, `after-midnight`, `old`, `refresh-failed`, `refresh-429` (below) | `loaded` |
| `app_settings` | App settings as `key=value`, separated by commas or spaces, e.g. `use_translucent_bars=off, use_smooth_corners=off, units=imperial, clock_format=24h, surf_mode=on, show_weight=off`; on `share-image` and `share-screen` also the `share_*` choices ([Share image](#share-image)); on `today`, `activities`, `joined-session`, `login` and `settings-replace-key` also `share_parts` ([Joined sessions](#data-sets)); for the two maps of the README `activity_place=town` ([The invented town](#the-invented-town)) | none (the app's defaults) |
| `languages` | `all` (every shipped language), or a list of `en`, `pl`, `ar`, `ru`, `de`, `es`, `fr`, `zh-Hans`, `zh-Hant`, `ja`, `pt-BR`, `pt-PT`, `in`, `it`, `nl`, `ko`, `si`, `ta` and the pseudo-locales `en-XA`, `ar-XB`. Right to left follows the language. | `all` |
| `system` | Phone settings as `key=value` items separated by spaces or `;`; a value may be a comma list (below) | `font_scale=1.0 screen=411x914 density=xxhdpi theme=light` |
| `seed` | Varies the synthetic values: empty (the values the date gives), `random` (the job picks a seed and records it) or a number from `0` to `999999999` (that seed again); [Seed and values](#seed-and-values) | empty |
| `values` | Explicit values as `key=value` items separated by commas or spaces, e.g. `steps=123456, resting_hr=38, sleep_score=0`; [Seed and values](#seed-and-values) | none |
| `scroll_to` | Where the screen is scrolled before the capture, a comma list with one screenshot per position: `top`, `end`, an offset in dp (`1800`) or a card key (`weight`, `sleep`); [Scroll positions](#scroll-positions) | `top` |
| `sets` | Several sets of the inputs above in one run, as a JSON list; [Several sets in one run](#several-sets-in-one-run) | one set, the inputs above |

**App settings** are checked against the real preference keys of `AppPreferences` (read from the class, so every
current and future setting works, experimental ones such as `use_translucent_bars` and `use_smooth_corners` (smooth
corners, design.md §2.3) included): booleans take `on`/`off`
(or `true`/`false`), `units` takes `metric`/`imperial`, `clock_format` `system`/`12h`/`24h`, `color_style` `calm`/`vivid`, `theme` `system`/`light`/`dark`, `last_tab` a tab name, `trends_length`
`Week`/`Month` (the `screen` input decides both). `today_order` and `today_hidden` take the ids of Today's movable cards (`body-battery`,
`intensity`, `calories`, `sleep`, `vitals`, `hr`, `bb-stress`, `spo2`, `vo2-max`), joined with dots and each once:
`today_order=sleep.vitals.calories`, or `today_hidden=all`. A card that is not in `today_order` stands after the one it follows by default.
Publish evidence takes values of at most 64 characters, so an order there leaves one card out.
An unknown key or a wrong value fails the run with a message that lists every key and its type, and suggests the
closest key (`translucent_bars` → `use_translucent_bars`). Without `units`, the units follow the language's region (English
is shown with a US region, so imperial). A key that is not given keeps the app's default, so the bars are the
translucent ones unless `use_translucent_bars=off`, corners are smooth unless `use_smooth_corners=off`, and the colours are the
calm ones unless `color_style=vivid` (`design.md` §2.1). `share-image` takes no `color_style`: the image is the same in both.

`theme=light` or `theme=dark` wins over the `theme` of `system`, as the choice in the app wins over the phone: the images are in
that theme and named after it, one for each even with `theme=light,dark` in `system`. `share-image` takes the theme only from
`system`; `share-screen` takes both.

`show_profile_picture=on` shows a made-up profile picture (`SyntheticPicture`: four plain fields in two colours) in the top bar
of Me, on the Me tab and in Settings; without it, and with `empty-account`, whose missing activities name no picture, the
glyph stands there. Nothing is loaded in either case.

**Phone settings** (`system`):

| Key | Values |
|---|---|
| `font_scale` | 0.85 to 2.0 (2.0 = 200 %), a list makes one screenshot each |
| `screen` | window size `WIDTHxHEIGHT` in dp, e.g. `320x640`, `360x800`, `411x914`, `600x960`, `840x1200` (tablet); a list |
| `density` | `mdpi`, `hdpi`, `xhdpi`, `xxhdpi`, `xxxhdpi` (one); the image is the window size times the density |
| `theme` | `light`, `dark`, or both; the app setting `theme` wins over it |
| `battery_saver` | `on`/`off`: Battery Saver, which the translucent bars look reads (opaque bars without blur) |
| `reduce_transparency` | `on`/`off`: the "Reduce transparency" accessibility setting, also read by the translucent bars look |
| `time` | the time of day, four digits from `0000` to `2359` (one), e.g. `0630`; without it 15:42 ([Time](#time)). It is not in the file name, so several times are [several sets](#several-sets-in-one-run) |
| `date` | the day the screens show, `YYYY-MM-DD` (one), from `2017-01-01` to the day of the run in UTC, e.g. `2026-12-29`; without it the day of the run ([Time](#time)). It is not in the file name either; the run summary shows it in `system` |
| `contrast` | `standard`, `medium` or `high` (one): the system's contrast. From `medium` on the app gives cards a border and stronger quiet text and grid lines ([`design.md`](design.md) §2.1), and the translucent bars are opaque. It is not in the file name, so both looks of a screen are [two sets](#several-sets-in-one-run) |

Every combination of language × font scale × window × theme × share choice × scroll position is one screenshot; a run
makes at most 200 (Publish evidence takes at most 70).

### Several sets in one run

Preparing the build takes most of a run, whatever it renders. So a run that has more to show than one screen, state or
combination takes `sets`: a JSON list of 1 to 9 objects of strings. Each object is a set and names only the inputs in
which it differs; everything else comes from the run's other inputs, and `""` is the render's default. This run renders
Today in two languages, Week in the same two, and the skeletons of Today in English:

```sh
gh api -X POST repos/saltboard/saltboard/actions/workflows/qa-screenshots.yml/dispatches \
  -f ref=main -f 'inputs[languages]=en, ar' \
  -f 'inputs[sets]=[{}, {"screen":"week"}, {"state":"loading","languages":"en"}]'
```

- A set can name `screen`, `data_set`, `state`, `app_settings`, `languages`, `system`, `seed`, `values` and `scroll_to`.
  A named input replaces the shared one as a whole: `"system":"theme=dark"` has the default window, not the shared one.
- A name that appears twice in a set, or a control character, refuses the run before the build is prepared.
- Each set is checked like a run of its own, and a message names it (`Set 2: Unknown screen …`). One bad set or one
  image that fails fails the run, which then uploads no images.
- With two or more sets, a file name starts with its set (`set2_week_typical-day_…`), because two sets may differ only
  in what a name does not show, such as `app_settings`. The limit of images counts all sets together.
- `seed=random` is one of the run's other inputs, not of a set: every set then shares the number.

### Data sets

All values are computed from the date and the seed, relative to the day of the run (or `date`), so the screens always show recent
data; the same day and seed always give the same numbers ([Seed and values](#seed-and-values)). The app shows 15:42 (or `time`) of
that day (or of the day a data set is about), whenever the job runs ([Time](#time)). Nothing comes from a real person: no names, no places, no real GPS tracks (the
synthetic FIT files' tracks are made up), and activity ids are small made-up numbers.

| Data set | What it shows |
|---|---|
| `typical-day` | Three years of everyday data; an activity every other day (run, walk, wakesurf, pool swim, strength, hike, indoor rowing), today's included |
| `empty-account` | A signed-in account without any data |
| `nine-days` | An account of nine full days and today: the usual is still being learned; no VO2max, no fitness age, no HRV status |
| `three-weeks` | An account of 20 nights: a usual and the first VO2max estimates; no fitness age and no HRV status yet |
| `five-months` | Five months of typical data: Me compares the last weeks, but has too few own months |
| `one-year` | One year of typical data |
| `fourteen-months` | Fourteen months of typical data: 13 own months on Me |
| `changing-months` | 36 completed months in which the last weeks differ from the time before: on Me every group of "Over the last months" (VO2max and fitness age better, steps higher, intensity minutes and sleep lower, resting heart rate steady, HRV balanced on some days), both rows of "Below the reference" and 36 own months |
| `first-day-of-week` | Typical data seen on the Monday of the current week: on Trends no completed day of the week yet, so today's own numbers and no comparison |
| `six-row-month` | Typical data seen on the last day of the latest month whose calendar has six rows |
| `days-without-watch` | Typical data without a Tuesday and a Wednesday in every week: gaps in every chart |
| `unknown-parts` | Typical data in which every week has, besides three usual days, one of each: totals without their parts, moderate minutes alone, vigorous minutes alone (both with calories at rest alone), and no intensity minutes with active calories but no total; for `metric-calories…` and `metric-intensity…`, and for `week`, whose Intensity tile has no vigorous minutes once the Friday, the day of totals without parts, is over (`date=2026-12-26`; `values=intensity_vigorous=0` with `typical-day` is the known zero) |
| `no-step-goal` | Typical data of a person without a step goal: no goal line, days at goal or legend for them |
| `changing-step-goals` | Typical data with another step goal every day: on `week` a goal line with steps, on `week` and `month` a legend without a number |
| `no-floors` | Typical data of a watch without a barometer: no "Floors" among the own months |
| `no-hrv` | Typical data of a watch that does not measure the HRV |
| `no-spo2` | Typical data of a watch that does not measure the blood oxygen: no such row on `today`, and a note for it on `arrange-today` |
| `no-vo2max` | Typical data of a watch that does not estimate VO2max |
| `partly-loaded-period` | Typical data, but the sleep and HRV requests are not cached and never answer: those cards keep loading while the others show. With `offline` they fail with no connection, so those cards show their own "Couldn't load" while the others show the cached data |
| `vo2max-older-than-60-days` | The last VO2max estimate is 75 days old |
| `vo2max-six-years` | VO2max estimates since 1 March five calendar years back, about 45 a year at uneven distances, rising by about 6 with ups and downs, and four cycling estimates two and a half years back only. With `metric-vo2-max-all`, and on `me`: the three usual years and "Show earlier"; with the app setting `vo2_history_from=2015-01-01` (how far back the history was read, any day more than a year before the first estimate): all six years, "First estimate found" and "Show earlier"; with `vo2_history_from=2011-12-01`: the same at the end of the search, without the button |
| `vo2max-uneven-years` | VO2max estimates in four calendar years: only 1 to 21 December of the first, January to March and November to December of the second, the whole third and this year up to today. With `metric-vo2-max-all`, and on `me`: a line ends with its estimates; with the app setting `vo2_history_from=2015-01-01` all four years are read, and the change over the years starts with the second one, as the first holds a single month |
| `resting-hr-insight` | The resting heart rate is 8 bpm above usual for the last three days |
| `weigh-in-years-back` | One weigh-in only, about two and a half years back |
| `three-weigh-ins` | Exactly three weigh-ins, 1, 5 and 10 days ago: a single 14-day average, so `metric-weight` (three dots), `metric-weight-d7` (two dots) and `metric-weight-body-fat` say why there is no average line |
| `run-with-laps` | The newest activity is a run whose FIT file has laps |
| `wakesurf-session` | The newest activity is a wakesurf session |
| `two-wakesurf-sessions` | The newest day has two wakesurf sessions 19 minutes apart, which the list, the activity detail and the Share screen offer to join. With `offline` the older one's FIT file is not on the phone, so the joined view and a joined image name a missing part |
| `three-wakesurf-sessions` | The same with three sessions in a row |
| `rowing-with-laps` | The newest activity is an indoor rowing session with a distance (a split of 2:03 /500 m) whose FIT file has 500 m laps |
| `walk-with-indoor-laps` | The newest activity is a walk that went indoors, without details, so its track comes from the FIT file: 4 laps, lap 2 without any GPS point, lap 3 with only three drifting fixes |
| `yard-pool-swim` | The newest activity is a 1,500 yd swim in a 25 yd pool: distances, pace (/100 yd), intervals and stroke distance in yards; the list row stays in meters |
| `every-sport` | The last seven days have an activity of each of the app's sports: run, ride, pool swim, wakesurf, hike, strength, skiing |
| `one-sport` | Typical data of somebody who only wakesurfs: a list in one colour |
| `past-sports` | The last time in the gym was five months ago and the last ride 16 months ago: on `activities` both wait under "More sports", on `me` they stand under "Not recently" |
| `unusual-activities` | The newest activity has no name and no number, the one before took 25 seconds, the one before that 26 hours and has a long name that ends in an emoji |
| `pool-swim` | The newest activity is a swim in a 25 m pool with intervals |
| `open-water-swim` | The newest activity is a swim in open water with laps and a track |
| `road-ride` | The newest activity is a ride with two laps and time in heart rate zones |
| `hike-with-splits` | The newest activity is a hike without laps, so the app counts splits |
| `strength-workout` | The newest activity is a strength workout: no distance, no track |
| `skiing-day` | The newest activity is a sport the app has no group for |
| `short-activity` | The newest activity took 25 seconds |
| `long-activity` | The newest activity is a walk of 26 hours with a long name that ends in an emoji |
| `no-heart-rate` | The newest activity is a ride without a heart rate, and Garmin has no file of it |
| `bare-activity` | The newest activity has no name and no number |
| `file-not-saved` | The newest activity is a wakesurf session whose FIT file is not on the phone: it is still loading, and with `offline` it fails |

The FIT files are the synthetic ones of `fixtures/fit/make_synthetic_fit.py`.

**Activities.** Every activity has the numbers of an ordinary active amateur: `SyntheticSportRanges` is the one table of
length, speed, heart rate, calories, climb, intensity minutes and time of day by sport, and the date picks the values inside
it (a run at 5:20 to 6:20 /km, a road ride of 25 to 60 km at 24 to 29 km/h, a pool swim at 1:50 to 2:20 /100 m). On a weekday a
sport starts in the morning after the night's sleep, in the afternoon or in the evening, at the weekend by day; the names
of runs and walks follow the time. The newest activity takes the totals of its FIT file where the file has laps or a speed
chart, and that file's heart rate, so its page agrees with itself; today's is always in the morning, so that it is over at 15:42.

**The day holds its activities.** Steps, distance on foot, floors, active calories and intensity minutes of a day are at
least what its activities bring up to the time shown, plus a part of an everyday day; the heart rate rises and the Body
Battery falls faster during them. `SyntheticTrainingTest` checks this and the ranges.

**A selected lap.** `activity-detail-lap-<n>` opens the activity detail as `activity-detail` does, then scrolls
the row of chips to the chip of lap `n` and taps it, as a finger would (`QaLapSelector`), so lap `n` (the `n`-th split,
interval or wave where the activity has those instead) is selected before the capture: the strong card, the map, the
charts and the notes follow it. An activity with fewer entries fails the run with a message. With `walk-with-indoor-laps`, lap 2 shows a lap
without GPS (no lap segment, the route dimmed, "No GPS for this lap") and lap 3 a lap with only a few drifting fixes.

**The full-screen map.** `activity-map` opens the activity detail, taps its map and turns the full-screen map with two
fingers (`QaFullScreenMap`), so the image shows the turned track with the compass opposite the close button. It takes no
`scroll_to`, and an activity without a track fails the run with a message. The job has no status bar and no camera cutout:
the margins of the two buttons are held by `MapCompassTest` and seen on a phone.

**Joined sessions.** With `two-wakesurf-sessions` or `three-wakesurf-sessions`, `activities` shows the offer to join
the newest day's sessions and `today` their rows. The app setting `share_parts=2` (or `3`) joins that many of them
before: one row on both screens, and the joined view on `joined-session`, which needs it. On `login` the key was changed
since then: the sessions wait for their account, and the page has the note on them with its button (ADR 0026), under
"Create a key", so take a tall window or `scroll_to=end`. On `settings-replace-key` the question says that they come
back; without `share_parts` nothing is joined and it says nothing of them. These five screens take one number,
which is not in the file name, like any app setting: several numbers are [several sets](#several-sets-in-one-run).
With `state=offline` the parts whose FIT file is not on the phone have their placeholder.

**Questions of the settings.** `settings-replace-key`, `settings-clear`, `settings-reset` and `settings-log-out` open the
settings, tap "Replace key", "Clear saved data", "Reset to defaults" or "Log out" as a finger would (`QaSettingsQuestion`)
and show the open dialog over the dimmed page. With `show_weight=off` the dialog of `settings-reset` also says that the
weight is shown again. They take no `scroll_to`; where the window is too small for the text, the text scrolls and the image
shows its beginning. The job lays the dialog out as wide as the window; on a phone it can
be narrower, so its margins and line breaks are for a phone to show. The rows themselves are on `settings` with a tall window or an offset.

**Developer options.** `developer-options`, `network-log` and `network-log-entry` turn the developer options on
(#224). The job sends no HTTP request, so the network log is filled with synthetic entries (`SyntheticNetworkLog`):
basic entries with every status (2xx, 404, 429, 5xx, a network error, cache decisions, a failed load), then
extended ones, the newest an activity details 404 with a short made-up body, which `network-log-entry` opens. The
data set and state do not change these screens.

### The invented town

`activity_place=town` in `app_settings` puts the activity into a coastal town that does not exist, and that town's map under its
track, in light and dark, without names. It has two tracks, and any other use fails the run with a message:

- on `activity-detail`, `activity-detail-lap-<n>` and `activity-map` with `data_set=wakesurf-session`: five waves along the
  beach beside the marina, from the start of the first to the end of the last;
- on `share-image` with `share_sport=run` (the default) and one part: a loop around the marina.

The numbers follow from the track: the time, distance and top speed of the session, and the distance, time and pace of the run.
The README's pictures use it; without it every map is the plain stand-in. Its colours and widths follow OpenFreeMap's
`liberty` and `dark` styles, which the app's map uses (their design licences are in `NOTICE`; [`design/town`](../../design/town/README.md)
lists what differs), but how the real map looks stays a check on a phone. A map card wider than about 740 dp, as on a tablet,
shows the empty land beyond the drawing. The town comes from
[`design/town`](../../design/town/README.md) and is in the test sources only (`InventedTown`, `TownMap`).

### Time

The screens show today's real date (UTC, the runner's time zone) at a fixed time, **15:42** unless `system` names another
`time`: today has data for every card and its activity is over, and two renders of one day with the same settings show the same values, whatever the hour.
The synthetic account, the app's own clock and the ages in the attribution line ("as of …") all follow it (`QaClock`).
With `time=0630` they show that time instead: the day's numbers are those of that hour, and before the morning's activity
is over the newest one is yesterday's. The beach of the steps card changes with it, on `today` and on `day` alike (`time=0600`, `1200`, `1630`,
`1800` and `2200` show its five scenes, `docs/ux-art.md` §2.1).
With `date=2026-11-28` they show that day instead, at 15:42 or `time`: the data, the app's clock, the ages and the day of
`share-image` (5 December 2026 without `date`) are all of that day, and nothing after it exists. Two renders with the same
`date`, `time` and settings show the same, whatever the day of the run. A data set about a day (`first-day-of-week`,
`six-row-month`) counts back from that date as it does from today. A date after the day of the run or before 1 January 2017
fails the run: from that day on the longest history of a data set (`vo2max-six-years`) lies within the years that the app
reads, which start in 2012.
Only the state `after-midnight` has a time of its own and takes no `time`: 00:10 of that date for the app, 22:40 the evening before for the data.

### Seed and values

**`seed`** varies the values of the chosen data set. Empty (or `0`) keeps the values the date gives. Any other number
gives another made-up person, with base values inside the plausible ranges below, and other day-to-day values; the same
number and inputs render the same images on the same day. `random` is picked by the render workflow before the render, so every
image of a run has the same seed; the run summary records it, and so does the media repository's subfolder `README.md`
(its workflow picks the number itself). The data set's own trait stays (for example the raised resting heart rate of
`resting-hr-insight`).

| Base value of a seed | Range | Each day adds |
|---|---|---|
| Steps | 3,000 to 10,000 | 0 to 6,000, a weekend day 2,500 more; a day with a long activity on foot has more |
| Resting heart rate | 44 to 64 bpm | 0 to 3 bpm |
| Sleep | 5 h 30 to 7 h 30 | 0 to 1 h 30 |
| HRV (last night) | 25 to 70 ms | 0 to 12 ms; the baseline band follows |
| VO2max | 32 to 56 ml/kg/min | 0 to 1 |
| Weight | 62 to 105 kg | 0 to 0.8 kg; the BMI (18.6 to 31.5) follows at the same height, the body fat, water and muscle mass follow the BMI |

The relations hold for every seed: the minimum heart rate is 3 bpm below the resting heart rate, the average while
asleep 4 bpm above it, the day's maximum at least 45 bpm above it; the sleep stages (18 % deep, 55 % light, the rest
REM) add up to the sleep time; the day's lowest Body Battery is never above its highest. `SyntheticProfileTest` checks
the ranges and relations for many seeds.

**`values`** sets values on purpose, for edge cases such as long numbers, zeros or extremes. Each one replaces the
computed value on every day of the data set, today included (not scaled by the time of day), so the screens show it as
given. A value may go outside the plausible ranges above, but never outside what Garmin's API can return:

| Key | Unit | Range |
|---|---|---|
| `steps` | steps | 0 to 300000 |
| `resting_hr` | bpm | 25 to 200 |
| `sleep_minutes` | minutes asleep | 0 to 1440 |
| `sleep_score` | points | 0 to 100 |
| `hrv_ms` | ms (last night's average) | 1 to 300 |
| `body_battery_high` | points | 0 to 100 |
| `body_battery_low` | points (at most `body_battery_high`) | 0 to 100 |
| `stress` | points (the day's average; its maximum is 50 above, at most 100) | 0 to 100 |
| `active_kcal` | kcal | 0 to 15000 |
| `intensity_moderate` | minutes | 0 to 1440 |
| `intensity_vigorous` | minutes | 0 to 1440 |
| `spo2` | % (the average; the lowest is 5 below) | 50 to 100 |
| `vo2max` | ml/kg/min, decimals allowed | 10 to 95 |
| `weight_kg` | kg, decimals allowed | 20 to 350 |

Whole numbers only, except where decimals are allowed. An unknown key fails the run with the list of keys and the
closest one (`rest_hr` → `resting_hr`). Values that follow from others follow the given value, so the relations above
hold for any accepted value: the distance follows the steps; the minimum, the asleep average, the awake samples and
the day's maximum heart rate follow `resting_hr` (the maximum stays above every awake sample); the sleep stages follow
the sleep time; the HRV status follows `hrv_ms` against the baseline band (below it `LOW`, inside its balanced part
`BALANCED`, else `UNBALANCED`); the day's and the night's SpO2 lowest values follow `spo2`, below its average. A
combination that cannot be made consistent (`body_battery_low` above `body_battery_high`) fails the run.

### Scroll positions

`scroll_to` shows parts of a screen below the window: each position is one screenshot of the same window, scrolled
before the capture through the accessibility scroll actions, as TalkBack scrolls. A long screen is shown in several
images of a phone-sized window instead of one window taller than the job allows (2400 dp), which would also not be
what a phone shows. Positions, separated by commas or spaces, at most 10:

- `top`: the screen as it opens (the default, and the image without `scroll_to`);
- `end`: the end of the screen's list or column, a window's height at a time ("Clear and reset" and "Log out" at the
  end of Settings); a list longer than 60 windows fails the run, so `activities` needs a shorter data set (`five-months`);
- an offset in dp, `1` to `20000`, e.g. `1800` (digits are always an offset; `0` or more than `20000` fails): scrolled as far as a finger would move, so a collapsing title bar
  takes its part first, and a shorter screen stops at its end;
- a card key: that card at the top of the window. Keys are the item keys of the screen's list, in lower case with
  hyphens. Today and Day: `hero`, `hint`, `activities`, `body-battery`, `intensity`, `body-battery-intensity` (the
  row of the two halves), `calories`, `sleep`, `vitals`,
  `hr`, `bb-stress`, `spo2`, `vo2-max` (the day of a new estimate), `arrange` (the button), `disclaimer`; they work in
  every order of the cards, and a half is found in a row of its own and in the row it shares. `arrange-today`: `hint`, `steps`,
  `activity`, the cards by their ids, `restore`. `me`: `source`, `hero`, `tiles-0`, `tiles-1`, `learning`, `changes`, `reference`, `own-months`, `weight`,
  `all-metrics`, `not-recently` (`past-sports`), `disclaimer`; `activities`: `summary` (the totals), `month-<yyyy-mm>` (the header of a month on the list) and `end`; `all-metrics`: `source` and the topics (`activity`, `fitness`, `heart`, `sleep`, `energy`, `body`). `week` and `month`: `source`, `length` (the choice between them), `hint`, `steps` (with the bars or the calendar),
  `on-foot`, `effort` (intensity and activity time), `compared`, `sports`, `sleep`, `heart` (resting HR and HRV), `energy`
  (Body Battery and stress), `weight` (a period with a weigh-in), `disclaimer`. A card
  that is not on the screen in the chosen data set and state (for example `weight` with `show_weight=off`) fails the
  run; screens without card keys (Settings) take `end` or an offset.
- on `activity-detail`, also with a lap: `numbers` (the strong card), `chips`, `map`, `charts`, `zones`, `laps` (laps,
  splits, intervals or waves) and `more` (every other number); on `joined-session`: `numbers`, `chips` (Whole / Part 1 /
  Part 2), `map`, `charts`, `parts` (the table) and `break`. The chips stay under the top bar, so a part further down
  stands below them.

The list scrolled is the vertical one that covers most of the window (the page shown, not its neighbours). An image
at a position other than the top adds `_at-<position>` to its name (below).

### Share image

`share-image` renders the image a shared activity becomes, one image per variant at the image's real size (Story
1080×1920 px, Post 1080×1350 px): the app's own `ShareCard`, the composable the app captures into the file, in the app's
theme and language. The variant is chosen with `share_*` items in `app_settings`; several values are joined with dots,
and every combination is one image:

| Key | Values | Default |
|---|---|---|
| `share_sport` | a synthetic sport (`PreviewSport`, hyphens for underscores): `run` (road), `trail`, `track`, `treadmill`, `walk`, `hike`, `bike` (road), `mtb`, `gravel`, `indoor-bike`, `rowing` (indoor), `scull` (rowing on the water), `kayak`, `sailing`, `elliptical`, `stairs`, `yoga`, `pilates`, `climbing`, `basketball`, `football`, `golf`, `pool`, `open-water`, `wakesurf`, `strength`, …; a wrong name lists them all | `run` |
| `share_style` | `time-of-day` (the light of `share_hour`), `day`, `sunset`, `night`, `match-theme` (Night in the dark theme, else Sunset) | `time-of-day` |
| `share_hour` | `0` to `23`: the hour in the middle of the activity, for `share_style=time-of-day`. The synthetic activity has no position, so the fixed hours of `docs/ux-art.md` §7.7 apply: `12` is day, `18` a low sun, `22` night | `10` (day) |
| `share_format` | `story`, `post` | `story` |
| `share_background` | `map` (a stand-in, below), `route-only`, `none` | `map` |
| `share_scene` | the local scene setting: `default` (the sport's own without a position: tropical, or snow for the winter sports), `tropical`, `coast`, `countryside`, `winter`, `winter-coast` (the sea in winter; on land the same as `winter`), `mountains`, `desert`; or a place that a person chooses, where the sport has it (`docs/ux-art.md` §7.8): `city`, `forest`, `park`, in snow `city-winter`, `forest-winter`, `park-winter`. `all` is each one that the sport has. On `share-screen` only `city`, `forest` and `park`: the job taps the chip, and the activity decides about the snow | `default` |
| `share_parts` | `1` (a single activity) to `5` joined sessions; the fifth starts a second row | `1` |
| `share_name` | `on`, `off`: "Show activity name" | `off` |
| `share_map` | on `share-screen` only, with `share_background=map`: `there`, `loading` (the frame of the map to come, the buttons disabled), `failed` (the route alone with its note, as offline) | `there` |

`all` stands for every value of a key. The run below gives six images, a run in three styles as Story and Post:

```sh
gh api -X POST repos/saltboard/saltboard/actions/workflows/qa-screenshots.yml/dispatches \
  -f ref=main -f 'inputs[screen]=share-image' -f 'inputs[languages]=en' \
  -f 'inputs[app_settings]=share_sport=run, share_style=day.sunset.night, share_format=all'
```

This one shows every sport in one format, to judge how each scene sits next to the text panel and the attribution (51
images; `share_background=map` for the images with a map, `share_format=story` for the stories):

```sh
gh api -X POST repos/saltboard/saltboard/actions/workflows/qa-screenshots.yml/dispatches \
  -f ref=main -f 'inputs[screen]=share-image' -f 'inputs[languages]=en' \
  -f 'inputs[app_settings]=share_sport=all, share_format=post, share_background=none'
```

- **An activity without GPS** has `share_background=none`, as the app offers no map there: rowing, the pool, strength, or
  a run without GPS. The job does not enforce it.
- **App settings** that change the image work too: `surf_mode` (the tropical scene), `surf_art`, `share_show_brand`,
  `use_smooth_corners`. Any other app setting, and any `data_set`, `state`, `seed`, `values`, `scroll_to`, font scale,
  window or density other than the default, fails the run: the image has its own synthetic activity and size, so they
  would change nothing in it. `date` is the day of that activity.
- **Choices that hide each other** fail too: `share_hour` with a style other than `time-of-day`, `theme=dark` with a style other than `match-theme`, `surf_mode=on` with a
  `share_scene`, and `surf_art=off` with either. A place that the sport does not have fails as well. Indoor sports look the same in every `share_scene`; the job does not
  stop that.
- **Joined sessions** (`share_parts` above 1) are made-up sessions of the chosen sport that go through the app's own
  totals, with their own tracks and without the place name; their numbers follow the language.
- **Numbers** of a single activity are those of the synthetic activities, written as in English and in metric units; labels, units in words,
  the date and the attribution follow the language. `share-screen` shows the language's own numbers and units.
- **The map is a stand-in**, a flat drawing with the route on it, or [the invented town](#the-invented-town). The real basemap, which MapLibre draws, stays a check
  on a phone.

`share-screen` opens the Share screen of the data set's newest activity, with its real numbers. It takes
`share_style` (`time-of-day` takes the light of the activity's own place and time), `share_format`, `share_background`, `share_map`, `share_name` and `share_scene` (`city`, `forest` or `park`: the chip of the row "Scene", which the sport of the newest activity has to have) as the choices made there (an activity without a
track has no map), `share_parts` as that many of the newest sessions joined before (with `two-wakesurf-sessions` or
`three-wakesurf-sessions`; `1` shows the offer to join them),
and every other input as any screen. A tall window (`system=screen=411x1900`) shows the preview and all options in
one image. Saving, the share sheet and swiping between the formats stay checks on a phone.

### States

| State | What Garmin and the cache answer |
|---|---|
| `loaded` | Everything is cached and two minutes old: no age is shown |
| `loading` | Nothing is cached and no request answers: the skeletons |
| `failed` | Nothing is cached and every request fails with HTTP 500 |
| `offline` | No connection: the cached data from three hours ago, marked offline |
| `429` | Nothing is cached and Garmin answers HTTP 429 (ten minutes' cool-down) |
| `cold-start` | The app opened again after a night: the cached data from ten hours ago at once, the refresh behind it in flight (the wavy bar; Activities refreshes only on return and shows the age alone) |
| `after-midnight` | Ten minutes past midnight without a connection: the phone has what it read at 22:40 the evening before, and nothing of the new day ([Time](#time)) |
| `old` | The cached data from two days ago and no refresh: the age names the day |
| `refresh-failed` | The cached data from three hours ago; the job then refreshes the screen as a pull does, and Garmin answers HTTP 500: the snackbar and the age |
| `refresh-429` | The same, but Garmin answers the refresh with HTTP 429 |

`after-midnight` is for `me` and `all-metrics`, which show the last day that is there; another screen fails the run. The two `refresh-` states need a screen whose attribution line refreshes: Today, Trends, Day, Activities, Me, the
metric details and `joined-session`; another screen fails the run.

## Destinations

Every run produces the **artifact**; where the images go next depends on what they are for:

| Destination | For | Kept |
|---|---|---|
| **Artifact** (always) | Any look at a screen | 14 days |
| **Evidence PR in the QA media repository** | QA evidence for a PR or an issue of this repository | For good, once reviewed and merged |
| **README screenshots PR in this repository** | The images of the README ([docs/screenshots](../../docs/screenshots/README.md#making-them-again)), from the workflow `readme-screenshots.yml`, which calls the same render | Until the next ones |

The QA media repository is **[`saltboard/saltboard-qa-media`](https://github.com/saltboard/saltboard-qa-media)**; besides
`STORE_REPOSITORY` in `qa-render.yml`, this is the one place in this repository that names it. It holds only reviewed
screenshots from synthetic data, each tied to a PR or an issue here. Its own workflow is started there (`workflow_dispatch`, with the PR or issue number): it calls
[`qa-render.yml`](#the-callable-render-qa-renderyml) of this repository without any token, opens an evidence PR in
the media repository and, after review, the squash merge puts the images on its `main`. Comments here link only to
files on that `main`, never to branches. The review flow, the folder structure and who merges are described in the
media repository's `README.md` and `AGENTS.md`.

## Output

- The job summary lists the inputs and the number of images, or the input error.
- The artifact **`qa-screenshots-<run id>`** (a zip, kept 14 days) at the bottom of the run's page holds the images,
  named by their choices: `<screen>_<data set>_<state>_<language>_fs<font %>_<width>x<height>_<theme>.webp`, e.g.
  `week_typical-day_loaded_ar_fs200_360x800_dark.webp`; a scroll position other than the top adds `_at-<position>`
  (`week_typical-day_loaded_en_fs100_411x914_light_at-body-battery.webp`, `…_at-end.webp`, `…_at-1800dp.webp`). Share
  choices are named there too, the sport first, then `2-parts` and `named` when chosen, the style, format and background, and the scene only when it is chosen:
  `share-image_typical-day_loaded_en_fs100_1080x1920_light_at-run-night-story-map-winter.webp`, with the image's size in px
  in place of the window. In a run of [several sets](#several-sets-in-one-run) the set comes first:
  `set2_week_typical-day_loaded_en_fs100_411x914_light.webp`. The images are lossless WebP
  ([below](#the-callable-render-qa-renderyml)) without metadata, so two identical renders give byte-identical files.

## The callable render (`qa-render.yml`)

`.github/workflows/qa-render.yml` is the render part of the job, callable only (`on: workflow_call`). It renders one
commit of `saltboard/saltboard`, turns the PNGs into lossless WebP images and uploads
them as an artifact of the **calling** run.
It publishes nothing and has no outputs: the caller knows the artifact name, because it passes it in.

| Input | What | Default |
|---|---|---|
| `sha` | The full 40-character commit to render: reachable from a branch or tag of `saltboard/saltboard`, or the current head of one of its open pull requests (below); called from this repository, the calling run's own commit. After checkout `git rev-parse HEAD` must equal it | required |
| `settings` | One JSON object of strings with the keys `screen`, `data_set`, `state`, `app_settings`, `languages`, `system`, `seed`, `values`, `scroll_to`, `sets` (the inputs above, same values; `sets` is a string that holds the JSON list); a missing key takes its default, an unknown key or a value that is not a string fails | required |
| `artifact_name` | Name of the artifact with the images: letters, digits, `.`, `_`, `-`, at most 100; a failed render also uploads the test reports as `<artifact_name>-reports` | required |
| `retention_days` | Days the artifacts are kept, 1 to 90 | `14` |
| `dependency_store` | The [dependency store](#dependency-store): `none`; `<artifact id>@sha256:<digest>`, an artifact of the calling repository; or `write`, only for the QA media repository's store workflow | `none` |
| `gradle_cache` | `main` takes the dependencies from the [Gradle cache of `main`](#dependency-store), read only; only for a call from `saltboard/saltboard` and without a dependency store, refused otherwise | `none` |

A caller in another repository:

```yaml
jobs:
  render:
    permissions:
      contents: read
    uses: saltboard/saltboard/.github/workflows/qa-render.yml@main
    with:
      sha: ${{ needs.resolve.outputs.sha }}
      settings: ${{ needs.resolve.outputs.settings }}
      artifact_name: qa-screenshots-${{ github.run_id }}
```

- **Security.** The job has `contents: read`, gets no secrets, can save no Actions cache and checks out only
  `saltboard/saltboard`, by SHA. Called from another repository it reads no cache either (`cache-mode: none`; the
  [dependency store](#dependency-store) is an artifact instead); called from this one with `gradle_cache: main` it reads
  the Gradle cache of `main` (`cache-mode: read`). Inside a called workflow `github.*` is the caller's context, so it
  relies on no event, except to refuse who may write a dependency store. Inputs reach the shell only through environment
  variables. In this repository `sha` must also be the commit of the calling run (`github.sha`), so a run renders only
  the code of the branch it is on.
- **The caller's `cache-mode`.** The calling job has `cache-mode: read` or leaves the key out. With `cache-mode: none`,
  on the job or, when the job has no such key, on its workflow, GitHub does not start the run, because one of the two
  jobs of `qa-render.yml` has `read`, even when that job would be skipped.
- **Which commits.** Before anything of the commit is checked out, the render checks that it belongs to
  `saltboard/saltboard`, so every caller is protected. Forks share its object store, so a commit that GitHub serves
  under its name proves nothing; the render accepts only:
  - a commit reachable from one of its branches or tags (a partial clone of every branch and tag, commits only, is
    searched for it);
  - the current head of one of its open pull requests, fork pull requests included (`refs/pull/<n>/head` is the
    commit, and the REST API says the pull request is open with that head).

  Anything else is refused: a commit that exists only in a fork, an old head of a pull request, the head of a closed
  one. `tools/test-qa-render-commit-check.sh` (run by CI) tests these cases against a throwaway repository.
- **Malformed images.** A file that cannot be read as a PNG with 8-bit RGB or RGBA pixels fails the run. The conversion
  runs in the job that ran the rendered code, which can change the steps after it, so it is not a check a caller can rely
  on: a caller that publishes the artifact validates every file itself.
- **WebP.** The render writes PNGs, and two steps turn them into lossless WebP, in less than half of the bytes: every
  pixel keeps its exact colour, so colours and contrast can be measured on the images. The encoder is Pillow with its own
  libwebp, in a version fixed by checksum. A PNG is dropped only after its WebP was read back and has the same pixels.
  Older commits get WebP too, because the steps belong to the workflow. `tools/test-qa-render-webp.py` (run by CI) tests
  them.
- **Settings.** Each settings key is passed to the render as the environment variable `QA_SCREENSHOT_<KEY>`
  (`QA_SCREENSHOT_SCREEN`, …), the variables Gradle reads (`qaScreenshotInputs` in `app/build.gradle.kts`).
  `seed=random` is replaced by a number from 1 to 999999999 before the render, which the job summary shows; the
  render itself takes only numbers.
  `QaWorkflowTest` keeps the keys of `qa-render.yml`, `qaScreenshotInputs`, the render test and the dispatch
  workflow's JSON equal, so a new input cannot be dropped on the way.
- **Older commits.** The contract only grows: new inputs and settings keys are optional, and nothing is renamed or
  removed, neither in the inputs nor in what the render needs from the commit (the `QA_SCREENSHOT_*` variables,
  `-PqaScreenshots`, the `ScreenshotRenderTest` filter, `app/build/qa-screenshots/`). A commit older than a settings
  key does not read it: a non-empty value for such a key (`sets` included) refuses the run instead of being ignored,
  and a commit without `qaScreenshotInputs` cannot be rendered at all.

### Dependency store

A render starts on an empty machine and downloads close to 1 GB of Gradle dependencies. Maven Central answers runners
that ask too often with HTTP 429, for longer than Gradle's retries last, and the render fails although nothing is wrong
with the code. The Gradle Plugin Portal is no way around it, because it redirects to Maven Central. The dependency store
removes these downloads:

- **Contents.** The store is an artifact named `dependencies-<Gradle version>-<SHA-256 of
  android/gradle/verification-metadata.xml>` with Gradle's folder `modules-2`: the downloaded files (`files-2.1`) and
  Gradle's index of them (`metadata-*`). It holds no init scripts, compiled outputs, transforms or build cache. Of
  Robolectric's Android framework jars only the one of the render's SDK level is in it, because with `-PqaScreenshots`
  Gradle resolves no other; an older commit that resolves all three downloads the other two itself.
- **Writing.** A scheduled workflow of the QA media repository renders one screen of `main` with
  `dependency_store: write` and keeps what Gradle downloaded. The render refuses `write` for any other repository,
  branch, event or commit, and always starts it from an empty Gradle home, never from an earlier store.
- **Reading.** Before any code of the commit runs, a step downloads the artifact in ranges over six connections, because
  one connection is often slow while several renders download, and gives up after ten minutes. It compares the digest
  of the whole file with the one the caller passed, unpacks it into a new folder (regular files with the expected names
  only; anything else refuses the whole store) and keeps the downloads whose SHA-256 is in the commit's own `verification-metadata.xml`. Gradle verifies
  every file again when it uses it and downloads what is missing, for example a dependency the pull request adds.
- **Without it.** A missing, expired or refused store never fails a render: a warning says why, and Gradle downloads
  everything.

**This repository's own renders** (**QA screenshots** and [README screenshots](../../docs/screenshots/README.md)) need
no store: they pass `gradle_cache: main` (in a fork `none`, so a render there downloads everything), and `qa-render.yml`
takes the dependencies from the Gradle cache that CI saves on `main`. The entry of the test job holds what a render
resolves, Robolectric's framework included.

- **Only for calls from this repository.** Its job `render-cached` has `cache-mode: read`, so GitHub lets nothing in it save a
  cache. Every other call runs the job `render` with `cache-mode: none`. Why they are two jobs with the same
  steps: [ci-cache.md](../../docs/ci-cache.md#how-to-change-something).
- **What it trusts.** That only builds of `main` write the cache of `main`: [ci-cache.md](../../docs/ci-cache.md).
- **Without a cache** a warning says so, and Gradle downloads everything.

**Why an artifact and not a cache for the QA media repository.** It renders pull requests from forks too. A cache
belongs to a branch and does not say which run wrote it, and it is unpacked before any check. An artifact belongs to one
run, so the caller can check who made it: a successful run of the store workflow, on `main` of its own repository, at a
commit of `main`. The digest then ties the download to that artifact. This relies on GitHub keeping the artifacts of
runs apart: that a run cannot add an artifact to another run is not tested here, so the caller also requires that the
artifact is the only store of its run and was uploaded while that run went on.

**What the checksums do not cover.** Gradle's index has no checksums. Someone who could change it in the store could make
Gradle take another version of a dependency, but only one whose files `verification-metadata.xml` lists; changed jars
and POMs are refused. So the trust in the index comes from the run that made the store. A commit with a
`verification-metadata.xml` of its own affects only its own render, because nothing of a render is stored.

`tools/test-qa-render-store.py` (run by CI) tests these steps.

## How it works

`ScreenshotRenderTest` (`app/src/test/kotlin/io/github/saltboard/qa/`) is a JVM test with Robolectric's native
graphics (`code-quality-tooling.md` section 3); it is excluded from the normal unit-test run
and runs with `-PqaScreenshots`. Gradle passes the settings from the `QA_SCREENSHOT_*` environment variables
(`qa-render.yml` sets them) to the test as system properties. The test:

1. parses and checks the inputs (`QaSets`, `QaRequest`, `QaAppSettings`, `QaShare`, `QaSystemSettings`); a bad input fails
   before anything is rendered;
2. sets the phone's language, layout direction, window, density, theme, font scale, Battery Saver, Reduce
   transparency and contrast before the activity starts;
3. builds the app's own `AppContainer` with only what reaches outside the app replaced (`QaContainer`): Garmin by
   `SyntheticGarminRepository` over a `SyntheticAccount`, the key by an in-memory one, the settings by a DataStore of
   their own with the chosen settings written under their real keys, the app's clock by one that stands still
   at 15:42 of the day shown ([Time](#time)), the update checks by ones without network, the
   map by its stand-in (Known limits), the Share screen's remembered choices by the `share_*` ones;
4. draws the whole app as `MainActivity` does (`SaltboardRoot`), on the screen's tab (the `last_tab` and `trends_length`
   settings a cold start reads) with a detail screen pushed on top (`SaltboardApp`'s `launchRoute`); for `share-image`, only the app's `ShareCard` in
   the app's theme, from the synthetic `previewModel`;
5. lets it load on the test's clock and saves the window as a PNG; `qa-render.yml` then turns it into a
   lossless WebP.

An image waits about three seconds for its screen to settle, so the images are dealt out to four subclasses
(`ScreenshotRenderTestPart1` to `…Part4`, every fourth image each), and Gradle runs each class in a process of its own
(on a machine with fewer than four cores, some classes share one). The processes share only the output folder: every
image is a file of its own, and a render that fails adds its line to `error.txt`. `ScreenshotPartsTest` checks that
every image is in exactly one part, and a process that dies, for example because the machine is out of memory, fails
the run, so no image goes missing unnoticed.

So a screenshot is the real app: the real ViewModels, per-card loading, prefetch, theme and navigation.

The render job has no network access to any service of the app: the synthetic repository answers every Garmin request,
the update checks fail at once, and no map tiles are loaded. Screenshots show what a public build shows: the job never
builds with Garmin model names (`app/build.gradle.kts` refuses `-PqaScreenshots` together with
`-PfitProductNames=true`), so the attribution reads "Data from Garmin" without a watch model ([ADR 0003](../../docs/adr/0003-fit-product-names-at-build-time.md)). Never crop the
attribution line out of a screenshot.

## Keeping the job in step with the app

A new or changed screen, app setting or data state works in this job in the same PR (`AGENTS.md`, "Quality"): a
screen option (`QaScreen` and the workflow's `screen` list), an accepted setting key (every key of `AppPreferences` is
accepted on its own) and synthetic data for it (`SyntheticAccount`, a data set or a state). Tests enforce it:

- `QaJobInStepTest` fails when a route of the navigation package has no screen in the job, or when a preference key
  is declared outside `AppPreferences` in a store it does not list with a reason.
- `QaWorkflowTest` fails when the workflow's screens, data sets or states differ from the render test's, or a
  settings key is missing on the way to the render, or when one of the two render workflows can write to the repository.

## Known limits

- **Map.** MapLibre Native cannot run on the JVM, so `QaContainer` sets the map engine to its stand-in
  (`architecture.md` §9 "Map"): where an activity's FIT file has a track, the activity detail's map header shows a
  tonal surface of the map's size with the track drawn on it, without a basemap unless `activity_place=town` puts the
  [invented town](#the-invented-town) under it. No tiles are fetched, so the images
  carry no map data, and none names the sources of the real map: in the place of the map credit every one says
  "Fictional map by Saltboard, without any real map data" (`QaMaps`), with or without the invented town. Each line of
  it is within 5 % of the width of the real one and wraps as that does on maps 320 to 411 dp wide (`QaMapCreditTest`), so its
  place and size at every font scale and in right to left show in the images; at a width where the two are just at a line's
  end they can differ by a line, and on the card of a 320 dp window at 200 % the real one has one line more. The real credit is held by `MapCreditRenderTest` and `ShareMapCreditTest`. With a lap selected the stand-in draws what the map draws for it
  (`lapMapLook`): the route dimmed under the lap, or dimmed alone for a lap without GPS, fitted as the map's camera.
  Waves follow the map's rules too (`runMapLook`): the way between them dimmed, each with its number, the longest in
  the accent colour; a chosen wave alone, with its start dot and end flag. A plain track and a lap have only the start dot.
  `ActivityDetailMapRenderTest` renders it in every CI run, a lap without GPS included.
- **Share image**: its map is a stand-in too, with the same words instead of the credit ([Share image](#share-image)); the real basemap is a check on a phone.
- **Dynamic colour** ("Use wallpaper colors", off by default): the renders show the app's own colours, in the style of `color_style`;
  `use_dynamic_color=on` uses Robolectric's default system palette.
- **Channel badge**: Me and the screens with a top bar of their own show the badge of the version in `version.txt` (BETA before
  1.0.0), as the released app does, not the DEV badge of other local and CI builds.
- **One window**: the screenshot is what fits in the window; `scroll_to` shows the parts below it
  ([Scroll positions](#scroll-positions)).
- **Today** is the day of the run (UTC) unless `date` names another, so without it the dates and the values of today change
  from day to day; the time is 15:42 unless `time` says otherwise ([Time](#time)).
- The update channel lives in a store of its own and is not an app setting here.
- Haptics, scrolling feel, real TalkBack and performance stay manual checks on a phone.

## Security

- `workflow_dispatch` only: never on pull requests or pushes; only people with write access can start it.
- `render` calls `qa-render.yml`, which runs the checked-out code with `contents: read`, no secrets, a Gradle cache
  that it [can only read](#dependency-store) and `persist-credentials: false`.
- Nothing in it can write to the repository: images leave a run only as its artifact.
- Inputs reach the shell only through environment variables.
