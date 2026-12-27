# Garmin Sleep Coach card

Platform-neutral spec.
Related: `ux-home.md` §3 (data check), §5.5 (Home sleep card and its "Tonight" line), `ux-metric-detail.md` (Sleep
detail), `ux-empty-states.md`.

## 1. Data (verified)

One `GET /sleep-service/sleep/dailySleep?date=` response already loaded for the Sleep detail's Day card holds
everything; the card adds **no request** and therefore no prefetch of its own (prefetch rules unchanged,
`android/docs/architecture.md` §10).

| Field | Meaning |
|---|---|
| `sleepNeed` | Garmin's need for the night that ended on `date` (the wake-up day). |
| `nextSleepNeed` | Same shape, `calendarDate` = `date` + 1: **tonight** when `date` is today. |
| `…SleepNeed.actual` / `.baseline` | Minutes. `actual − baseline` is Garmin Connect's "−20m". |
| `…SleepNeed.recommendedBedtimeStartMins` / `EndMins` | Suggested bedtime, **minutes after local midnight** of the wake-up day: 50 / 70 = 0:50–1:10 am; negative = the evening before; values past 1,440 wrap. |
| `…SleepNeed.sleepHistoryAdjustment`, `hrvAdjustment`, `napAdjustment`, `trainingFeedback` | `NO_CHANGE`, `INCREASING*`, `DECREASING*` (prefix read). |
| `sleepAlignment.status` | `ALIGNED` / `NOT_ALIGNED` are shown; any other key (e.g. `BEHIND` in an older capture, meaning unknown) hides the line. |
| `sleepAlignment.optimalSleepWindowStart/End/MidpointMins`, `lastSleepMidpointMins` | Minutes after local midnight, like the bedtime. The window's length is the baseline need. |

Verified against Garmin Connect's Sleep Coach: the need, the
baseline, their difference and the bedtime window matched Garmin Connect exactly with this reading. Every field is
optional. (Examples in this file are made up.)

## 2. Which night

| Shown day | Night | Label |
|---|---|---|
| Today, `nextSleepNeed.actual` > 0 | coming night | "Tonight" |
| Today, no `nextSleepNeed` | last night (`sleepNeed`) | "Last night" |
| A past day | the night that ended on it (`sleepNeed`), like the Day card | "Night to ‹date›" |

No positive `actual` → no card. The card can show without a night (Garmin sends tonight's need before the watch
synced the night); the Day card then stays hidden as before.

## 3. Sleep detail card (below the Day card)

```text
╭ (moon)  Garmin Sleep Coach                       ⓘ ╮
│         Tonight                                     │  labelMedium, onSurfaceVariant
│ Garmin sleep need                                   │  labelMedium
│ 7h 10m                                              │  displaySmall.metricNumber()
│ −20m vs your baseline 7h 30m                        │  labelLarge; "Same as your baseline 7h 30m" at 0
│ ┌ ⏱ Garmin suggests bed 12:50–1:10 AM ─────────────┐ │  secondaryContainer pill, titleSmall
│ • Lower after recent good sleep                     │  one line per known adjustment
│ Last sleep timing: not aligned with Garmin's window │  labelMedium; ✓ trendGood only when aligned
╰─────────────────────────────────────────────────────╯
```

- Glyph: `Icons.Rounded.Bedtime` in `seriesSteps` on its 16 % tint, clipped to M3E `Cookie9Sided` (like the
  activity glyph). The ⓘ is an M3E `IconButton` (48 dp target) opening a bottom sheet.
- Times follow the **Time format** setting (System = the phone's 12/24-hour setting; `ux-units.md` §6); one AM/PM marker when both ends share it
  (`1:00–1:20 AM`, `11:40 PM–12:20 AM`, `23:40–00:20`). Deltas use a true minus sign.
- Lines without data are left out (no baseline → no delta line; no sane window → no pill; unknown keys → nothing).
  A bedtime window that is empty, reversed or longer than 6 h is treated as not sane.
- Wording stays Garmin's: every figure says "Garmin", no "target", no advice of Saltboard's own, no warning colour
  for "not aligned" (it states a fact).
- TalkBack: header is a heading; the body is one text ("Tonight. Garmin sleep need 7 hours 10 minutes. 20 minutes less
  than your baseline of 7 hours 30 minutes. Garmin suggests bed 12:50–1:10 AM. …").
- The About card keeps the general sleep-need text; the adjustment lines are on this card.

**Info sheet (ⓘ):** Garmin's sleep-need explanation (not medical advice), what the baseline is, what the bedtime
window is, and for the timing check: "Garmin's optimal sleep window: 9:00 PM–4:40 AM" and "Middle of your last
sleep: 4:55 AM · middle of Garmin's window: 12:50 AM".

**Loading / empty:** the card arrives with the Day card (same skeleton); when a refresh fails both
stay, and a first load that fails shows one card with Retry for both (`ux-metric-detail.md` "States"). No separate empty state: no need → no card.

## 4. Home (compact)

The existing evening "Tonight" line (`ux-home.md` §5.5, today from 18:00) gains the window when it is sane:
`Tonight: Garmin sleep need 7h 10m · bed 12:50–1:10 AM`. Nothing else is added to Home.
