# Saltboard — Product spec

Saltboard is a personal, single-user Android app. It reads one person's own data through Garmin's
official Personal API with that person's own key (`docs/adr/0002-own-key-personal-api.md`). It is not affiliated with
Garmin. While the version is 0.x the app is a beta (`docs/adr/0010-beta-until-1-0.md`).

## 1. Vision and principles

**Vision:** a single glance tells me how my day, week and month went. One tap shows the details of any
activity, including the track on a map.

- **One screen, glanceable.** Each tab answers one question. Big numbers come first, charts second.
- **Delightful.** Material 3 Expressive, dynamic color, one clear hero per screen, short purposeful motion. Metric or imperial units and a 12- or 24-hour clock (System by default; `ux-units.md`).
- **Offline-friendly.** Every response is cached on the device. Screens draw from the cache first, then refresh.
  Past days are final once fetched; today and yesterday are always refetched.
- **Private.** Data stays on the device: no analytics, no crash upload, no backend
  (`docs/adr/0007-no-tracking.md`). The key is encrypted (Android Keystore). The hosts are fixed
  (`privacy/hosts.txt`): Garmin's Personal API, the map tiles and GitHub for updates. The one exception, off by default, is
  the person's own Garmin profile picture (`docs/adr/0022-own-profile-picture-from-an-open-host.md`).
- **A companion, not a replacement.** Saltboard is a better-looking view of the user's own data. The Garmin
  Connect app stays required: it syncs the watch and owns devices, settings, goals, coaching and social.
  Saltboard never writes to Garmin, manages devices or replaces a Garmin Connect feature (see
  `AGENTS.md`, "Product rules").
- **Attributed** (Garmin API Brand Guidelines). Data screens, their subscreens, any export and every shared image
  show "Data from Garmin [device model]" (plain "Data from Garmin" when the model is unknown, "Data via Garmin
  Connect" for items a non-Garmin device or a manual entry recorded) in plain text under the title, never only in
  a tooltip or footnote. Use the full name "Garmin Connect". No Garmin logo, Garmin colours as a brand or Garmin
  product photos, and never "Garmin" in the app name, icon, package id or domain. Store listings and websites put
  "Unofficial, not affiliated with Garmin" in the first paragraph.
- **Channel label.** A build that is not a stable release says so beside the settings on Me and in the top bars of Login, the settings and an activity: "BETA" (every release before
  1.0.0, `0.1.0-beta.1`), "NIGHTLY", "CANARY" or "DEV", from the version name (`BuildChannel.kt`,
  [glossary](glossary.md)); a stable release (`1.0.0`) shows no badge. Settings shows the full version name. The
  app is called "Saltboard" (launcher label and running text), never "Garmin".
- **Honest.** If the Personal API lacks something (for example training readiness), Saltboard leaves it out.
- **Gentle on the API.** Prefer range endpoints, cache first, never refetch a settled day, stop on HTTP 429, and
  reuse the access token for its life (`android/docs/architecture.md` §3, §10).

## 2. Scope

| In | Not in (see §6) |
|---|---|
| Login with the key; Today, Trends (weeks and months), Activities and Me tabs; day and metric detail; activity detail with map, stats, charts, laps, HR zones, waves and calories; share image; Settings (key, units, clock, language, appearance, data and privacy, licences); offline cache and prefetch; eighteen languages | multiple accounts, writing to Garmin, coaching, social, a backend, tracking of any kind, store distribution (GitHub releases only) |

## 3. Screens

### Navigation

A floating tab bar, or with Translucent bars off the Material 3 navigation suite (short bar on phones, wide rail on
large screens), with
**Today · Trends · Activities · Me** ([ADR 0020](adr/0020-one-trends-tab.md), [ADR 0021](adr/0021-me-tab.md)). Slow
signals (VO2max, HRV, resting HR, sleep regularity, weight and body composition) sit on Trends, on Me and in the metric
details, compared with the person's own usual. Settings is a gear in the top bar of Me. Activity detail is pushed
on top with a back arrow. Login is a separate graph, shown when no key is stored.

### Common behavior

- **Date navigation:** Today, Trends and the metric details have a top bar with arrows and a horizontal swipe
  (pager), 3 years back; "Next" is disabled for the current period; tapping the title opens a picker
  (`ux-period-navigation.md`).
- **Weeks** run Monday–Sunday (ISO) and months are calendar months, both by local `calendarDate`.
- **Loading:** card by card: each card shows its cache at once, or its own skeleton if there is none, and fills in
  when its own data arrives; a slow or failed request never holds back the other cards. A thin progress bar
  under the header marks a running refresh.
- **Pull-to-refresh** refetches the visible period on every screen.
- **Empty:** a card without data is hidden, shows `—` with a reason, or shows `0` for a counter, card by card as
  `ux-empty-states.md` defines; a day or period with nothing synced yet shows zeros plus a hint, never an empty
  screen.
- **Error:** a snackbar "Couldn't refresh · Retry" appears and the cache stays on screen.
  A 401 after re-exchange, or a 403 on the token call, routes to Login ("Your key was rejected or expired").
  A 429 stops requests until the wait Garmin asks for has passed. Offline shows in the attribution
  line: "Data from Garmin · Offline · saved 06:40" (`ux-empty-states.md` §1.1).

### Login

1. Title "Saltboard" with the channel tag (BETA), and a password-style "Personal API key" field with paste and show/hide.
2. **Create a key** opens `https://connect.garmin.com/app/settings/personalApiToken` in a Custom Tab.
3. **Sign in** exchanges the key for a JWT. On success it stores both (encrypted), then goes to Today.
4. Note: "The key stays on this phone." Keys expire after the period chosen when creating them.
5. **Units** toggle (Metric | Imperial), preselected from the phone's region (`ux-units.md` §3).
6. Only while joined sessions wait for their account (ADR 0026), above the units: a note that they are still on this phone
   and come back with the same Garmin account within 30 days, and **Remove joined sessions**, which asks first.

Layout and art: `ux-art.md` §5.

### Today

Specified in `ux-home.md`: the steps, the day's activity, Body Battery and intensity, calories, sleep, the vitals, heart
rate and stress over the day, then blood oxygen and, on the day it was made, a new VO2max estimate. Tapping a metric
opens its detail (`ux-metric-detail.md`). The cards below the day's activity can be moved and hidden (**Arrange Today**,
`ux-home.md` §4.1).

