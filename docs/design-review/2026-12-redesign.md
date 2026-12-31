# Redesign of the whole app (December 2026)

The decided direction for the new look and structure of Saltboard ([#183](https://github.com/saltboard/saltboard/issues/183)):
what is decided, why, what the critics objected to and what is left out. The app moves there in small steps, so a
screen can still look like its current spec (`docs/ux-*.md`), which describes the app as it is. The rules for code are
in [`android/docs/design.md`](../../android/docs/design.md).

**The images are mockups with synthetic data, not the app.** Where a mockup and the text differ, the text wins; the
known differences are listed under [Mockups](#mockups).

## Goal

A person sees in three seconds how the day is, in half a minute what was different this week or month, and on one page
how they are doing over the years. The app is lively without a drawing on every card, works at 200 % font and in every
language, and keeps every number it has today.

## Three directions

![Three directions side by side, and the chosen one with a colour budget](2026-12-redesign/directions.webp)

| Direction | Idea | Verdict |
|---|---|---|
| A Lagoon Blocks | Each topic is a solid block in a beach colour | Lively and quick to scan, but with every card coloured nothing stands out, and red heart cards read as an alarm |
| B Horizon | The page is the sea; white cards float on it | The most beautiful first screen; the page behind the cards says nothing and costs contrast further down |
| C Surf Print | A poster: huge numbers, stripes, no cards | Strong character; too loud for a daily look, and hard to tell what is tappable |
| **A2 Lagoon Blocks with a colour budget** | A, but colour is limited | **Chosen.** All five critics (a long-time Garmin user, a newcomer, a kitesurfer, accessibility, localization) pick it |

## Rules of the look

- **Colour budget:** one strong hero per screen, at most three topic colours as blocks in one viewport, at least a
  third of the cards neutral. Heart cards are always neutral with a red badge.
- **Seven topics**, each with its own colours and badge shape: activity (sun), sleep (circle), heart (four-sided
  cookie), energy (lying pill), fitness (arch), body (square), water sports (nine-sided cookie). Name and shape
  always come with the colour. In Activities the row's colour means the sport.
- **Topic and data colours never follow the wallpaper.** Wallpaper colours change the page, bars and buttons only, and
  are off by default; a stored choice is kept.
- **One scene in the app**, in the hero of Today, beside the text and never under it. Coloured blocks may carry a
  quiet corner motif.
- **A number has a verdict in words:** Garmin's own word where it has one ("Balanced", "Low"), otherwise "about usual"
  or "3 below usual".
- **Tiles of a row share their height**, and their labels and numbers line up. Heights are minimums.
- **Effective width** = window width ÷ font scale: from 340 dp as drawn; below 340 the tiles of a row stand one under
  the other; below 240 a card, too, holds one item per line.
- **Contrast:** text at least 4.5:1, data shapes at least 3:1 against their card, or an outline that reaches it.
- **Text people read is 14 sp or more**; 12 sp is for axis labels and the attribution.
- **Tap targets** are at least 48 dp; a card with room for it shows a chevron.

## Structure

Four tabs: **Today** (how is my day), **Trends** (what was different), **Activities** (what did I do), **Me** (how am I
doing over the years).

- **Bars.** The top bar is one row: the title opens the picker, the date stands under it, then the arrows. "Updated"
  joins the attribution line, and only when the data is older than 30 minutes. The standard M3E tab bar is the
  default, the translucent bar an option; all four labels always show and the bar never slides away.
  (Which bar is the default today: [ADR 0023](../adr/0023-translucent-bars-by-default.md).)
- **Today.** Steps as the hero with a plain progress bar; the day's newest activity directly under it, with a share
  button; Body Battery and intensity; calories; sleep with its insight line ("Last 7 nights: …"); resting heart rate,
  HRV and stress; the heart rate of the day; quiet rows for blood oxygen and weight. VO2max moves to Me; a row
  appears on the day of a new estimate.
- **Trends.** Week and Month in one tab with a switch. Completed days only, against the same days of the period before.
  Every number that leaves the current Week and Month is in a detail first.
- **Me.** VO2max over all years with yearly medians, fitness age, what changes over the last months, the person among
  their own months (from 12 valid months), all metrics, and "Not recently" for what is long past. During the first
  weeks a card says what appears when.
- **Activities.** Sports ordered by the last 90 days. Sessions of the same sport on the same day with a short break can
  be joined, in Saltboard only and reversible: one row, one page with a table per part, one share image. Joins store
  activity ids only and go on sign-out.

## Wording of the vitals

- Resting heart rate: "53 bpm", "about usual".
- HRV: "44 ms", "last night", "Balanced". Garmin's status belongs to the 7-day average, not to the night. A third of
  the row has no room to say so: TalkBack says it, and the detail draws the average in Garmin's band.
- Stress: "23", "of 100" and the word of Garmin's band.
- At most two lines under a number in a third of a 360 dp row, in every language: status words are short ("Баланс").
- A comparison never sounds medical: Polish uses "niżej niż zwykle", not "poniżej normy".

## Objections and answers

| Objection | Answer |
|---|---|
| The goal line and the rising sea do not read as progress | A thick progress bar with "of 8,000"; the scene is decoration |
| Drawings that are not about my session | One scene in the app; activities open with the track or the numbers |
| The VO2max chart flatters: filled hill, cut axis, first estimate against the best | Labelled axis, no fill, one dot per estimate, medians against medians, running and cycling never mixed |
| "34 % lower" counts an unfinished day | Completed days against the same days before |
| Two HRV values under one name | Each is named; TalkBack says that the status goes with the average, and the detail draws both |
| Values without a time or a verdict | Body Battery names the time of an old sample; every number has its word |
| A new user finds an empty Me | It shows what exists first and says when the rest comes |
| Metrics are not explained | A plain subtitle on the tile where there is room; "About this metric" moves up in the detail |
| Tappable cards are not recognisable | A chevron where there is room; small tiles are tappable as a whole |
| Density is lost in Trends | Each tile opens a detail that holds the full set of numbers |
| Labels, titles and ranges break in German, Polish, Arabic, Japanese | The label has its own line; no ellipsis at 100 %; sentences are whole strings; the scene does not mirror |
| Fixed heights break at 200 % | Minimum heights and the effective width rule |
| Weak contrast in the calendar, stages and week bars | Data shapes at 3:1; stages also differ in height; medium stress is striped |
| The bar covers numbers or slides away | It stays, and the content fades out below it |
| Settings are hard to find | A gear on Me; texts that need a setting link to it |

## Not done, and why

- **Ranks against other people.** Garmin's Personal API has no data of others. Published tables disagree by tens of
  percentile points for the same person, and a watch estimate can be several points off. The person's own months
  give the same feeling honestly.
- **An overall score, grades or advice.** Saltboard shows Garmin's values and is not a coach.
- **BMI**, and body weight as a goal or a warning.
- **A Year view, a basic and a pro mode, search**: later or not at all.
- **Raised contrast and high contrast text** as settings of the topic colours: open for a later step.

## Mockups

| Image | Differences from the decision |
|---|---|
| [Today](2026-12-redesign/today.webp) | Stress shows "of 100" and its band word; HRV also shows its status; sleep speaks of the last 7 nights |
| [Trends](2026-12-redesign/trends.webp) | No "Year" segment; the daily average counts completed days only |
| [Activities and a joined session](2026-12-redesign/activities.webp) | "Longest wave" is a distance; "Keep separate" is a text button |
| [Me](2026-12-redesign/me.webp) | VO2max is a whole number; neutral bars in the third week |
| [Share image of a joined session](2026-12-redesign/share.webp) | The map credit is complete (OpenFreeMap, OpenMapTiles, OpenStreetMap) |
| [Polish, Arabic, Japanese and 200 % font](2026-12-redesign/languages.webp) | At 200 % the top bar scrolls away with the content; Polish as under "Wording of the vitals" |

## Sources

What people report about tracker apps comes from reviews, forums and surveys, which over-represent annoyed users; the
weight given to each is a judgement, not a measurement.

- A redesign that needs more scrolling, or drops features, is the loudest complaint:
  [Garmin Connect 2024](https://gadgetsandwearables.com/2024/04/24/garmin-connect-new-look/),
  [Google Health survey 2026](https://androidauthority.com/survey-reveals-50-percent-users-dont-like-new-google-health-app-3672201),
  [Google's answer](https://9to5google.com/2026/05/27/google-health-roadmap-fitbit-backlash/).
- Tabs by time horizon: [Oura 2025](https://9to5google.com/2025/10/20/oura-app-redesign/).
- Too much data is hard to read: [survey of 56 people](https://arxiv.org/pdf/2209.00838).
- Long-term graphs and joining activities are old wishes:
  [trends longer than a year](https://forums.garmin.com/apps-software/mobile-apps-web/f/garmin-connect-web/408287/see-trends-longer-than-1-year),
  [merging activities](https://forums.garmin.com/apps-software/mobile-apps-web/f/garmin-connect-web/40752/merging-activities).
- Care with sleep scores: [study of 523 adults](https://pmc.ncbi.nlm.nih.gov/articles/PMC11592250/).
- Reference values for VO2max that do not agree with each other:
  [FRIEND](https://pmc.ncbi.nlm.nih.gov/articles/PMC4919021/),
  [HUNT](https://pmc.ncbi.nlm.nih.gov/articles/PMC3654926/).
- Colour blindness: the simulation of Machado, Oliveira and Fernandes (2009) and
  [WCAG 2.2](https://www.w3.org/TR/WCAG22/) for contrast.