### Trends (priority order)

Specified in `ux-trends.md`. One week or one month, with a choice between the two under the attribution line; the same
cards for both (`ux-period-navigation.md` §7).

1. **Steps:** the average of the completed days, days at goal, one sentence against the period before, the total, and the
   days as bars (week) or as a calendar with the activity days (month).
2. **Tiles:** distance on foot, active calories, intensity minutes (of 150 a week), activity time.
3. **Compared with the period before:** at most three metrics that changed.
4. **Sports:** count and total time per type, the longest first.
5. **Sleep:** average duration and score, a bar per night, nights under 7 h.
6. **Recovery:** resting HR, HRV with Garmin's status, Body Battery high and low, stress, each against the usual range.
7. **Weight:** the latest weigh-in of the period; hidden without one or with "Show weight" off.

Averages, comparisons and "your usual" use completed days only (`health.md` §2, "Averages and comparisons use completed
days"). Activity totals sit above the activity lists (`ux-activities.md`).

### Activities

Specified in `ux-activities.md`.

- Newest first, grouped by month with its totals, with infinite scroll via `start`/`limit` (page 20). Empty: "No activities yet".
- Row in the color of its sport: badge, name, local date/time, duration, distance (if more than 0), one key metric per type:
  pace for runs, walks and hikes, pace /100 m for swims (/100 yd in open water for imperial units; also in yard pools /100 m, `ux-units.md` §1), the split (pace
  /500 m) for rowing on the water and on the machine, max speed for water sports, average speed for rides, otherwise average HR (also for a swim or a rowing
  session without a speed). TalkBack reads a pace per meters in words ("3:04 per 100 meters", "2:05 per 500 meters"):
  the symbol is drawn but kept out of the row's semantics, so no screen reader can read it instead.
- A chip per sport of the last weeks with its time; the sports that are over wait under "More sports". The filters survive a relaunch (`ux-period-navigation.md` §6).
- Sessions of one sport with short breaks are offered to be joined, in Saltboard only; joined ones are one row with
  their totals and a view of their own (`ux-activity-extras.md` §3.6).

### Me

Specified in `ux-me.md`: VO2max over the years with what changed (the average steps while there is no estimate),
fitness age, resting heart rate, in the first weeks what the watch still has to learn, the weight, and the list of all
metrics. The settings are reached from here.

### Activity detail

Specified in `ux-activity-extras.md`. Top to bottom: name, date/time and place in the bar, attribution, the **key
numbers** on one card in the sport's strong color (the ones the share image shows), chips for the laps, waves or intervals, the
**map** (if GPS), charts and time in HR zones, the table of the laps or waves, every other number (per type, see §5) with
the calories breakdown, sweat loss and playful comparisons. A chosen lap or wave changes the numbers, the map and the charts.
**Share** stands at the bottom and opens the share image screen; **Open in Garmin Connect** in the bar links to the activity. When the day has another
session of the sport, a menu holds **Join with…** and the link.

### Settings

One page of groups under headings, in this order: API key, Units, Language, Appearance, Today and weight, Updates, Data and
privacy, About, Developer options (once on), Clear and reset, and the button Log out. What removes something asks first, in a
dialog that says what goes and what stays. Links that leave the app carry an icon that TalkBack reads as "Opens outside the
app", unless the hint already names what opens ("Opens GitHub").

- **Key note:** keys expire; create a new one before it does, with a **Create a key** link (same URL) and
  **Replace key**. The person's glyph stands beside it, or the profile picture; above it below an effective width of 340 dp.
- **Show my Garmin profile picture** (off by default, DataStore `show_profile_picture`, ADR 0022), under the key, with the
  hint "Loads the picture from the server Garmin names for it (today Amazon's), which sees your IP address and the address
  of the picture." On, the picture takes the place of the glyph here, in the top bar of Me and on the Me tab, in
  the same size; until it is there, or without one, the glyph stays, without an error. Off deletes it. Signing out turns it off.
- **Replace key** removes the same as Log out but the joined sessions, then opens Login. It has a question of its own,
  "Replace your API key?", which names what a person would miss: the key, the saved data, the app language, the choices for
  shared images and the profile picture. With joined sessions it also says that they come back with the same account within
  30 days, or, when the app does not know their account, that they go too (ADR 0026). The table below has every other item.
- **Units:** Metric | Imperial, applied at once everywhere, incl. charts and the share image (`ux-units.md`).
- **Language:** **App language**, Automatic (the phone's language) or one of the shipped languages, the same choice
  as the system's per-app language screen (Android 13+; `ux-i18n.md` §1.1). Then, in every language, the AI note
  (all text is made by AI: "Written with AI" in English, "Translated with AI" in a translation) and **Report a text
  mistake** (**Report a translation mistake** in a translation), the repository's translation-mistake issue form
  with the language and app version prefilled (`ux-i18n.md` §1).
  Android: `AboutLinks.translationMistakeUrl`.
- **Appearance:** **Theme** (System, the default, Light or Dark: screens, maps, system bars, the start screen and the "Match theme"
  style of shared images follow it; DataStore `theme`, ADR 0025), Colors (Calm, the default, or Vivid: how strong the colours of cards and charts are; shared images stay
  the same; `android/docs/design.md` §2.1), use wallpaper colors (page, bars and buttons), Illustrations and Surf mode (`ux-art.md` §4), then
  the two experimental switches: Translucent bars
  (experimental, on by default: a floating tab bar and top bars that the content shows through,
  `android/docs/translucent-bars.md`; off gives the standard Material 3 bars), Smooth corners (experimental, on by default: the
  corners of rounded rectangles drawn with continuous curvature, same radii; fully rounded elements such as buttons, toggles
  and the floating tab bar always have round ends; `android/docs/design.md` §2.3). A stored choice is kept.
- **Today and weight:** what the app shows, not how it looks.
  - **Arrange Today** opens the page that moves and hides the cards of Today (`ux-home.md` §4.1).
  - **Show weight** (default on, DataStore `show_weight`), supporting text "Off hides weigh-ins everywhere in Saltboard.
    Your data stays in Garmin Connect." Off hides every weigh-in: the weight on Me and in the list of all metrics, the Weight row of Trends,
    the entry points of the Weight metric detail, weight in shared images, and the body fat and BMI rows of the
    fitness age detail. The fitness age itself is unaffected (it is Garmin's number).
- **Clear and reset:** the two rows below.
- **Clear saved data**, after a dialog that says that the data loads again only online: empties the cache and deletes the
  map tiles and the profile picture, which comes back with the next activity list while its setting is on; settings and joined sessions stay, and the row and the snackbar say so (ADR 0018).
- **Reset to defaults**, under it: the app as right after the first sign-in, after a dialog that says what goes and what
  stays, and that the weight is shown again if it is hidden. No undo. What it does is decided by one list
  (`android/docs/architecture.md` §3 "Reset to defaults"):

  | | Reset to defaults | Clear saved data | Log out |
  |---|---|---|---|
  | Saved answers, activity files, map tiles, profile picture | removed | removed | removed |
  | Images made for sharing in the app's cache | removed | stay | removed |
  | Theme | System | stays | stays |
  | Colors, wallpaper colors, bars, corners, illustrations, Surf mode | default | stay | stay |
  | Units, time format | automatic | stay | stay |
  | App language | automatic | stays | automatic |
  | Arrange Today, show weight, "Show Saltboard" on shared images | default | stay | stay |
  | Update check | off, what it found and closed cards forgotten | stays | stays |
  | Show my Garmin profile picture | off | stays | off |
  | Developer options | off, log and its copy on the clipboard cleared | stay | stay on, log and its copy cleared |
  | Share options of every sport, last tab, length of Trends, filter of the activities, how far VO2max was read | default | stay | default |
  | Joined sessions | stay | stay | removed (**Replace key** and a rejected key: set aside) |
  | API key and token | stay | stay | removed |
  | Last required-update file, the pause after HTTP 429, images saved to the gallery | stay | stay | stay |

  Then Today opens at the top with nothing behind it and a snackbar says so once, in the new language if that changed. If
  something could not be reset, the person stays in the settings and is asked to try again; Today says it when they have
  left the settings before the reset ended.
- **Log out**: after a confirm dialog that names the joined sessions, wipe the key, token, cache and joined sessions,
  reset the app language to Automatic, then show Login.
- Version (with its pre-release suffix, e.g. `0.1.0-beta.1`) and build date.
- **About:** "Made by Bartłomiej Krukowski" (the name is never translated), the contributors, **Contact &
  feedback**, a link to the repository's Issues page with the hint "Opens GitHub; needs a free account." (Android:
  `AboutLinks.CONTACT_URL`), **Email the maintainer**, which opens the email app, and the releases on GitHub.
- **Data and privacy:** "Unofficial app" disclaimer (not affiliated with or endorsed by Garmin), where the
  data comes from (Personal API, own key; Garmin Connect still syncs the watch), privacy in four rows, each
  one stop for TalkBack (**Privacy**: stays on the phone, never shared or used to train AI; **Maps**, **GitHub** and
  **Profile picture**: who sees what when they are loaded), followed by a **Full privacy policy** link to the dated `PRIVACY.md` on
  GitHub, opened in the browser (Android: `AboutLinks.PRIVACY_POLICY_URL`), trademarks notice, an **Open
  Garmin Connect** link and the **Open-source licences** screen.

## 4. Metrics and data mapping

Paths are shortened (service prefixes dropped). Field names are checked against the synthetic fixtures in
`fixtures/personal-api/`, which mirror live Personal API responses.

| Metric | Today source → field | Trends source → field (aggregation) |
|---|---|---|
| Steps, goal | `usersummary/daily?calendarDate` → `totalSteps`, `dailyStepGoal` | `v2/dailysummaries` → `movement.steps.value` (sum), `.goal` |
| Distance | → `totalDistanceMeters` | → `movement.steps.distanceInMeters` (sum) |
| Active kcal | → `activeKilocalories` | → `calories.burnedActive` (sum) |
| Intensity minutes | → `moderateIntensityMinutes + 2×vigorousIntensityMinutes`, goal `intensityMinutesGoal` | → `intensityMinutes.moderate/.vigorous` (sum, vigorous ×2), `.goal` |
| Resting HR | → `restingHeartRate`, `lastSevenDaysAvgRestingHeartRate` | → `heartRate.restingValue` (avg, line) |
| All-day HR | `wellness/dailyHeartRate?date` → `heartRateValues[[ts, bpm]]`, `minHeartRate`, `maxHeartRate` | — |
| Body Battery | → `bodyBatteryHighestValue`, `bodyBatteryLowestValue`, `bodyBatteryMostRecentValue`, `bodyBatteryChargedValue`, `bodyBatteryDrainedValue`, `bodyBatteryAtWakeTime` | → `bodyBattery.maxValue/.minValue` (range bars), `bodyBattery.activityEvents[eventType = SLEEP].bodyBatteryImpact` (overnight charge; no wake-up level) |
| Stress | → `averageStressLevel`, `stressQualifier`, `rest/low/medium/highStressPercentage` | → `stress.avgLevel` (avg) |
| SpO2 | → `averageSpo2`, `lowestSpo2` (alt: `wellness/daily/spo2acclimation/{date}` → `averageSpO2`, `avgSleepSpO2`) | → `pulseOx.avgValue` (avg) |
| Sleep | `sleep/dailySleep?date` → `dailySleepDTO.sleepScores.overall.value/.qualifierKey`, `sleepTimeSeconds`, `deepSleepSeconds`, `lightSleepSeconds`, `remSleepSeconds`, `awakeSleepSeconds` | `dailySleepSummariesByDate` (≤31 d) → per-night score, total, stages (field names TBC; sample uses `values.sleepScore`, `totalSleepTimeInSeconds`, `deepTime`…) |
| HRV | `hrv/{date}` → `hrvSummary.lastNightAvg`, `.weeklyAvg`, `.status`, `.baseline.balancedLow/Upper` | `hrv/daily/{from}/{to}` → `hrvSummaries[].lastNightAvg`, `.baseline` |
| Activities | `activities/search/activities?startDate&endDate` → count; `duration` (s) summed per `activityType.typeKey` | same, for the period |
| VO2max | `maxmet/daily/{d}/{d}` → `[].generic.vo2MaxValue` (+ `.cycling`), a new estimate only | `maxmet/daily/{s}/{e}` → `[].generic.vo2MaxPreciseValue` (+ `.cycling`); Me: the same, over years |
| Weight | — (Me: `weight/range/{d}/{d}?includeAll=true` → `dateWeightList[].weight` (grams), `bodyFat`) | `weight/range/{s}/{e}` → first/last, delta |

Today's per-day calls and the shared 28-day ranges, and what is prefetched, are in `android/docs/architecture.md`
§3 and §10.

## 5. Activity detail per type

Sources:

- `/activity-service/activity/{id}` → `summaryDTO` (stats) and `activityTypeDTO.typeKey`.
- `/activity-service/activity/{id}/details` → `metricDescriptors[]` (`key`, `metricsIndex`) and
  `activityDetailMetrics[].metrics[]`. Resolve series **by key, never by position**: the order differs
  per activity.

| Type (`typeKey`) | Key stats (`summaryDTO`) | Charts (`details` keys) |
|---|---|---|
| `running` (+ `treadmill_running`) | distance, duration, moving time, avg pace (`health.md` §5), avg/max HR, `elevationGain`, `averageRunCadence`, `averagePower`, `calories`, `trainingEffect` | HR, pace, elevation, cadence, power |
| `walking`, `hiking` | distance, duration, pace, `steps`, avg HR, `elevationGain`, calories | HR, elevation |
| `open_water_swimming` | distance, duration, pace /100 m, `averageSWOLF`, `totalNumberOfStrokes`, `averageSwimCadence`, `averageTemperature`, avg HR | HR, swim cadence, speed |
| `wakesurfing` (+ `wakeboarding_v2`) | duration, `movingDuration`, distance, `maxSpeed` (km/h), avg speed, avg/max HR, calories | HR, speed |
| `cycling` | distance, duration, avg/max speed (km/h), `elevationGain`, avg HR, power if present | HR, speed, elevation |
| `indoor_rowing`, `rowing_v2` | distance, duration, avg split /500 m (`health.md` §5, meters in both unit systems), then the stats of the machine or the water sport | HR (+ speed on the water) |
| `indoor_cardio` and others | duration, avg/max HR, calories, `trainingEffect`, `steps` if > 0 | HR |

**Map:**

- Draw `details.geoPolylineDTO.polyline[]` (`{lat, lon}`), skipping points where `valid` is false. When the
  details have no track (Garmin can answer them with 404), draw the FIT file's `record` positions instead
  (`ActivityRuns.trackOf`, at most 2,000 points); the Share map image does the same.
- Fit to `minLat/maxLat/minLon/maxLon`, with markers at `startPoint` and `endPoint`.
- Map library: MapLibre with OpenFreeMap tiles (no Google key, no account).
- **Fallback:** if neither the details nor the FIT file have a track of at least 2 points (indoor cardio,
  treadmill), there is no map (`android/docs/design.md` §4).

Charts per sport, laps and HR zones come from the activity's FIT file (`ux-activity-extras.md` §2, §5).

## 6. Non-goals

**Non-goals:**

- Multiple users or accounts, or any OAuth/business-tier flow.
- Writing data back to Garmin, such as uploads or logging.
- Training readiness/status, race predictions, intraday stress/respiration and overnight sleep series,
  because the Personal API lacks them.
- A cloud backend or sync, accounts, analytics or ads.
- Store distribution for now: the app ships through GitHub releases.
- Wear OS.
