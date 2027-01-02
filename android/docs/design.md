# Saltboard — Design spec (Material 3 Expressive)

Read with `docs/product.md` (IA and data are defined there). Target: Compose Material 3 **1.5.0**, Material 3
Expressive. Why M3E and smooth corners: `docs/adr/0017-translucent-bars-and-smooth-corners-on-by-default.md`; why the
bars are translucent by default and the standard ones the other choice: `docs/adr/0023-translucent-bars-by-default.md`.

## 0. Platform facts this spec relies on

- **material3 1.5.0 is stable.** These Expressive components are stable in 1.5.0 (names as in the 1.5.0 API dump; see
  §12): `ButtonGroup`, `ToggleButton`, `SplitButtonLayout`, `TopAppBar(title, subtitle, …)`,
  `MediumFlexibleTopAppBar`/`LargeFlexibleTopAppBar`, `HorizontalFloatingToolbar`, `LinearWavyProgressIndicator`/`CircularWavyProgressIndicator`,
  the `ListItem(onClick, …) { content }` and `SegmentedListItem` overloads, the `shapes = …Defaults.shapes()` overloads of buttons and
  icon buttons, the `Shapes` M3E steps and the `*Emphasized` type roles. These are still **experimental**
  (`ExperimentalMaterial3ExpressiveApi`): `LoadingIndicator`, `ContainedLoadingIndicator`, `PullToRefreshDefaults.LoadingIndicator`,
  `MaterialShapes`/`toShape`/`Morph.toPath`. `AppBarWithSearch` and `ModalBottomSheet` need `ExperimentalMaterial3Api`.
  [release notes](https://developer.android.com/jetpack/androidx/releases/compose-material3)
- `MaterialExpressiveTheme` and `MotionScheme.expressive()` sit in `androidx.compose.material3` and are **stable** (no opt-in).
  [reference](https://developer.android.com/reference/kotlin/androidx/compose/material3/MaterialExpressiveTheme.composable).
  The motion scheme is read through `MaterialTheme.motionScheme`; `LocalMotionScheme` is deprecated.
- **Edge-to-edge is mandatory.** On apps targeting Android 16, `windowOptOutEdgeToEdgeEnforcement` is disabled, and
  **predictive back** system animations are on by default. Apps that target Android 16 no longer receive `onBackPressed`.
  [behavior changes 16](https://developer.android.com/about/versions/16/behavior-changes-16)
- `NavigationSuite` (`material3-adaptive-navigation-suite`) with `NavigationSuiteItem`s shows the M3E **short navigation
  bar** (`NavigationSuiteType.ShortNavigationBarCompact`) when the window is compact and the **wide navigation rail**
  (`WideNavigationRailCollapsed`) otherwise.
  [adaptive nav](https://developer.android.com/develop/ui/compose/layouts/adaptive/build-adaptive-navigation)
- Dynamic color is available on Android 12+. When it is unavailable, Saltboard falls back to a custom scheme.
  [M3 in Compose](https://developer.android.com/develop/ui/compose/designsystems/material3)

Rule: experimental APIs (marked **[exp]** below) are allowed. Isolate each one behind a `Saltboard*` wrapper in
`core/ui/components/SaltboardExpressive.kt` (`SaltboardLoadingIndicator`, `SaltboardPullToRefreshBox`, `ActivityGlyph`, `SaltboardStateIcon`, …), so that an API
change touches a single file. Only this file and, for the type scale, `core/ui/theme/TypeRoles.kt` opt into
`ExperimentalMaterial3ExpressiveApi`.

## 1. Principles

1. **Glanceable hero numbers.** Every card leads with one big number. Context follows in this order: goal,
   delta, qualifier. The chart comes last. You should be able to read the Today screen in 3 seconds at arm's length.
2. **A colour budget.** Colour says what a card is about (topic colours, §2.1), and it is limited so that something
   still stands out: one strong hero per screen, at most three topic colours as filled blocks in one viewport, at
   least a third of the cards neutral. Heart cards are always neutral with a red badge: a red block reads as an alarm.
   Name and badge shape always come with a colour. Screens move to this look one by one
   (`docs/design-review/2026-12-redesign.md`); a screen that has not keeps its series and activity colours.
3. **Motion with purpose.** Motion explains change: period swipes, the goal bar filling, map fit and the container
   transform from a list row to its detail. Nothing loops. Nothing runs for more than 500 ms. Motion respects "Remove animations".
4. **Generous spacing.** Spacing sits on a 4/8 dp grid with 16 dp screen gutters and 12 dp gaps between cards (8 dp in the new look). Each card
   holds one idea. When in doubt, take something out.
5. **Data-ink.** Charts use no borders, 3D or legends when a direct label works. Gridlines are faint, and
   at most 3 of them per chart. Every pixel either encodes data or helps someone read it.

## 2. Tokens

### 2.1 Color

**Brand seed: `#0E7C6B` "Lagoon".** It is a deep teal. It reads as water (wakesurfing, open water) and health without
borrowing Garmin's blue or the clichéd fitness red/green. It also generates a calm neutral palette that suits dense data.

**Two color styles, Calm and Vivid.** Large areas of strong color can be tiring to look at, above all a bright strong card
on a dark page. **Calm**, the default, has less saturated cards in the light theme and deep strong cards with light text in
the dark theme, because brightness counts there more than saturation; badges, bars and lines stay clear in both. **Vivid**
has the saturated cards and, in the dark theme, bright strong ones. The setting is "Colors" in Settings → Appearance
(`ColorStyle`, DataStore `color_style` = `calm` or `vivid`, `AppPreferences.DEFAULT_COLOR_STYLE`; a stored choice is kept,
applied at once).

- `SaltboardTheme` picks **one bundle per style and theme** (`LookColors`: topic colors, extended colors, scheme) and hands
  its parts out. No screen, chart or component asks which style is on; what differs between them is a token.
- Calm's values are all in `CalmColors.kt`; those of Vivid stand in `Color.kt`, `SaltboardColors.kt`, `TopicColors.kt` and
  `SportTones.kt`, and `VividColorsTest` pins them. `TopicColorsTest` holds the limits of both styles in both themes.
- The trend colors, the colors of the parts of joined sessions, the art and the **share image** are the same in both.
- **First frame:** the look settings (color style, wallpaper colors, translucent bars, smooth corners) are read together
  (`AppContainer.look`), and the app draws nothing over the window background until they are there, so a cold start never
  shows a look the person has not chosen. The window background is Calm's page, so with Vivid the light page changes by one
  small step.

**Light or dark** is "Theme" in Settings → Appearance: System (the default), Light or Dark (ADR 0025). The system changes the
app's configuration, so a screen asks `isSystemInDarkTheme()` or takes a token, never the setting.

**High contrast.** With the system's "High contrast text" on, or its contrast at least "Medium" (Android 14 and later),
three things change in both styles, both themes and with wallpaper colors; without them nothing does:

- every card has a 1 dp border in `outline`: `SaltboardTheme.cardBorder`, on `SaltboardCard` and on every card drawn elsewhere
  (`Modifier.cardBorder`, or the `border` of a `Surface` or `Card`);
- quieter text has the text color of its card (`secondaryContent`, `onSurfaceVariant`); marks in a chart that a line must
  stand out from keep theirs (`CardTone.quietMark`);
- grid lines reach 3:1 (`SaltboardTheme.lines`), and so do the other quiet lines, as `outlineVariant` becomes `outline`.

The translucent bars, where they are on, become opaque with the same signal (§11).

`rememberMoreContrast` follows both settings while the app is open, without a permission; `LookColors.withMoreContrast` is
the one place that changes the bundle, so no screen asks for it. The rows of Settings are list items, not cards, and
have no border. `TopicColorsTest` holds the limits and `MoreContrastTest` the switch.

Dynamic color is **off by default** (Settings toggle "Use wallpaper colors", `AppPreferences.DEFAULT_DYNAMIC_COLOR`; a
stored choice is kept) and changes the page, bars and buttons in either style, not the cards. Vivid takes the system's scheme as it is.
In Calm `primary` / `onPrimary` (and `surfaceTint`) are the wallpaper's `secondary` / `onSecondary`: the same family in the same tones
with less saturation, so the contrasts stay. This rule stands only in `CalmColors.kt` (`LookColors.ofWallpaper`); `CalmButtonsTest` checks it
for every hue and for a grey wallpaper. The app's own schemes below follow M3
tonal roles. Regenerate them with Material Theme Builder from the seed and keep these values unless the builder disagrees by more than one tone.
The table has Vivid's values; Calm changes only the roles in the second one.

| Role | Light | Dark |
|---|---|---|
| primary / onPrimary | `#006B5F` / `#FFFFFF` | `#53DBC9` / `#003731` |
| primaryContainer / on | `#74F8E5` / `#00201C` | `#00574D` / `#74F8E5` |
| secondary / onSecondary | `#4A635F` / `#FFFFFF` | `#B1CCC6` / `#1C3531` |
| secondaryContainer / on | `#CCE8E2` / `#05201C` | `#334B47` / `#CCE8E2` |
| tertiary / onTertiary | `#456179` / `#FFFFFF` | `#ADCAE6` / `#153349` |
| error / onError | `#BA1A1A` / `#FFFFFF` | `#FFB4AB` / `#690005` |
| surface / onSurface | `#F7FAF9` / `#171D1C` | `#0E1413` / `#DEE4E2` |
| onSurfaceVariant | `#3F4947` | `#BEC9C5` |
| outline / outlineVariant | `#6F7977` / `#BEC9C5` | `#899390` / `#3F4947` |
| surfaceContainerLow / – / High / Highest | `#F1F4F3` `#EBF0EF` `#E5EAE9` `#E0E3E2` | `#1A2322` `#212B2A` `#2B3534` `#353F3E` |

| Role in Calm | Light | Dark |
|---|---|---|
| primary (and surfaceTint) / onPrimary, 7:1 | `#305C55` / `#FFFFFF` | `#8EBEB6` / `#00201C` |
| outline | `#6C7574`, 4.2:1 on the page | as above |
| background, surface, surfaceBright | `#F0F3F2`, one page color | as above |
| surfaceContainerLow / – / High / Highest | `#EAEDEC` `#E4E9E8` `#DEE3E2` `#D9DCDB` | as above |
| surfaceDim, surfaceVariant, secondaryContainer, outlineVariant | `#D0D4D3` `#D3DEDA` `#C5E1DB` `#B7C2BE` | as above |

Calm's `primary` fills the selected tab, buttons and switches and is the colour of links, so its saturation is about 60 % of a
strong teal's (CIELAB chroma at most 18; Vivid has 30 and 42, `CalmButtonsTest`). It is told from what is not selected by brightness, not
by hue: at least 5.4:1 in light and 5.2:1 in dark on every container, and 4.5:1 as text on `secondaryContainer`, too.
`primaryContainer` (the loading circle, the nightly badge) and `inversePrimary` (the action of a snackbar) are the same in both styles: small, and
mostly shown only for a moment.

The light containers of Calm are as much darker than Vivid's as its page, so an unselected button, a chip or the selected
tab stands out as clearly in both: `surfaceContainer` 1.10:1 on the page, `surfaceContainerHigh` 1.16:1,
`surfaceContainerHighest` 1.24:1 (`TopicColorsTest`).

**Dark surfaces are brand-tinted and stepped** (the hue of the topics must show on a dark page, too). The container
levels are far enough apart that blocks separate from the background: the neutral card (topic colors below) on `surface`
1.21:1, `surfaceContainer` 1.28:1, `surfaceContainerHighest` 1.71:1. `onSurface` stays 8.4:1 and `onSurfaceVariant`
6.4:1 even on `surfaceContainerHighest`. With dynamic color on, the dynamic roles keep the chrome (bars, buttons, surfaces).

**Topic colors.** `SaltboardTheme.topics` (`core/ui/theme/TopicColors.kt`) holds the neutral card and, per topic, the
filled card (`block`), the `accent` with the glyph colour on it (`onAccent`), the chart `series` (the accent) and the
badge's shape. **Every card of the app is the neutral card** (`SaltboardCard`, `MetricTile`) unless its
screen gives it a topic block or the hero tone, so two neutral surfaces never stand side by side. Light and dark, **never** dynamic; feature code names a topic, never a hex value.

**Calm** (badge shapes as in Vivid's table):

| Topic | Light: container, text, quieter text · accent | Dark: container, text, quieter text · accent |
|---|---|---|
| Hero card (one per screen) | `#F9D395` `#402800` `#5D3F0B` | `#67390F` `#FFEAD0` `#E3C4A0` |
| Hero card of Me (`fitnessHero`) | `#BFE3B3` `#082808` `#1F451B` | `#1E4B35` `#E0F5E6` `#B3D3BE` |
| Neutral card | `#FCFCFB` `#182028` `#485058` | `#1A2630` `#E8F0F0` `#B8C4C8` |
| Activity | `#F3DEB8` `#402800` `#6A4F20` · `#9D5E2B` | `#48331F` `#FFE0B0` `#D8B989` · `#E8AA59` |
| Sleep | `#DED6F4` `#201850` `#484076` · `#6D60BE` | `#302C52` `#E0D8FF` `#B9B1DC` · `#978CD5` |
| Heart | the neutral card · `#9A2D26` | the neutral card · `#E0887B` |
| Energy | `#CAE2F5` `#002848` `#2A5070` · `#16549E` | `#17324F` `#D0E8FF` `#A2C0DC` · `#86B9F9` |
| Fitness | `#D4EACB` `#103010` `#385A35` · `#205620` | `#253D2B` `#D0F8C8` `#A8D0A1` · `#93D887` |
| Body | `#E6DFD1` `#302820` `#585047` · `#73604D` | `#3E3833` `#F0E8D8` `#C9C1B3` · `#D0B79E` |
| Water | `#C2EAE0` `#003030` `#235A57` · `#2B736C` | `#1B3D3D` `#B8F8F0` `#90D0C9` · `#69D3C6` |

**Vivid:**

| Topic | Badge shape | Light: container, text, quieter text · accent | Dark: container, text, quieter text · accent |
|---|---|---|---|
| Hero card (one per screen) | — | `#FFC048` `#402800` `#5D3F0B` | `#F0A838` `#301C00` `#4D3108` |
| Hero card of Me (`fitnessHero`) | — | `#88D878` `#082808` `#1F451B` | `#7CCB6C` `#062006` `#1B3E16` |
| Neutral card | — | `#FFFFFF` `#182028` `#485058` | `#1A2630` `#E8F0F0` `#B8C4C8` |
| Activity | Sunny | `#FFD890` `#402800` `#6A4F20` · `#A85800` | `#503000` `#FFE0B0` `#D8B989` · `#FFB040` |
| Sleep | Circle | `#D8D0FF` `#201850` `#484076` · `#6048C0` | `#302860` `#E0D8FF` `#B9B1DC` · `#B0A0FF` |
| Heart | Cookie4 | the neutral card · `#C03028` | the neutral card · `#FF9080` |
| Energy | Pill | `#C0E0FF` `#002848` `#2A5070` · `#0060C0` | `#003060` `#D0E8FF` `#A2C0DC` · `#70B0FF` |
| Fitness | Arch | `#C8F0B8` `#103010` `#385A35` · `#287028` | `#184018` `#D0F8C8` `#A8D0A1` · `#80D870` |
| Body | Square | `#E8E0D0` `#302820` `#585047` · `#786048` | `#403830` `#F0E8D8` `#C9C1B3` · `#D8B898` |
| Water | Cookie9 | `#A0F0E0` `#003030` `#235A57` · `#007870` | `#004040` `#B8F8F0` `#90D0C9` · `#40D8C8` |

The glyph on the accent is `#FFFFFF` in light and `#101818` in dark. Lowest contrast of all topics in either theme
(`TopicColorsTest`):

| Pair | Calm | Vivid | Limit |
|---|---|---|---|
| Text on a topic's card / quieter text | 9.4 / 5.8 | 9.4 / 5.6 | 7 / 4.5 |
| Accent on its own block / on the neutral card | 3.7 / 5.0 | 3.8 / 5.2 | 3 |
| Glyph on the accent | 5.2 | 5.2 | 4.5 |
| Hero: text / quieter text | 8.3 / 5.8 | 8.0 / 5.9 | 7, in Calm 8 / 4.5 |
| Hero of Me: text / quieter text | 8.7 / 6.1 | 8.7 / 6.1 | 7, in Calm 8 / 4.5 |

**Data shapes** (bars, lines, calendar days, stages) reach at least 3:1 against their card, or have an
outline that does. The badge of a hero is drawn in its text colour, and so is the chart on the hero of Me (`ChartInk`);
its dots, which can be hundreds, have the quieter text colour, at 80 % when they crowd.
`topics.data` holds the shades of parts of one whole, which no topic has: the sleep stages on the sleep block and the resting
share of stress and of calories and the moderate intensity minutes on the neutral card; and what is drawn on the hero:

| Token on the hero | For | Calm: light, dark | Vivid: light, dark |
|---|---|---|---|
| `heroBar` / `onHeroBar` | the bars of a week and the numbers in them | `#95521F` / `#FFFFFF`, `#E8AA59` / `#301C00` | `#A05000` / `#FFFFFF`, `#7A3E00` / `#FFFFFF` |
| `heroDay` / `onHeroDay` | the days at the goal of a month with their numbers, dots and legend; the filled part of the steps bar | `#402800` / `#F9D395`, `#E8AA59` / `#301C00` | `#402800` / `#FFC048`, `#301C00` / `#F0A838` |
| `heroTrackStrength` | how far the empty part of the steps bar (`topics.heroTrack`) goes from the card to its text | 0.24, 0.15 | 0.24, 0.24 |

| Shade | Calm: light, dark | Vivid: light, dark |
|---|---|---|
| Sleep: deep | `#221B68`, `#C5BFE8` | `#2C1C88`, `#CFC6FF` |
| Sleep: light | `#7967CA`, `#7F75B9` | `#7A62D8`, `#8878D8` |
| Sleep: REM | `#4B3CA2`, `#9E94D8` | `#4C34B0`, `#A898F8` |
| Sleep: awake | `#A05D24`, `#E5AD66` | `#A85800`, `#FFB040` |
| Stress at rest | `#638EBC`, `#6383AA` | `#5C94D0`, `#5E8CC4` |
| Calories at rest | `#AD8250`, `#9C7843` | `#C08747`, `#987239` |
| Moderate minutes | `#6B9C65`, `#4F8A55` | `#5EA050`, `#478C40` |

`topics.inner` is the tone of a tile inside a neutral card (Calm `#EDF0F2`, dark `#263541`; Vivid `#EEF1F4`, dark `#263541`),
so it never mixes the greenish surface steps with the blue-grey card. Shades that lie beside each other also differ by height, stripes or
a gap, and by name in the legend (`SaltboardStackedBar`).
**Longest run, fastest lap.** `SaltboardColors.longest` is the amber of their number disc and of their line on the map: Calm
`#C97C0A`, dark `#DB7C00`; Vivid `#C98000`, dark `#D08A00`. At least 3:1 on the neutral card, and no topic or sport looks
like it to a color-blind person (at least 10 apart, `TopicColorsTest`). The share image has Vivid's.
A **number on a disc** of any color (laps, runs, parts) is black or white, whichever contrasts more (`discInk`), at least 4.5:1.

Color-vision check (Machado 2009, full severity, ΔE76, a pair under 10 looks alike): in **Calm no two topic badges and no
two sport badges look alike** (the closest are 10.2 and 11.1 apart), because their lightness differs in steps; the pale cards
under them still do. In **Vivid** some do, above all **sleep and energy** (0.5 apart for deutan in light, 3 in dark). So in
both styles the badge shape and the name are required, not decoration, and no chart tells two topics apart by color alone.
The badges of Calm are no quieter than this, because less saturated ones look alike again to a color-blind person and pale ones
lose their shape on tiles and rows.
The test lists every such pair per style; heart and energy, side by side in the vitals row, stay at least 52 apart (Vivid 61).

**Data-series colors.** `SaltboardColors.seriesSteps` / `seriesBattery` are fixed identity colors for data, like
the activity colors: they **never** follow dynamic color and never come from `secondary`/`tertiary`, so charts never turn grey
in dark mode and with a low-chroma wallpaper. The metric details use one each for steps
and Body Battery; calories and intensity minutes have the accent of their topic and a shade of `topics.data`. `seriesSteps` is the brand teal and is also the default chart series color and the
"today / selected bar" accent. Charts always carry labels, so color is never alone.

| Token in Calm | Light | Dark | Contrast on the neutral card, light / dark |
|---|---|---|---|
| `seriesSteps` | `#297E6E` | `#67CFBA` | 4.8 / 8.2 |
| `seriesBattery` | `#3271C3` | `#7F9FDE` | 4.8 / 5.8 |

| Token in Vivid | Light | Dark | Light contrast (`surface` / `surfaceContainerHighest`) | Dark contrast (`surfaceContainer` / `surfaceContainerHighest`) |
|---|---|---|---|---|
| `seriesSteps` | `#00806E` | `#2DE0C4` | 4.6 / 3.8 | 8.7 / 6.5 |
| `seriesBattery` | `#1F6FD1` | `#7AA7FF` | 4.7 / 3.8 | 6.1 / 4.6 |

All ≥ 3:1 (graphics). WCAG 2.x formula. Color-vision check of Vivid (Machado 2009 simulation at full severity, CIELAB ΔE76, smallest pair):
dark 55 protan, 49 deutan, 23 tritan (steps–battery, which also differ in lightness); light 46 / 58 / 14. Tonal roles such as
`#53DBC9`, `#B1CCC6`, `#ADCAE6` score 3 / 5 / 6, i.e. indistinguishable. Re-run both checks on any changed value.

**Semantic trend colors.** These are `SaltboardColors` in a `CompositionLocal` and are not part of `ColorScheme`. Each one is ≥ 4.5:1 on `surface` and on
`surfaceContainerHigh`. Values were checked with the WCAG formula: light ≥ 5.6:1, dark ≥ 8.4:1.
Never use color alone: always pair it with an arrow icon (↑ ↓ →) and a word ("Better", "Lower", "Steady").

| Token | Light | Dark | Use |
|---|---|---|---|
| `trendGood` | `#1A6B3C` | `#7DDB9B` | HRV balanced, resting HR down, goal met |
| `trendNeutral` | `#5A6461` | `#BEC9C5` | no meaningful change |
| `trendWarn` | `#8A5000` | `#FFB870` | unbalanced, slightly off |
| `trendBad` | `#B3261E` | `#FFB4AB` | poor, low |

"Good" is a direction that depends on the metric: lower resting HR is good, and higher HRV is good.

**Activity colors.** Hues come from the Okabe-Ito color-blind-safe set and are tuned for M3 tone. Every activity color always
appears with a **type icon**. Use these colors only for graphics (≥ 3:1 required). Text always uses `onSurface`.

| Type (`typeKey` group) | Calm: light, dark | Vivid: light, dark | Icon (Material Symbols Rounded) |
|---|---|---|---|
| Run (running, treadmill) | `#A7602C`, `#E1A36B` | `#B35900`, `#FFB067` | `directions_run` |
| Bike (cycling*) | `#02406E`, `#BCDAFF` | `#0061A4`, `#9ECAFF` | `directions_bike` |
| Swim (open water, pool) | `#357999`, `#619EBA` | `#00739A`, `#7FD0F5` | `pool` |
| Water sports (wakesurf, wakeboard, surf, kite, wing and foil, SUP, kayak, sailing, water ski, rowing) | `#17654F`, `#69C8A5` | `#007A5E`, `#5FE0B4` | `surfing` |
| Walk / hike | `#604F91`, `#BCAEE2` | `#6750A4`, `#CFBCFF` | `hiking` |
| Strength / cardio (strength, HIIT, yoga, indoor cardio machines: rowing machine, elliptical, stair climber) | `#8C3D6D`, `#F4B3D6` | `#A03B7A`, `#FFAEDA` | `fitness_center` |
| Other | `#6C7472`, `#909895` | `#5A6461`, `#BEC9C5` | `exercise` |

Activity colors **do not** follow dynamic color. They are identity colors.

**Sport tones.** In the activity list the row's colour means the sport: `SaltboardTheme.topics.of(group)` (`SportTones.kt`) is a
pale tone of the activity color, and the badge on it is filled with the activity color itself, its icon in the tone. Paler
than the topic blocks, because a list can hold one sport from top to bottom; the rest of that screen stays neutral.

**Calm:**

| Sport | Light: container, text, quieter text | Dark: container, text, quieter text |
|---|---|---|
| Run | `#F4E4CA` `#402800` `#6A4F20` | `#44311B` `#FFE0B0` `#D8B989` |
| Bike | `#DAE8FA` `#002848` `#2A5070` | `#19324C` `#D0E8FF` `#A2C0DC` |
| Swim | `#D1ECF5` `#00303F` `#22566A` | `#1C3A48` `#C6ECFC` `#98C4D6` |
| Water sports | `#CBEFE6` `#00302A` `#215A50` | `#1E4138` `#B8F8E4` `#90CDBB` |
| Walk / hike | `#E7E2FA` `#241A50` `#4B4378` | `#353052` `#E6DEFF` `#BDB4DE` |
| Strength / cardio | `#F7DFE9` `#451030` `#70395A` | `#482A3E` `#FFDDEF` `#DDB1CB` |
| Other | `#E2E7E5` `#1D2725` `#47524F` | `#2F3736` `#E2EAE7` `#B4C0BC` |

**Vivid:**

| Sport | Light: container, text, quieter text | Dark: container, text, quieter text |
|---|---|---|
| Run | `#FFE9C6` `#402800` `#6A4F20` | `#4A2F0A` `#FFE0B0` `#D8B989` |
| Bike | `#D5E7FF` `#002848` `#2A5070` | `#0A3158` `#D0E8FF` `#A2C0DC` |
| Swim | `#CAEEFA` `#00303F` `#22566A` | `#073B4F` `#C6ECFC` `#98C4D6` |
| Water sports | `#C2F3E7` `#00302A` `#215A50` | `#044438` `#B8F8E4` `#90CDBB` |
| Walk / hike | `#E6DFFF` `#241A50` `#4B4378` | `#352C5E` `#E6DEFF` `#BDB4DE` |
| Strength / cardio | `#FFDFED` `#451030` `#70395A` | `#4F2441` `#FFDDEF` `#DDB1CB` |
| Other | `#E4E9E7` `#1D2725` `#47524F` | `#2C3836` `#E2EAE7` `#B4C0BC` |

Lowest contrast of all sports (`TopicColorsTest`): text 9.4:1 in Calm and 9.3:1 in Vivid, quieter text 6.1:1, badge on its row
3.8:1 and 4.0:1. In Vivid some badges look alike to a color-blind person, so the icon and the name are required.

The activity's own screen and the view of joined sessions have one **strong card** in the same hue, `heroOf(group)`, as
strong as the hero of Today (in dark Calm as deep); everything under it is neutral. Its badge is filled with the text colour.

**Calm:**

| Sport | Light: container, text, quieter text | Dark: container, text, quieter text |
|---|---|---|
| Run | `#F4CA9E` `#402800` `#5C3B0C` | `#673722` `#FBE8DD` `#DDBFAE` |
| Bike | `#B6D6F9` `#002848` `#16406A` | `#22466B` `#DDEDFF` `#B5CAE1` |
| Swim | `#A8DCEF` `#00303F` `#0E4658` | `#1B4C5D` `#DAF2FB` `#ACCEDB` |
| Water sports | `#9DE3D1` `#00302A` `#0C483E` | `#0B4F42` `#DCF5ED` `#ADD0C6` |
| Walk / hike | `#D4CBF9` `#241A50` `#413772` | `#463B70` `#EBE8FF` `#C8C3E0` |
| Strength / cardio | `#F6C1D9` `#451030` `#672C50` | `#60354B` `#FCE6F0` `#DCBDCC` |
| Other | `#C9D6D2` `#1D2725` `#3B4643` | `#3A4745` `#E8EFEC` `#B8C4C0` |

**Vivid:**

| Sport | Light: container, text, quieter text | Dark: container, text, quieter text |
|---|---|---|
| Run | `#FFBC70` `#402800` `#5C3B0C` | `#F2A650` `#301C00` `#4C300A` |
| Bike | `#94C8FF` `#002848` `#16406A` | `#82BAF6` `#001E38` `#0E3456` |
| Swim | `#7DD6F4` `#00303F` `#0E4658` | `#68C6E8` `#002430` `#0A3A4A` |
| Water sports | `#5CDCC0` `#00302A` `#0C483E` | `#4CCBB0` `#002620` `#093E35` |
| Walk / hike | `#C6B6FF` `#241A50` `#413772` | `#B6A4F6` `#1A113F` `#352B62` |
| Strength / cardio | `#FFACD4` `#451030` `#672C50` | `#F09AC6` `#360A25` `#562242` |
| Other | `#BECBC7` `#1D2725` `#3B4643` | `#ADBBB7` `#141C1A` `#303A37` |

Lowest contrast (`TopicColorsTest`): 8.1:1 in Calm and 8.0:1 in Vivid, quieter text 5.4:1 and 5.7:1.

Groups come from `ActivityGroup.fromTypeKey`: indoor cardio machines by their exact Garmin keys (`indoor_rowing`,
`elliptical`, `stair_climbing`), the rest by words of the key; treadmill and indoor cycling stay with running and
cycling, and `rowing` on the water stays a water sport. A type can have its own Material icon in its group's color
(`activityTypeIcon`): both rowing types show `rowing` (a rower), so neither looks like a surfer or a dumbbell.

### 2.2 Typography

- **Font: Roboto Flex**, a variable font under the OFL. Bundle it in `res/font/roboto_flex.ttf` for offline use. Do not use
  downloadable fonts. Pass it through `Typography(fontFamily = SaltboardFontFamily)` (material3 1.5.0), which sets all 30 roles:
  the 15 baseline roles and the 15 `*Emphasized` roles used by M3E components.
- **Numbers use the emphasized roles**: `metricNumber()` maps a baseline role to its `*Emphasized` counterpart of the same size and
  adds `tnum` and weight 600. Card and bar titles may use `title*Emphasized`. Body text never uses an emphasized role.
- **Numbers always use tabular figures**: `fontFeatureSettings = "tnum"`. They must not jitter while counting up or swiping.
- Base scale (sp, size/line height): Display 57/64, 45/52, 36/44 · Headline 32/40, 28/36, 24/32 ·
  Title 22/28, 16/24, 14/20 (Medium) · Body 16/24, 14/20, 12/16 · Label 14/20, 12/16, 11/16 (Medium).

| Element | Role | Tweaks |
|---|---|---|
| Hero number (the steps on Today) | `displayLargeEmphasized` (`metricNumber()`) | weight 600, `tnum` |
| Card hero metric | `displaySmallEmphasized` (`metricNumber()`) | weight 600, `tnum` |
| Totals row value | `headlineMediumEmphasized` (`metricNumber()`) | weight 600, `tnum` |
| Tile value | `headlineSmallEmphasized` (`metricNumber()`) | weight 600, `tnum` |
| `MetricTile`: label, value, unit and status line | `titleSmall`, `headlineMediumEmphasized` (`metricNumber()`), `bodyMedium`, `bodyMedium` | 14 sp is the smallest text to read in the new look; 12 sp only for axis labels and the attribution |
| Unit next to a number ("km", "bpm", "h") | `titleMedium` | `onSurfaceVariant`, weight 400, baseline-aligned (`Modifier.alignByBaseline()`), 4 dp gap |
| Card title ("Sleep") | `titleMedium` | `onSurface` |
| Qualifier / delta ("Good · ↑ 4") | `labelLarge` | trend color |
| Secondary stat label ("Avg HR") | `labelMedium` | `onSurfaceVariant`, sentence case |
| Chart axis labels | `labelSmall` | `onSurfaceVariant`, `tnum` |
| Body/explanations (sheets) | `bodyLarge` / `bodyMedium` | — |
| Title of the main top bar ("Today", "This week", "Dec 21") | `titleLarge` | `tnum`; smaller down to `titleMedium`, then it wraps |
| Date under it ("Wednesday, Dec 23") | `bodyMedium` | `onSurface`; wraps |

Unit rule: a unit is **at least two type-scale steps smaller** than its number and never bold.
Durations are written `7h 32m`, with each unit set smaller. Use emphasized/expressive weights (600) only for numbers and
never for body text.

### 2.3 Shape, spacing, elevation

- **Corners:** the theme passes an explicit scale (`saltboardShapes`, `core/ui/theme/Shape.kt`) that is concentric with
  the corners of the display (`RoundedCorner`, 40 dp where none is reported), so nested shapes share their centre: large
  for cards = display − 16 dp gutter (20 to 32 dp), medium for list thumbnails and inner tiles = card − 16 dp padding (at
  least 12 dp), extraLarge for the hero, insight messages, dialogs and the map's bottom corners = card + 8 dp (at most
  40 dp); a sheet has the display's own radius (`saltboardSheetShape`). Small controls keep fixed steps: extraSmall 4 for
  tooltips and the chart scrubber, small 10 for chips and the inner tiles of stat grids; full for rings, FAB and badges.
  The M3E steps `largeIncreased` (card + 4), `extraLargeIncreased` (hero + 4) and `extraExtraLarge` 48 are available. Activity glyph containers use
  `MaterialShapes.Cookie9Sided` **[exp]** through `ActivityGlyph`; empty and error states put their icon in a `Cookie12Sided`
  (`SaltboardStateIcon`). Interactive controls use the `shapes = …` overloads with the app's shapes (`saltboardButtonShapes()`,
  `saltboardIconButtonShapes()`, `saltboardToggleButtonShapes()`, `saltboardConnectedButtonShapes(index, count)` in
  `core/ui/components/ComponentShapes.kt`: the M3E defaults, always with circular corners) so they morph on press or check.
- **Round ends or smooth corners: by shape, not by size** (ADR 0024). A corner radius of half the shorter side is a
  half circle, always. A smaller radius follows "Smooth corners", whose smoothing fades out over the last tenth before
  that half, so a radius that grows into a half circle (the press morph of a settings row) never jumps.
  - **Fully rounded, always round ends:** buttons, icon buttons, toggles, pill labels, badges, skeleton lines, bars and
    tracks with round ends, the floating tab bar with its lens (concentric, so the lens's inset is even all the way round),
    the round top of the beach on the steps card. On such an element smooth long sides make the ends look pointed and the
    middle thick.
  - **Rounded rectangles, follow the setting:** cards, tiles, sheets, dialogs, menus, the map, filter chips, tooltips,
    chart bars whose corners are smaller than half their width. A low row whose radius reaches half its height is fully
    round, by the rule: a 64 dp row on a phone with a display corner of 48 dp or more.
  - **Mixed shapes**, such as an option at the end of a connected toggle or the first part of a stacked bar, have a half
    circle outside and their small corners inside.
  - **One kind of corner per element**, through press, selection and the morph between them. Material morphs only between
    shapes of one kind and otherwise jumps halfway, and it takes the pressed and checked steps of buttons from the
    theme's scale. So the steps of a button or toggle are circular, the small ones too.
  - **In code:** `SaltboardCorners.Full` for a pill or a disc; `SaltboardCorners.Circular.shape(…)` for a pill whose
    radius stays when it grows (`CardChip`, the tab bar); `ComponentShapes.kt` for buttons and toggles;
    `SaltboardTheme.corners` for everything else. On a canvas `SaltboardTheme.corners` is right for both, because
    `SmoothCorners` draws a corner of half the shorter side as a half circle.
- **Smooth corners (experimental, #42):** a corner style (Settings → Appearance → "Smooth corners
  (experimental)", DataStore `use_smooth_corners`, on by default, a stored off is kept, applied at once). With it on, every corner of a rounded rectangle keeps
  its radius but is drawn with continuous curvature (a "superellipse" corner): `CornerRounding(radius, 1.0)` of
  `androidx.graphics.shapes` (the library `MaterialShapes` is built on, already part of material3): two flanking curves
  ease from the straight sides towards the circle of the same radius and meet at the corner's middle, so the curvature
  never jumps and the corner starts 2 × radius from the vertex. Smoothing 1 (the library's maximum) because at the same
  radius smaller values barely show: at 0.6 the outline leaves the circular arc by under 1 % of the radius (a third of a
  pixel on a card), at 1 by up to about 3 %, most visible on sheets, dialogs, the hero card and the
  cards; the apex stays on the arc, so no corner looks sharper. Where a side is too short, the library gives up
  smoothing before radius.
  - **One source.** `SaltboardCorners` (`core/ui/theme/SaltboardCorners.kt`, read as `SaltboardTheme.corners`) builds every
    rounded shape: the theme's scale (`follow(Shapes)`), `shape(radius)`, `Full`, component shapes (`follow(shape)`
    rebuilds an M3 default with the same corner sizes), and for canvases `roundRectPath(rect, radii)` and
    `fillRoundRect(…)` (chart bars, tooltips, reference chips, the tab bar's lens, the share image's map credit). `ArchitectureRulesTest` fails on a `RoundedCornerShape`, `CircleShape`, `drawRoundRect`,
    `RoundRect` or `CornerRadius` anywhere else, and `ButtonShapeRulesTest` on a button or toggle with
    a shape of its own. With the option off it returns exactly the circular shapes.
  - **Smooth shapes are `CornerBasedShape`s** (`SmoothCornerShape`), so M3 can `copy` them (top-only sheet shapes,
    segmented list items) and animate between their sizes (`lerp`: the press morph of list items).
  - **Performance.** Outlines are cached by size and radii (256 entries, `SmoothCorners`); a shape is built once per size
    it is drawn at, then reused while scrolling.
  - **Not covered:** M3 parts that take no shape and draw their own round ends or circle, as the rule asks (the `Switch` track and thumb, the radio button, `Badge`, the M3E navigation bar's indicator,
    slider, progress indicators, date picker day cells), and `MaterialShapes` (cookie and burst shapes, which have no
    rectangle corners).
- **Spacing:** 4, 8, 12, 16, 24, 32, 48 dp. Screen gutter 16 (24 at medium width or wider). Card padding 16.
  Card-to-card gap 12. Section gap 24. Number-to-label gap 4.
- **Elevation:** show hierarchy with tonal surfaces and corner size, not shadows (M3 Expressive containment). Cards are `Card`
  (filled, the neutral card of §2.1, `large`) at 0 dp. The strong card of Today, Trends and Me is a `HeroCard` (a hero
  tone, `extraLarge` corners); tiles inside cards use `surfaceContainer` blocks; insight messages use
  `secondaryContainer` with icons and text in `onSecondaryContainer`. No `ElevatedCard`.
  The top app bar takes `surfaceContainer` when scrolled. Sheets sit at level 1 tone.

### 2.4 Motion

- Root: `MaterialExpressiveTheme(motionScheme = MotionScheme.expressive())` (stable). Components pick up
  spring specs automatically. Every hand-written animation takes its spec from `MaterialTheme.motionScheme`: no `tween(…)`, no `spring(…)`.
- Navigation: pushed screens slide in a quarter width (`defaultSpatialSpec`) and fade (`defaultEffectsSpec`); switching tabs only fades.
- Use the **expressive** springs (`defaultSpatialSpec`, `fastSpatialSpec`) for spatial moves: goal bar fill, card expand
  and the shared-element transition from row to detail. Use `defaultEffectsSpec` for color and alpha, because it does not overshoot.
- **New colours do not fade.** A new colour scheme (wallpaper colours, Calm and Vivid, light and dark, more contrast)
  reaches the whole page in one frame; only selecting fades. The theme does it for every component
  (`core/ui/theme/NewColors.kt`): while a new scheme arrives, the effects springs are snaps, and the two frames that
  the snaps take to arrive are not drawn. So every colour animation, also a hand-written one, takes an effects spec of
  `MaterialTheme.motionScheme`: one with a spec of its own would lag behind the page. A dialog or a sheet is a window of
  its own: its colours snap as well, but it may show those two frames.
- Number count-up runs 400 ms with `animateIntAsState(fastSpatialSpec)` and **only on first load**, never on refresh.
- When `Settings.Global.ANIMATOR_DURATION_SCALE == 0`, all values snap. Read it only through
  `rememberAnimatorDurationScale()`, which follows the setting while the app runs.
- Predictive back (M3 predictive-back motion; `navigation/PredictiveBackFrame.kt`, math in
  `core/ui/components/PredictiveBackTransform.kt`, unit-tested). While the back gesture is dragged on a pushed screen
  (activity detail, metric detail, Day, filtered activities, Settings, licences, Share), the screen becomes a card: it
  scales to **90 %**, moves away from the edge the swipe started at by `width / 20 − 8 dp`, follows the finger up or
  down by at most **24 dp**, and its corners round to `shapes.extraLarge` (28 dp). Progress goes through Material's
  predictive-back curve (`CubicBezierEasing(0.1, 0.1, 0, 1)`). The screen beneath is already composed by the
  `NavHost`: it is dimmed with the `scrim` colour at 20 % and slides in from a 4 % parallax offset. On **commit** the
  card keeps moving (10 % of the width further, to 95 % of its size) on `motionScheme.fastSpatialSpec()` and fades on
  `fastEffectsSpec()`, while the screen beneath settles; on **cancel** the progress springs back on
  `fastSpatialSpec()` (a small expressive bounce past full size). Tabs keep a cross-fade with the gesture.
- System back is never intercepted: the `NavHost` handles the gesture (its predictive transitions are "none" /
  "keep" for pushed screens) and the card is drawn by observing the activity's `NavigationEventDispatcher`.
  `PredictiveBackHandler` stays for in-screen overlays only (the full-screen map). Bottom sheets use
  material3's own `ModalBottomSheet` predictive back (the sheet shrinks with the gesture); dialogs use the
  platform's. `android:enableOnBackInvokedCallback="true"` is set in the manifest.
- With "Remove animations" there is no card: the gesture pops at once.
- Container transform: an activity row (Activities, Today, Day) grows into the activity detail and shrinks
  back into it (`saltboardSharedContainer`, `sharedBounds` on `defaultSpatialSpec`, the content scaled, not re-measured);
  list and detail only cross-fade meanwhile. A predictive back gesture uses the card instead.
- Press feedback on activity rows: the glyph morphs `Cookie9Sided → Circle` (`fastSpatialSpec`).
- **Paging** (Today, Trends, the metric details, Share's designs): only through `SaltboardHorizontalPager`
  (`core/ui/components/SaltboardHorizontalPager.kt`; `ArchitectureRulesTest` forbids a raw `HorizontalPager` or a
  hand-written swipe gesture elsewhere; chart scrubbing, the floating tab bar and the rows of "Arrange Today" are no paging). The screens that step through days, weeks or months host it through one
  `SaltboardPeriodPager` (same file): page 0 is the current period at the end, a settled swipe tells the screen
  its page, and a page change from the screen (arrows, picker, `⟲`, "Show day") springs the pager there. A release settles on `fastSpatialSpec` with the release velocity: the
  scheme's stiffest, least damped spatial spring, so the page lands quickly with a lively bounce (`defaultSpatialSpec`
  barely overshoots on a full-screen move and settles slowly); the target page is foundation's (the nearest page, or the next one in the fling's direction
  above 400 dp/s). Foundation's snap fling stops a spring at the target, so the pager settles with its own fling: the
  overshoot past the page goes through the soft limit `limit × tanh(excess / limit)`, the limit being 3 % of the
  page width and at most 12 dp (one clear bounce, close to the limit on a swipe; the swing back is under 1 % of the
  page). Every settle ends exactly on the page, also at the first and last page, where the overshoot runs into the
  end (#147). Arrows, pickers and `⟲` use the same spring (`springToPage`; more than 3 pages away it jumps).
  Where a screen changes what its pages are (Trends: weeks or months, `series`), the pager stands on the new page in
  the same frame and the page changes in place.
- **Edge spring** (`EdgeSpring`, `core/ui/motion/EdgeSpring.kt`; the pager, the scrolling chip rows of Activity
  detail and the Activities filters, and connected button groups that scroll, §4.1): a user drag past either end
  stretches the surface from the end the content ran out at, about 20 % of the pull at first and at most 6 % of its
  width (`tanh` soft limit, close to the platform's stretch). On release it springs back at once on
  `fastSpatialSpec`, without waiting for the pager's settle, and stops at rest (never shrinks). Dragging back takes
  the stretch back first; a fling back only relaxes it. It is drawn only (`graphicsLayer`, no layout change),
  mirrors correctly in RTL and also works on a row whose chips fit. It is a nested scroll connection, not a
  foundation overscroll effect: an overscroll effect in progress makes foundation take a touch before the touch
  slop, which stopped the pages' lists from scrolling up and down (#147), so the pager and the rows take none
  (`overscrollEffect = null`). "Remove animations": no overshoot and no stretch. Haptics: §8.

## 3. Component inventory

| Need | Compose API | Status |
|---|---|---|
| Theme | `MaterialExpressiveTheme`, `dynamicLight/DarkColorScheme` | stable |
| App nav (Today · Trends · Activities · Me) | `NavigationSuite` + `NavigationSuiteItem` in the app's own `TabBarShell` (§4): short navigation bar on phone, wide navigation rail ≥ 600 dp; filled icon when selected, outlined otherwise; every tab with its label (§4.1). By default the floating tab bar stands in their place at every width (§11) | stable |
| Top bar (Today, Trends, Activities, Me; Day, Arrange Today and the list of all metrics, metric details, an activity and joined sessions with a back arrow, the last two with their own menu for `⚙`) | `SaltboardMainTopBar`: title with `arrow_drop_down` and the whole date under it, one button that opens the picker; then `‹` `›` with `saltboardIconButtonShapes()` (morph on press), and `⟲` off the current period where there is room. On Me the person's glyph before the title (40 dp, on the water block), and the channel badge and `⚙` at the end; with large text in a narrow window (effective width under 240 dp) the badge stands under the date, which needs the width. On the page's colour, no divider, no change of colour on scroll. Laid out in the app, not with M3's `TopAppBar`: its fixed height cuts large text, and it has no place for the arrows under the date. Three forms by effective width (§4.1). Title and date slide on a change of period (`fastSpatialSpec`, `defaultEffectsSpec`). Spec: `docs/ux-period-navigation.md` §1 | custom |
| Top bar (Settings and its screens) | `SaltboardTopAppBar` in `SaltboardSubPage`: `MediumFlexibleTopAppBar` with `exitUntilCollapsedScrollBehavior` (large title collapsing on scroll), the channel badge (`ChannelBadge`) under the title | stable |
| Period pickers | Day and Week: `DatePickerDialog` (+ "Today" / "This week"); Month: `SaltboardMonthPicker` (`AlertDialog`, year row + 3×4 grid of `ToggleButton`s; the selected month is checked and morphs). No in-content stepper | stable |
| Period swipe | `SaltboardPeriodPager` on `SaltboardHorizontalPager` (reverse, current page = latest) on Today, Trends and the metric details (§2.4); arrows, picker and `⟲` spring the pager there (`springToPage`); title animates with `AnimatedContent` (`fastSpatialSpec` slide + `defaultEffectsSpec` fade). The new page, and the preview during the swipe, opens at the reader's place (same first card and offset, `PagedScrollMemory`); only a tab reselect goes back to the top | stable |
| Metric tile | `MetricTile` in a `MetricTileRow` (`core/ui/components`): neutral card, `CardHeader` with a `TopicBadge`, number, `StatusLine`s; one height, labels and numbers aligned (§4.1), one TalkBack stop. Used by the vitals row; elsewhere `Card` (filled) for most; tonal hero (`surfaceContainer`, `extraLarge`); `OutlinedCard` for empty/locked cards | stable |
| Two tiles side by side | `MetricTilePair`: `MetricTile` or `TopicTile` (a tile with content of its own); the label stands beside the badge while every label of the pair fits there (`CompactLayout.pairForm`) | stable |
| Goal bar | `GoalBar` (straight) and `WavyGoalBar` (`LinearWavyProgressIndicator`, still) on a track of the same hue | stable / [exp] |
| Parts of one whole | `SaltboardStackedBar`: 2 dp gaps, each part with its colour, height and fill (plain or striped); `SegmentSwatch` in the legend | custom |
| Curve of a day | `DayCurve`: 24 hours wide, highest and lowest value marked, a dot at the last sample, dots for the hours to come; it stands at the bottom of a card, and a day that is over is drawn a little narrower, so that the round corner cuts neither the end of the line nor its dot | custom |
| Quiet row | `QuietRow`: an outlined row on the page's colour with glyph, name, value and small dated text; `QuietLink`: the same row that leads somewhere, with an icon and no value | stable |
| Dots of a small group | `DotPlot`: one dot per value on an axis, equal ones on each other, one marked by its shape and label; the whole plot is the tap target (the own months of Me) | custom |
| Bars of a week or month | `PeriodBars`: from zero, one slot per day, the value in its bar, above it or left to the touch, a dashed line for a goal, today as an outline (steps and nights of Trends) | custom |
| Calendar of a month | `MonthCalendar`: a filled Sunny shape at the goal, else a ring with a thick arc for the share, a dot, a frame for today; `PeriodLegendItem` explains the marks | custom |
| Rows of a list card | `RowsCard` with `MetricTextRow` or `MetricListRow`: badge, title, small text and a value at the end, each row a button of its own (Trends, Me) | stable |
| Small chart of a tile | `SmallLine` (gaps in the data break it, a dot at the end, a band for the usual range) and `SmallBars`: no axis; the values that matter are written beside them, and TalkBack reads those | custom |
| Status chips (HRV "Balanced") | `AssistChip` (non-clickable → `SuggestionChip`) with trend-color leading icon | stable |
| Activity filters | `ChoiceChip` row: the period, every sport, a chip per sport with its time, "More sports" with a sheet (`docs/ux-activities.md` §3) | stable |
| Activity rows | `ActivityRow`: `SaltboardCard` in the sport's tone (§2.1) with `ActivityLine` (glyph, name, date and time, duration and distance, key value with its name, `rowMetric`) and a chevron; the card of Today uses the same line | custom |
| Month group headers | sticky `stickyHeader` with `titleLarge` and the month's number and time at the end (`BesideOrBelow`); with translucent bars a part of the top bar while it is stuck (§11) | stable |
| Metric explanation | `ModalBottomSheet` opened by tapping the card's `ⓘ` | stable |
| Refresh (user pull) | `SaltboardPullToRefreshBox`: `PullToRefreshBox` + `PullToRefreshDefaults.IndicatorBox` (56×40 dp pill, loading-indicator colors) with the surf wave inside, `GestureThresholdActivate` haptic | stable / [exp] |
| Background refresh (automatic) | `SaltboardRefreshBar`: the surf wave as a 16 dp full-width bar (primary on `secondaryContainer`) under the top bar, never together with the pull indicator | custom |
| First-load / blocking | `SaltboardContainedLoadingIndicator` (surf wave in a 48 dp `primaryContainer` circle: first load, load more); `SaltboardLoadingIndicator` (uncontained) inside buttons (Login sign-in) | custom |
| Skeletons | `Card` with `surfaceContainerHighest` pills that do not touch, in the size of the text they stand for (`SkeletonText`, `SkeletonLine`), shimmer via `defaultEffectsSpec` alpha | custom |
| Errors | `SnackbarHost` in scaffold: "Couldn't refresh" + "Retry" action, once per failure, through `RefreshMessages` | stable |
| Attribution line with the state of the data | `DataSourceLine`: "Data from Garmin", then the age or "Offline" (`cloud_off` icon) in `onSurface`. A tap refreshes. Each state of the data is said in one place: `docs/ux-empty-states.md` §1.1 | custom |
| Login buttons | `Button` (Sign in), `OutlinedButton` with `open_in_new` (Create a key) | stable |
| Key field | `OutlinedTextField` (expressive `roundedShape`), `PasswordVisualTransformation`, trailing paste + visibility icons | stable |
| Rows to arrange (Arrange Today) | `ArrangeRow`: a neutral card with badge, name, `Switch` and a handle, which is a button with a menu as well as the place to drag; the lifted row takes `surfaceContainerHighest`, the others spring to their places (`defaultSpatialSpec`), and it springs to its own on `fastSpatialSpec` | custom |
| Settings | `SegmentedGroup`s of `SegmentedListItem` rows under headings; `Switch` for on and off, connected buttons for a few named choices; an `AlertDialog` before anything is removed (`patterns.md` "A page of Settings") | stable |
| Charts | Compose Canvas (`core/ui/chart`) | in-house |
| Map | MapLibre Native Android in `AndroidView` | library |

## 4. Screens (compact phone, 412 dp wide)

```text
LOGIN                               TODAY
┌──────────────────────────┐        ┌──────────────────────────┐
│                          │        │ Today ▾           ⟲  ‹  › │ top bar
│   [app icon 72dp]        │        │ Thu, 3 Dec               │ subtitle (⟲ only off today)
│   Saltboard       BETA   │display │                          │ (› disabled on today)
│   Your Garmin data,      │        │ ╭──────────────────────╮ │
│   beautifully.           │body    │ │ 8,412       (scene)  │ │ hero card: steps     
│ ╭──────────────────────╮ │        │ │ of 10,000 ▬▬▬▬▬▭▭    │ │                     
│ │ Personal API key  📋👁│ │        │ ╰──────────────────────╯ │
│ ╰──────────────────────╯ │        │ ╭ Sleep ────────── 82 ─╮ │ score + "Good"
│ [      Sign in         ] │        │ │ 7h 32m ▇▇▅▅▅▃▃▁ stages│ │
│ [ Create a key  ↗      ] │        │ ╰──────────────────────╯ │
│ The key stays on this    │        │ ╭RHR 52╮╭HRV 61╮╭SpO2 96╮│ recovery row
│ phone. Keys expire …     │label   │ ╰──────╯╰──────╯╰──────╯ │
└──────────────────────────┘        │ ╭ Heart rate ─────────╮  │
 Error: field supportingText        │ │ ╱╲__╱╲___ min 48 max…│  │
 in error color, field shakes once. │ ╰──────────────────────╯ │
 Signing in: button → LoadingInd.   │ [Today][Trends][Act][Me] │ nav bar
                                    └──────────────────────────┘
```

The Today sketch above shows the idea only; the cards and their order are specified in `docs/ux-home.md`.

```text
WEEK / MONTH                        ACTIVITIES
┌──────────────────────────┐        ┌──────────────────────────┐
│ 1 – 7 Dec ▾       ⟲ ‹ › │        │ Activities               │
│ This week                │        │ [Period][All 9h][Run 4h] │ chips
│ ┌steps─┬dist──┬kcal─┬min┐│        │ December 2026  9, 13h 21m│ sticky header
│ │58 914│41.2km│3 120│162││ totals │╭(🏄) Wakesurf 22 km/h  ›╮│ the sport's color
│ └──────┴──────┴─────┴───┘│ (h-scroll│╰ Dec 3 · 1h 12m, 6.4 km ╯│
│ ╭ Steps ──── avg 8 416 ─╮│  on 412dp)│╭(🏃) Run     5:20 /km ›╮│
│ │ ▅ ▇ ▃ ▆ █ ▂ ░  - goal │││        │╰ Dec 2 · 42m, 7.9 km    ╯│
│ │ M T W T F S S         │││        │ November 2026            │
│ ╰──────────────────────╯│        └──────────────────────────┘
│ Sleep · Recovery · Types │         Loading more: LoadingIndicator row
│ · Stress · VO2max · Wt   │         Empty: icon + "No activities yet"
└──────────────────────────┘
```

The week and month sketch shows the idea only; the cards, their order and the month calendar are specified in
`docs/ux-trends.md`.

```text
ACTIVITY DETAIL                     SETTINGS
┌──────────────────────────┐        ┌──────────────────────────┐
│ ← Morning run          ⋮ │        │ ← Settings               │
│   Sat, Dec 19 · Oslo     │        │ ACCOUNT                  │
│ Data from Garmin …       │        │  Display name            │
│╭────────────────────────╮│ the    │ API KEY                  │
││(🏃) Running            ││ sport's│  Keys are valid 1 year…  │
││ 8.04 km                ││ strong │  Create a key ↗          │
││ 1:07:33     8:24 /km   ││ tone   │  Replace key             │
│╰────────────────────────╯│        │ APPEARANCE               │
│ [Whole run] (1) (2★) (3)→│ sticky │  Colors [Calm | Vivid]   │
│╭────────────────────────╮│        │ ABOUT                    │
││      ~~~ map ~~~     ⛶ ││ 260 dp │ Saltboard 0.1.0 BETA·3 Dec│
│╰────────────────────────╯│        │  Made by B. Krukowski    │
│╭ Pace · Heart rate … ───╮│        │  Contact & feedback ↗    │
│╭ Laps ──────────────────╮│        │  Releases on GitHub ↗    │
│╭ Every other number ────╮│        │ [  Log out  ] (error)    │
│ [        Share         ] │ always │                          │
└──────────────────────────┘        └──────────────────────────┘
```

The page of an activity and of joined sessions is one component (`SessionPage`, `docs/ux-activity-extras.md` §2.3, §3.6).

**Detail map behavior** (`TrackMapCard`, one card for an activity and for joined sessions):

- A card of 260 dp in the page. It does not take scroll gestures. The whole card opens the full-screen map, which a
  sign in its corner says; the credit of the map stands in full below the track.
- An activity without GPS has no map card and nothing in its place.
- The numbers show before the track (the activity details, the largest download). While the details load, while the FIT
  file loads after details without a track (its positions stand in), or after the details failed, a
  `surfaceContainerHigh` placeholder keeps the card's size when the summary has a start position (TalkBack: "Loading
  map"; after a failure a decorative error icon, and the details hint card below says why). The heart-rate
  and speed cards the summary promises show skeleton cards of their real size, note line included.

**States for all tabs** (empty, zero, not-synced, offline and failed states are specified in
`docs/ux-empty-states.md`, which takes precedence):

- *Loading with no cache:* each card shows its own skeleton of its final size (`docs/ux-empty-states.md` §2).
- *Refreshing:* the surf-wave bar (section 10).
- *Empty day or period:* Today and Trends never show a full-screen message. The cards keep their frames, and
  only when the **whole** day or period has no data a hint card says why and offers one action (Open Garmin
  Connect, "Go to today" / "Go to this week" / "Go to this month", or Retry) (`docs/ux-empty-states.md` §3–5). On
  Today it stands right under the steps and in for the sleep card; on Trends it sits at the top, under the
  attribution and the length choice. A partly empty period shows its empty days as gaps, with no hint card. The centred
  `SaltboardStateView` is only for the Activities list (empty, a filter with no match, or failed with nothing
  cached) and for an activity detail that failed with nothing cached.
- *Error:* a snackbar, with cached data kept on screen. Without a cache, a failed value shows `—` with its reason,
  a failed section an inline Retry card, and a whole day or period that failed the offline, "Couldn't reach
  Garmin" or rate-limit hint card (`android/docs/architecture.md` §3 "Per-card loading").
- *Card without data:* it depends on the card (`docs/ux-empty-states.md` §2, §4–6). A **counter** (steps,
  distance, floors, active kilocalories, intensity minutes, activity count and time, period totals) shows `0` when
  Garmin answered for the day. An **unknown value** (not synced, no reading, failed, offline with no cache) shows
  `—` in the number's slot, with no unit and a reason line ("not synced", "no reading", "offline", "not loaded"); the
  cards of Today up to the vitals, the tiles and the sleep card of Trends and the metric detail hero keep their
  frames this way. Cards that have nothing to show at all (heart rate, blood oxygen, weight, VO2max and
  the like) are hidden. On screens `docs/ux-empty-states.md` does not cover (activity detail), a missing stat or
  chart is hidden, never a `—`.

**The tab bar over the pages** (`navigation/TabBarShell.kt`, both looks): the screens fill the window and the bar (or the
rail) lies over them. A tab keeps the bar's place free itself: it knows it as `LocalTabBarInsets`, which `saltboardScaffoldInsets()`
adds to its insets, and its lists run on behind the bar with that much padding at their end (`SaltboardScreenContent`,
`withTranslucentChrome()`); beside a rail the whole page is narrower. A pushed screen has no such room. The place belongs to the
kind of screen, not to whether the bar is drawn, and it is measured also while the bar is away. So opening a detail and
going back, by button or gesture, never changes the height, the padding or the scroll place of the page under it: only
the bar fades and slides by half its height (`defaultEffectsSpec`, `defaultSpatialSpec`). `TabPageRoomTest` checks every
frame with both bars and the rail.

### 4.1 Small screens

Saltboard supports windows down to **320 dp** wide (a small phone, or display size "Largest") and fonts up to
**200 %** (docs/ux-i18n.md §2.9). Every width and font threshold lives in `core/ui/CompactLayout.kt` (pure
functions, `CompactLayoutTest`); screens read the window width with `windowWidthDp()`
(`LocalWindowInfo.containerSize`) and the font scale with `currentFontScale()`, never `Configuration.screenWidthDp`.

| Below 360 dp (narrow) or at a large font | Rule |
|---|---|
| Tab bars (M3E bar and rail, floating tab bar) | Every tab always shows its icon and its whole label, all labels in one size, so nothing moves or changes when the tab does; the label is also the tab's name. The labels are single words, so a second line cannot help: where the longest one does not fit its tab ("Actividades", "Aktywności", "Aujourd’hui" at a large font), all of them first lose the extra space between their letters and then get smaller until it fits: never below 12 dp, their size at 100 %, and never cut (`TabLabels`). With the four tabs, in Spanish, the tightest language, at 200 % on a 360 dp phone they are about 1.3 times their size at 100 % in the M3E bar and 1.1 times in the floating bar. The bars grow with the label. The room of a label: a tab's share of the window less 4 dp on each side in the M3E bar (72 dp at 320 dp), 60 dp less where it stands beside the icon (a phone on its side), 80 dp in the rail; in the floating bar 10 dp less than its tab, whose ends are round (64 dp at 320 dp and 70 dp at 360 dp). "Actividades" needs 68.5 dp at 100 %, 63 dp without the space between the letters; the Japanese tab and its screen say 運動, because アクティビティ, the word for a single activity, needs 88 dp. |
| Floating tab bar | Side inset 8 dp instead of 16 dp below 360 dp. |
| Metric tile rows (`MetricTileRow`; every row that moves to the new look) | By **effective width** = window width ÷ font scale (`CompactLayout.effectiveWidthDp`, `tileForm`), one number for narrow windows and large text. From 400 dp three tiles share the row and show a chevron; from 340 dp they share it without one; below 340 dp each has its own row; below 240 dp a card also holds one item per line (the label goes under the badge). Texts in a shared row are worded to fit it: a label on one line, at most two lines under the number. A word that is still wider than its tile's share (bold text of the system) sends the tiles into rows of their own too: never a cut or a break inside a word. Heights are minimums: tiles side by side are as tall as the tallest needs. |
| A tile of a pair that stands alone (`MetricTilePair` with one label) | A wide card at every width: the label beside the badge and a chevron (`CompactLayout.aloneForm`); below 240 dp of effective width the label under the badge. |
| A row with a switch (`SwitchListItem`: Settings, developer options, Share) | The switch beside title and hint; below 240 dp of effective width (`CompactLayout.oneItemPerLine`) under the hint, with the row's icon on its line, so the texts have the whole row and no word of any language breaks inside at 200 % on 360 dp |
| Legends and other small entries | `EvenColumns`: as many equal columns as the widest entry allows, down to one. `BesideOrBelow`: two parts side by side while both fit, else one under the other. |
| The two buttons at the bottom of Share (`ExportButtons`) | Side by side, "Share…" 1.4 times as wide, while every word of both labels fits its button; otherwise one under the other, each as wide as both. At most as wide as the page of an activity (640 dp), in the middle of the bar. |
| Chip rows | Scroll horizontally (Activities filter bar) or wrap (`FlowRow`, Share options); never squeeze. |
| Connected button groups (History range buttons, metric switches, Week and Month of Trends) | `ConnectedChoiceRow`: the buttons share the row while every label fits its share whole (at most two lines, range labels one, broken only between words, `ChoiceLabelFit`); otherwise the group scrolls horizontally at the labels' natural one-line width, with the edge spring and edge haptics, and the selected choice is scrolled into view. A switch that must show all its choices (`wraps`: the own months of Me; units and time format in Settings and on Login; theme and colors in Settings; format and map on Share; the sport of VO2max) puts them two in a row, or one, instead. In Settings and on Login TalkBack reads the title with every choice ("Theme, System"). Never an ellipsis, never a word cut in the middle. |
| Card headers with a title and a value (History card: "History" and its date range) | `FlowRow`: the value sits at the end of the title's line while both fit, otherwise it moves under the title, which keeps the whole width and wraps only between words. Never squeezed into a mid-word break. |
| Main top bar (`SaltboardMainTopBar`) | By **effective width** (`CompactLayout.topBarForm`): from 340 dp one row of 64 dp; below 340 dp the date has the whole width under the row of title and arrows; the arrows go under the date only where the widest title of the screen does not fit beside them, so they never move while the user steps; below 240 dp the bar scrolls away with the content, too (`rememberTopBarScroll`). Heights are minimums. A long title gets smaller down to `titleMedium`, then wraps between words; never an ellipsis. |
| Other top app bars, dialogs, sheets | M3E components wrap their titles. |

`ShortNavBarLabelsRenderTest` and `FloatingTabBarLabelsRenderTest` draw both tab bars on API 31 (Robolectric) in every
language at 320, 360 and 411 dp and 100, 130 and 200 %, and the bar of a phone on its side and the rail: no label is
cut. `TabBarsRenderTest` scrolls every tab of the app to its end at 200 % in both looks: nothing stays under the bar. `MetricTitlesRenderTest` renders the History card header in German and French
at 100 % and 200 % font and the top bar with every metric title in all 12 languages, on 360 dp: no line ends inside a
word (`ChoiceLabelFit`), and no title is cut. `MainTopBarRenderTest` and `DataSourceLineRenderTest` do the same for
the main screens' top bar and the attribution line, in every language at 320, 360 and 411 dp and 100, 130 and 200 %.

## 5. Charts (Compose Canvas)

- **Form:** use **bars** for discrete daily totals (steps, sleep per night, stress per day, intensity minutes).
  Use **lines** for continuous signals or trends (all-day HR, resting HR, HRV, activity HR). Use **range bars** for Body
  Battery high and low. Use a **stacked horizontal bar** for sleep stages and stress proportions. Never use pie charts.
- **Gridlines:** at most 3 horizontal gridlines, 1 dp, `outlineVariant` at 50% (3:1 with high contrast, §2.1). No vertical gridlines. No chart border.
- **Axes:** the Y axis sits on the right with 3 to 5 labels at round steps (`roundTicks`: 1, 2, 5, 10, 20, 25, 30, 40, 50 or 60, times a power of ten). The X axis shows day initials (Week) or 1/8/15/22/29 (Month), or
  hour marks 0/6/12/18 (24 h). Labels use `labelSmall` with `tnum`.
- **Smallest span:** a curve that hardly moves looks calm. The value axis of an activity's curve spans at least 20 bpm
  (heart rate, also that of the day on Today), 1 min per km or mile (pace), 4 km/h or mph (speed), 30 m or ft (elevation) or 20 per minute (cadence),
  centred on the data and never below 0 for it (`CurveSpan`, the one place of these numbers). VO2max has its own in
  `Vo2Trend`.
- **Color:** data uses the fixed series colors of section 2.1, or its topic's `series` on a card in the new look, at least
  3:1 against the card and never dynamic roles: the default is `seriesSteps`, and non-current
  bars use it at 40% alpha. **Today's or the selected bar is full `seriesSteps`**,
  with a 4 dp dot under its label. The goal line is dashed (4/4), 1 dp, `onSurfaceVariant`, labeled "Goal". Sleep stages
  use tones of `seriesSteps` (deep 30, REM 50, light 70), with awake in `tertiary`.
- **Baseline band** (the person's usual range; `core/ui/chart/BaselineBand.kt`, one look for every chart): a
  `surfaceContainerHighest` band across the plot behind an `onSurfaceVariant` line (it replaces the series colour)
  and a `primary` dot on the latest point; on bars only the band, behind them. The band is a surface step (1.2:1
  on the card in light, 1.5:1 in dark), never the only cue: a legend under the chart names it and the chart's
  TalkBack description ends with "Usual range ‹low› to ‹high›." (`describeUsualRange`). The line on the band is
  7.2:1 (light) and 6.4:1 (dark). Which charts draw it: `docs/ux-metric-detail.md` "Usual band".
  Activity charts use the activity color.
- **No text on the data:** a value stands where no point, bar or word lies: under the chart (the typical values of the
  years, `Vo2YearList`), or 8 dp clear of the words in the corners, which give way to it (`SaltboardDivergingBarChart`).
- **Line:** 2 dp stroke, round joins, no points, area fill gradient from 20% to 0% only for HR.
- **Bars:** 60% of slot width with 4 dp top corner radius.
- **Bars in two parts** (`ColumnParts`: calories, intensity minutes): the first part on the baseline, the second on top,
  only the top of the bar rounded and always at the value. The gap between them is a quarter of the bar's width, at most 2 dp,
  and none under 0.75 dp (90 bars of about 2 dp). A part that is not 0 is at least 2 dp high, which the other one gives. They
  have their full colours also beside the selected bar, because at 40% the parts look alike: the dot and the marker show it.
  A bar whose parts are not known is plain, in the quiet text colour. Calories: the accent of Activity and the shade of
  Today's card for the rest. Intensity minutes: the vigorous in the accent of Fitness, the moderate in a green nearer to the
  card, at least 3:1 on it. The legend names both with their numbers (`LegendMark.Bar`).
- **Interaction:** tap or drag shows a **marker**: a 1 dp vertical guide and an `extraSmall` tooltip (`inverseSurface`) with the value
  and unit. A haptic `SegmentTick` marks each new value, by tap or drag. The tooltip hides on release after 2 s. Charts do not zoom.
- **Height:** 160 dp in cards, 200 dp on detail.

## 6. Map (MapLibre)

- **Tiles:** OpenFreeMap vector styles, `liberty` for light and `dark` for dark mode. Choose the style with `isSystemInDarkTheme()`.
  Show attribution with the MapLibre attribution button at the bottom start and the credit "© OpenFreeMap ©
  OpenMapTiles © OpenStreetMap" at the bottom end, both 8 dp above the map's bottom edge and 16 dp from its side
  edges (plus the navigation bar and cutouts on the full-screen map), so they stay at the bottom at every font size.
  The credit is laid out left to right in every language without letter spacing, follows the font scale up to 130 %
  (at most two lines, three on the map card of a 320 dp window) and grows upwards and towards the start
  (`MapCredit`).
- **Buttons of the full-screen map** (`MapButton`): round and tonal, 48 dp to tap, 8 dp from the edges and clear of the
  status bar, the navigation bar and cutouts. Close stands at the top start. Opposite, at the top end, the compass
  (`MapCompass`) shows only while the map is turned: its needle points north, and a tap turns the map back. MapLibre's own
  compass is off.
- **Track:** the activity color at 5 dp width, with a 7 dp casing underneath (white in light mode, `#0F1514` in dark).
  Joins and caps are round. Skip `valid == false` points. Under a selected lap the whole track is the context: 3 dp in
  `outline`, never translucent, over a 5 dp casing (`TrackWidths`), at least 3:1 against both basemaps
  (`LapContextContrastTest`).
- **Markers:** start is a 14 dp circle filled `#1A6B3C` (`trendGood`) with a 2 dp white ring.
  End is a 16 dp checkered-flag disk (black and white). The two differ **by shape**, not only by color.
- **Camera:** fit to bounds with padding of 48 dp on the sides and 48 dp on top plus the status-bar inset,
  plus 56 dp at the bottom (for the rounded corner), or the height of the credit with its margins and 12 dp for a
  marker where that is more, so the credit covers neither the track nor a marker (`CreditedMap`); at least a quarter of
  the height is left for the track. Max zoom 17. No animation on first render. A 250 ms ease applies on rotation.
- If the device is offline and has no cached tiles, show the track on `surfaceContainerHigh` with no basemap. That is still useful.

## 7. App icon and name

Name: the launcher label (`app_name`) and the in-app wordmark (`app_wordmark`: Login, share image) are both
"Saltboard"; running text and legal strings say "Saltboard" too, and so do the code identifiers (`Saltboard*`,
package `io.github.saltboard`, `Theme.Saltboard`).

Concept **"Wave & crossed boards"**, painted flat: the wave is the hero, the boards are smaller, slim and finless. A
pirate-flag composition: a curling barrel wave takes the place of the skull and two crossed wakesurf
boards (rounded noses) take the place of the bones. Sources (`src/`), preview sheets (`previews/`) and the
generator (`tools/`) are in `design/icon/` (see `design/icon/README.md`).

**Flat style.** The app is flat tonal M3 Expressive, so the icon is too: flat fills only — no gradients, glows,
shadows, bevels or translucent highlights. Depth is replaced by flat tonal shapes (a two-tone wave, a solid tube). The launcher already adds the mask, parallax/pulse motion and its own shadow;
baked-in depth would double up with it and turn muddy at 48 dp.

Adaptive icon at 108×108 dp, safe zone a 66 dp circle centered at (54,54); every shape stays within 32.6 dp of the center.
Plain `pathData` and `fillColor` only (no fonts, `<group>` transforms, arcs or gradients).

- **Background** (`drawable/ic_launcher_background.xml`): one flat deep ocean-teal fill `#0C5272`.
- **Foreground** (`drawable/ic_launcher_foreground.xml`): a flat aqua barrel wave `#35C9D3` with a pale-aqua lip `#B5F5EC`,
  a deep tube `#062A44` and an opaque white whitewater line, above two mirror-symmetric crossed wakesurf boards — amber
  `#FFB23F` on top of coral `#FF6B5B`, cream `#FFF6E6` stringers as plain lines, no fins. The wave is the larger
  element (about 48 dp wide); the boards are 37 dp long and 0.26 of their length wide, and a background-colour gap
  separates the coral board from the amber one on top. Key shapes are ≥ 3:1 against the background (coral 3.0:1 is the lowest; numbers in `design/icon/README.md`).
- **Monochrome** (`drawable/ic_launcher_monochrome.xml`, **themed icons**, Android 13+): the same silhouette in one
  color; the board overlap is a thin gap and the tube and stringers are cut out, so the layering reads in a single
  tint. It is fitted into a 54 dp circle (radius 27 dp, smaller than the colour art) so it reads as a glyph on the
  launcher's tinted container. The launcher tints it from the wallpaper when the user turns themed icons on.
- The adaptive XML is `mipmap-anydpi/ic_launcher.xml` and `ic_launcher_round.xml` (same content); the manifest uses both.
- There is no custom splash screen: Android's default launch splash shows this adaptive icon, masked to a circle.
- The same two layers are drawn in the app: the Login icon (in an M3E Cookie9 shape) and the share image's attribution pill
  (`painterResource(R.drawable.ic_launcher_background/foreground)`), so they always match the launcher icon.
- The three drawables are generated (`design/icon/tools`); change the generator, not the long `pathData` strings.

## 8. Accessibility

- **Touch targets** are ≥ 48×48 dp. The top-bar period arrows use `IconButton` (48), and chart scrubbing uses the whole chart height.
- **Contrast:** text is ≥ 4.5:1 and graphics are ≥ 3:1. Trend and activity colors are always paired with an icon or text.
- **TalkBack:**
  - Each metric card is one focus node (`Modifier.semantics(mergeDescendants = true)`), for example
    "Sleep, score 82, good, 7 hours 32 minutes".
  - Rings read "Steps 8,412 of 10,000, 84 percent".
  - Each chart has a `contentDescription` summary ("Steps this week, average 8,416, highest Friday 12,030").
    A chart that can be scrubbed also has the actions "Previous point" and "Next point", which announce the text of its
    marker, value by value (`chartSteps`: `ChartCanvas` and the diverging bars of the laps).
  - Units are spelled out in descriptions ("beats per minute", not "bpm").
  - Every top app bar title is a heading (`SaltboardTopAppBar`), so heading navigation reaches each screen's title.
  - What is read on every screen is written down in `app/src/test/spoken/` and checked in CI
    ([`spoken-transcripts.md`](spoken-transcripts.md)).
- **Keyboard:** the Tab key goes through the top bar, the page and the tab bar; with the standard bars on a wide window the rail comes first, as it
  stands at the start (`TabBarShell` places them in this order). It stays on the shown day, week or month: the other
  pages have the arrows of the top bar. A focused item scrolls clear of everything the page runs on behind: both tab
  bars, the translucent top and bottom bars, the chips of an activity and the header of a month (`ClearOfBars`, WCAG 2.4.11). Rows that
  scroll sideways, the pager included, keep the platform's rule (`SidewaysScroll`, `ArchitectureRulesTest`). A tap gives
  no focus, so it never moves the page. `KeyboardFocusTest` walks through the whole app.
- **Font scale up to 200%:** use no fixed heights on text containers. The totals row wraps into a 2×2 grid when
  `fontScale > 1.3`. The 3-column stats grid becomes 2 columns. Hero numbers are capped at `fontScale` 1.5 with
  `TextAutoSize` and a minimum of `headlineLarge`, so they never truncate.
- Predictive back and "Remove animations" are respected. Edge-to-edge content uses `WindowInsets.safeDrawing`, and nothing interactive sits
  under the gesture bar.

**Haptics: every tap that takes you somewhere clicks, every choice ticks, everything else is silent.** What the tap does
decides, never which control it is:

| Action | Feedback |
|---|---|
| Card, tile, row, day bar, calendar day, gear, button or link that opens a page; full-screen map | `VirtualKey` |
| Back or close button of a page or the full-screen map | `VirtualKey` |
| Link to the browser, Garmin Connect or email | `VirtualKey` |
| Another tab tapped | `VirtualKey` |
| Arrow, "Today", picker, "Show day", tapped tab again: the period changes | `VirtualKey`, once |
| The same, but the period stays; a tapped tab that only scrolls up | silent |
| Chip, filter, lap, language, share style, connected button: the choice changes | `SegmentTick` |
| Chart tap or scrub that marks another value, all charts | `SegmentTick` |
| Switch | `ToggleOn` / `ToggleOff` |
| Info sheet, menu, dialog, retry, system share sheet | silent |
| Disabled control; bar that opens nothing | silent |
| System back gesture; page changes without a tap (sign-in, sign-out) | silent |

A day without data opens too, so it clicks. A tap clicks like a swipe to the same day: one meaning, one feedback, felt
before the page is read. A TalkBack double tap acts like a touch tap; scroll and custom accessibility actions are silent.

- **One place each** (`core/ui/haptics`, types only from `SaltboardHaptic`): pages open through `TapNavigator.open` in
  `navigation/`, links out through `linkOut`, so a card adds nothing of its own; back and close buttons and the arrows use
  `opening`, a picker and the tapped tab `periodTap`, which clicks only when the period is another one; chips are
  `ChoiceChip`, other choices use `choosing`, switches `switching`. `HapticRulesTest` fails on navigation, a link or a
  feedback type outside these.
- **Paging** (`SaltboardHorizontalPager`, `ScrollHapticPolicy`): one `VirtualKey` (a full click) per user page change, played
  when the position first reaches the new page (before the overshoot), none when a swipe snaps back, never two within
  60 ms; one `Reject` (a double click, a different pattern, so the end never reads as another page) per gesture when a
  drag pulls past the first or last page (today / the oldest day) or the end of a scrolling chip row (activity detail,
  Activities filters) or of a connected button group that scrolls (§4.1). Only drags play them; the page movement that
  an arrow, a picker or "Today" causes is silent, because the tap has clicked, also when it interrupts a swipe that
  still settles. A TalkBack two-finger swipe reaches the app as a drag, so it gives the same one click per page change
  as a one-finger swipe, on the vibration channel next to TalkBack's spoken announcement of the new period (#160).
  Accessibility scroll actions (TalkBack's scroll actions, Switch Access, Voice Access) are silent: nothing is under a
  finger. "Remove animations" keeps both. `LongPress` is not used: a heavy click is too much for fast swiping. No other
  haptics on scrolling.
- **Pull to refresh:** `GestureThresholdActivate` at the threshold. **Login error:** `Reject`.
- **Arrange Today:** `GestureThresholdActivate` when a row is lifted, one `VirtualKey` per row it passes, as for the
  tabs, and a `SegmentTick` when it is let go; its menu and TalkBack's actions are silent.
- **Floating tab bar drag:** one `VirtualKey` per tab the finger crosses (a step above `SegmentTick`, as a page change)
  and a `SegmentTick` on release (§11), which is then the feedback of the new tab.
- Android's touch feedback setting turns all of it off; the app has no setting of its own and no `VIBRATE` permission.

## 9. Design-review checklist

1. Edge-to-edge: system bars are transparent, content is inset correctly, and there are no clipped lists on gesture nav and 3-button nav.
2. Dynamic color off (the default) and on both look right in light and dark (4 screenshots per screen).
3. Colour stays in the budget (§1): one strong hero, at most three topic blocks in one viewport, a third of the cards
   neutral, no red blocks; every colour has a name and a shape next to it; data shapes reach 3:1.
4. Every number uses `tnum`. Units are ≥ 2 type steps smaller and in `onSurfaceVariant`, and they are baseline-aligned.
5. Type roles match §2.2. There are no ad-hoc `fontSize` values.
6. Spacing is on the 4 dp grid: 16 dp gutters, 12 dp card gaps, 24 dp sections.
7. Cards follow one idea each, in the order hero number → context → chart, and a card with no data is hidden, shows `—` with a reason, or shows `0` for a counter, as `docs/ux-empty-states.md` defines.
8. Charts have ≤ 3 gridlines, highlight today or the selection, and tap reveals the value with a tooltip. Bars and lines follow §5.
9. Map: the track has a casing, start and end differ by shape, the bounds fit with the specified padding, dark tiles are used in dark mode, and attribution is visible.
10. Loading, empty, error and offline states exist on every tab and on detail.
11. Motion uses `MaterialTheme.motionScheme` with no hard-coded `tween`, and everything snaps with animations off.
12. Predictive back works: back from a pushed screen shows the rounded 90 % card over the dimmed previous screen
    and springs back on cancel, and back from a sheet shrinks the sheet.
13. TalkBack: run each screen with the screen reader. Cards are merged and charts are summarized. A card with its own
    description sets it with `clearAndSetSemantics`, after `clickable` in the modifier chain, never with
    `semantics(mergeDescendants = true)`, which reads the children again after it; the description holds everything
    the card shows, units in words, and the block keeps the card's `heading()`, `liveRegion` and state. Tests read it with
    `TalkBackText`.
14. 200% font size: nothing is truncated, and grids reflow.
15. All touch targets are ≥ 48 dp (check with Accessibility Scanner).
16. Experimental APIs are wrapped, and each `@OptIn` appears in only one file per API.
17. The adaptive icon is flat (no gradients or shadows) and correct in circle, squircle, rounded-square and themed (monochrome) masks, at 48 dp.
18. The channel badge matches the build (BETA, NIGHTLY, CANARY, DEV; none on a stable release), and the app is never called "Garmin".

## 10. Surf art

> **Naming:** the setting is shown to users as **"Illustrations"** ("Sport scenes and playful
> comparisons"), because it covers every sport, not only surfing. The docs and code still call it "Surf art"
> (`settings_surf_art`, `LocalSurfArt`). "Surf mode" keeps its name: it really does force the surf scene.

Saltboard carries a light surf tone on top of M3 Expressive: never instead of it, never at the cost
of clarity. Palette: the app palette (section 7): deep blue → aqua water, white foam, amber → coral sunset.

- **Loading = a board riding a wave** (`core/ui/art/SurfWave.kt`, used only through the `SaltboardExpressive.kt` wrappers, so every
  screen gets it): a wavy line travels steadily (1.4 s per wavelength) and a small board surfs back and forth on it with
  `motionScheme.slowSpatialSpec()`, resting on the wave and tilting with its slope. It fills the M3E slots with their sizes
  and colors: uncontained (`SaltboardLoadingIndicator`, `primary` or the caller's color), contained (`SaltboardContainedLoadingIndicator`,
  `onPrimaryContainer` on a 48 dp `primaryContainer` circle), pull-to-refresh (a 56×40 dp pill in `IndicatorBox`; pulling
  raises the wave and the board, over-pulling starts it rolling, refreshing rides it; cross-fade with `defaultEffectsSpec`)
  and the background refresh bar (16 dp, `primary` behind the board on a `secondaryContainer` track). Indeterminate progress
  semantics as before (callers' labels unchanged). With "Remove animations" (animator scale 0) it shows a still frame.
  This is the one sanctioned loop (principle 3 covers transitions, not progress).
- **Sport art** (`core/ui/art/SportArt.kt`, geometry generated into `SportArtData.kt`): flat vector scenes in a 600×216
  viewport, scaled to the box height and centered; sky, sea and ground bleed far past the sides for wide screens. Water sports:
  wakesurf (a long wake boat + a ropeless surfer riding its wake upright), wakeboard (towed rider in the air over the wake,
  handle at the hips), surf (a surfer on a curling wave), kitesurf (a big kite high on long lines, the rider slightly in the
  air with the bar at the hips), windsurf (a sailor behind the mast on the boom), wingfoil (a rider on the foiling board
  holding the wing up), SUP (an upright paddler), waterski (a skier leaning back on two skis), and a rowing scull, a kayak and a
  sailing dinghy with one person each. Land sports and swims have
  a person too: runner, trail runner, walker, hiker (backpack, pole), cyclist on a road bike, freestyle swimmer in the pool
  and in open water, a rower on an ergometer, a lifter, a rope jumper, a climber and the players of the racket and ball games. People are one-colour silhouettes in the scene ink
  built from tapered limbs with no lumps at the joints (`design/sport-art/`); the
  runner is at toe-off, with only the back toe on the ground, and people on the ground cast a small flat shadow. The light road is a mid grey, so the dark ink keeps at least 3:1 on it in every setting. Boards point their nose where the rider travels, fins
  under the tail; equipment keeps real proportions to a person (`design/sport-art/README.md`, Figure rules).
  Other sports: run (a promenade parallel to the shore), trail run (a path that winds into green hills), walk (beach with
  footprints), hike (a path up to a forested ridge),
  pool swim (lane ropes and starting blocks under a roof), open water (course buoys), cycling (road bike), the gym (indoor rowing,
  strength, cardio, elliptical, stairs, yoga, pilates, treadmill, indoor bike), a climbing wall, the courts, basketball, football and golf (`docs/ux-art.md` §8). Mapping from `typeKey`: `SportMotif.fromTypeKey`
  (HIIT counts as indoor cardio). Each layer has a light paint (pale dawn sky, so dark status-bar icons stay readable) and a
  dark one (dusk sky, light icons); the art follows light/dark but not dynamic color, like the activity colors.
- **Where (`docs/ux-art.md` §2, §6):** on the shared image. The activity list, the detail and the joined view carry
  no scene, and art is never drawn inside stat tiles.
  List rows (Activities, Today) get a small accent at the bottom of the activity glyph (`ActivityGlyph(motif = …)`): water,
  a lane rope, hills or a road in the activity color, kept below the icon so its contrast is unchanged; strength and indoor
  cardio get none.
- **Micro-moments:** a reached goal is said in words with a check ("Goal of 8,000 met"), without confetti. Copy: "No activities yet. Time to catch a wave?", the 150-intensity-minutes insight ends
  "Nice work." No text contains an emoji: TalkBack reads its name aloud. Errors, numbers and labels stay plain.
- **The beach of the steps card (`docs/ux-art.md` §2.1):** `StepsBeach` draws one set of shapes in five scenes of the day
  (`BeachScene`: dawn, day, golden, dusk, night), each with colours for the light and the dark theme. The scene follows the
  phone's clock by fixed hours, on today and on every earlier day alike. `rememberBeachScene` is read once, above the day
  pager, so that all pages share one light and one wait for the clock. Nothing moves.
- **Background art (`docs/ux-art.md` §2, §5):** `SurfScene(variant)` in `core/ui/art/SurfScene.kt` draws the island
  with a palm and two boards, the sun on the horizon and layered waves. Sky, sun, waves, foam and glint are parametric
  (`SurfSceneLayout.kt`, unit-tested); the island motif is generated into `SurfSceneData.kt`. Two modes: **full** (fixed
  palette, light dawn / dark dusk with stars) where no text overlaps it, and **tonal** (`primary` blended over `surface`,
  opaque blends so overlaps never add up; alpha ≤ 0.16 and, with dynamic colour, scaled down at runtime when the
  strongest pixel would pass 1.3:1 light / 1.4:1 dark). Placements: Login (full, §5 of the spec), the empty-state postcard
  (`SaltboardStateView(postcard = true)`: no data, filtered list, first sync; errors keep the icon), the Settings footer
  ("Made for wakesurf days", 130 dp to the bottom edge; with translucent bars it also runs behind the bars) and the end of
  the Activities list (170 dp under "That's every activity since …"; on a short list the item grows to the bottom
  of the viewport with the beach anchored to its bottom, and the water also runs behind the floating tab bar, so it
  never stops mid-screen; `listEndMinHeightPx`). Every placement reads `LocalSurfArt` ("Surf art"
  in Settings, provided by `MainActivity`); the art is cleared from semantics and never sits under a control. With
  translucent bars the art is content, so it scrolls under the translucent chrome like everything else. The steps card of
  Today has a scene of its own in its end corner, `StepsBeach`: a beach with up to five footprints that repeat how near the
  goal is, generated whole and mirrored right to left (`docs/ux-art.md` §2.1).
- **Share image backdrop:** with "Surf art" on, the story/post backdrop is the activity's own sport scene
  (`SportArtBackdrop`, `shareScene`), painted under the light of the style (`SceneLight`: Day the high sun, Sunset the low sun, Night the moon
  with stars and lamps; Time of day a high sun, a low sun or the moon by the hour of the activity, `docs/ux-art.md` §7.7; Match theme Sunset or Night). Without a map or route the scene has the image above the
  panel, more than half of a post; with one it is under the pill, so the map and route keep priority. Without "Surf art",
  or for a sport without a scene, the generic surf backdrop stays. The figure and its gear (`sportCore`) are always whole
  and large; the sun or the moon, lamps, palms, trees, clouds and the like (`ArtScene.parts`) move to where they are whole too, or are left out
  (`shareScenePlacement`, `docs/ux-activity-extras.md` §3.2). Behind the panel and the pill lies one plain colour of the
  scene's ground or sky. The card clips to its bounds, so the Share preview shows exactly what the exported PNG holds.
  Below the scene the image repeats the scene's bottom row (`SportArtBackdrop`), so no shape touches that row unless
  it spans the whole width (a road, path or trail stays above it); otherwise it would continue below the scene as a
  column with a corner. The generator checks it (`check_bottom_row`) and `ShareSceneBottomRowRenderTest` checks that
  the image's last row is one colour.
- **Local scenes (`docs/ux-art.md` §7):** the sport scenes follow where the activity started. Six settings:
  Tropical (default, the scenes above), Coast (dune grass, cool sea, headland), Countryside (green hills, trees),
  Winter (snow, snowy spruces, pale sky), Mountains (rocky peaks, alpine meadow), Desert (dunes, acacias). Land sports
  get their own scene per setting (`SportArtLocalData.kt`); water sports keep their figures and gear, take a cool or
  cold palette on the sky, sun and water, and have a far shore everywhere but on a coast; a coast in winter (`WinterCoast`) has
  snowy islands in the open sea. A person can choose a city, a forest or a park for the image instead (`ux-art.md` §7.8). `SceneClassifier` picks
  the setting offline (`SceneSetting.kt`, Natural Earth table `SceneRegionData.kt`); "Surf mode" (Settings →
  Appearance, and a switch on the Share screen) always uses the tropical scenes. Today and the background scenes are
  unchanged.
- **Sources:** the sport-art generator (`art.py`, `sky.py`, `lamps.py`, `scenes.py`, `land*.py`, `bikes.py`, `props.py`, `figures.py`, `settings.py`, `water*.py`,
  `snow.py`, `winter*.py`, `view.py`, `halls.py`, `gym*.py`, `pool.py`, `court*.py`, `places.py`, `families.py`, `gen_*.py`, previews) lives in `design/sport-art/`; the region table generator is `tools/generate_scene_regions.py`; the
  background-scene generator is `design/surf-scene/surf_scene.py` (writes `SurfSceneData.kt` and
  light/dark preview sheets), that of the beach `design/surf-scene/steps_beach.py` (`StepsBeachData.kt`). Change a generator and regenerate rather than editing the data files. Check each change in
  light and dark at phone size.

### 10.1 Metric icons

One original icon family (no
third-party art, so nothing in `NOTICE`) in the style of the surfer tab icon and the coconut, generated as
ImageVectors by `tools/generate_metric_icons.py` into `core/ui/art/MetricIcons.kt` (`MetricGlyph`). Sources,
exported SVGs and the contact sheet: `design/icons/metrics/` (README).

- **Meaning first, surf second.** Each glyph is the standard symbol (heart, flame, bolt, battery, moon, stopwatch,
  gauge, scale, lungs) with a surf detail; where a surf metaphor would hurt recognition the standard symbol stays and
  the surf part is only an accent (a sea line, a water level, sand ripples).
- **Grid:** 24 × 24, live area 2..22, 2-unit strokes, round caps; drawn to read at 18–24 dp (never below 18 dp).
- **Two variants, both tinted by `Icon(tint = …)` with theme colours:** `mono` (one colour) for M3E icon slots;
  `duo` (the accent at 45 % alpha) where the design already uses colour: the metric detail hero. The accent is cut back 1 unit so the two parts never touch, and the
  meaning is carried by the main part alone, drawn at full alpha in the slot's usual tint, so the fainter accent is
  supporting detail.
- **Decorative** (`contentDescription = null`): a glyph always stands next to its label or value.
- **Mapping** (`MetricGlyphs.kt` for detail metrics, `StatGlyphs.kt` for activity stat labels, `SessionMetricGlyphs.kt`
  for the metrics of the share image and the joined view; `MetricGlyphsTest` checks that every metric has a glyph and every glyph is used):

| Glyph | Shows | Metrics |
|---|---|---|
| `Steps` | footprints over a sand ripple | Steps, cadence, stride length |
| `Distance` | start dot, wavy wake, map pin | Distance, longest run, distance (approx.) |
| `Calories` | flame with its inner tongue over a sea line | Active kcal, calories, lap calories |
| `Intensity` | lightning bolt over a breaking wave | Intensity minutes |
| `BodyBattery` | upright battery charged to a wavy water level (no bolt) | Body Battery |
| `Sleep` | crescent moon and a star over a calm sea | Sleep |
| `HeartRate` | heart crossed by a wave (duo: the lower half is sea) | Heart rate, resting HR, avg/max HR |
| `Hrv` | outlined heart crossed by an unevenly spaced beat line | HRV |
| `Stress` | gauge and needle over choppy water | Stress |
| `Spo2` | blood drop with two oxygen bubbles rising beside it (duo: the bubbles) | Pulse ox (SpO2) |
| `Weight` | bathroom scale with a dial and a ripple | Weight |
| `Vo2Max` | two bold lung lobes on a short windpipe, over a wave line | VO2max |
| `FitnessAge` | hourglass running into a dune of sand | Fitness age |
| `Duration` | stopwatch holding a water level | Duration, moving / active / session time, riding time, intervals |
| `Speed` | surfboard with speed lines | Avg/max speed, avg pace, avg split (rowing, also on the share image) |
| `Elevation` | swell peaking high with an up arrow | Elevation gain |
| `Power` | bolt in a ring | Avg power |
| `Training` | target over a line of sea (a lone fin read as a shark fin) | Aerobic training effect |
| `Swim` | freestyle swimmer (head, body, arm reaching forward) over a wave line | SWOLF, strokes, stroke rate, distance per stroke, pace /100 m or /100 yd (share) |
| `WaterTemp` | thermometer standing in the sea | Water temperature |
| `Waves` | breaking wave: back, crest and a lip curling over the hollow | Waves (share) |
| `SweatLoss` | the coconut with a straw (full colour on the sweat tile with Surf art on) | Sweat loss |

Not shown in the app yet, planned glyphs when they arrive: hydration (coconut or a water drop), respiration (a breeze),
floors (dune steps), training readiness/status (the target).

- **Where:** Today, Trends and Me (every card, tile and row, in a `TopicBadge`), the list of all metrics, the metric detail hero (`duo` in `onSecondaryContainer`
  on a 48 dp `Cookie9Sided` in `secondaryContainer`), the activity's other numbers (18 dp `onSurfaceVariant` before the
  label, top-aligned with its first line; the sweat-loss tile uses the full-colour coconut with Surf art on;
  `docs/ux-activity-extras.md` §1.2.1) and the share image's secondary metrics (32 px in the secondary ink). Not the launcher icon, the tab bar, the
  activity type glyphs or state illustrations.
- The icons do not depend on the "Surf art" switch: they are the app's metric symbols. Only the sweat-loss stat tile
  swaps its full-colour coconut for the mono one when Surf art is off.

### 10.2 Water-sport type icons and the icons of the tabs

The water-sport activity glyphs and the icons of the Trends, Activities and Me tabs are drawn for the app (no third-party art, nothing in
`NOTICE`) by the figure rules of `design/sport-art/README.md`: the rider travels right and faces the nose, fins sit under the tail,
board riders stand upright-ish (chest up, torso over the board, knees slightly bent, hips pushed back toward the tail,
arms out), towed riders lean back with the handle at the hips. Before/after sheets: `design/icons/sport-types/`.

- **Type icons** (`core/ui/art/WaterSportIcons.kt`, generated by `tools/generate_water_sport_icons.py`): one filled
  24 dp icon per board and towed water sport — wakesurf (ropeless surfer), surf (the same with a small breaking crest),
  wakeboard (twin-tip, rope), waterski (ski tip up, rope), kitesurf (crescent kite high on long lines), windsurf (sail
  taller than the sailor, clew toward the tail), wingfoil (board on its foil, wing held up), SUP (upright paddler, blade
  ahead of the feet). `ActivityGlyph` shows `SportMotif.typeIcon()` when the row has a motif (Activities, Today,
  Activity detail) and the type's Material icon otherwise (`activityTypeIcon`: the group's icon unless the type has
  its own, as rowing does; kayaking and sailing show the group's). Type chips use the type's icon, group chips and Trends the group's; swims keep the
  swimmer.
- **Activities tab** (`core/ui/art/SurferIcons.kt`, `tools/generate_surfer_icon.py`): the surfer is the hero (about
  70 % of the 24 dp box, centred), riding right with the board
  under the feet, nose a touch down, knees bent, hips back, arms out, over one light wavy water line. Filled (selected):
  solid figure and board; outlined (unselected): the same figure, the board as an outline; the water line is identical
  in both. Its weight matches the calendar tab icon and Material's runner at 24 dp.
- **Trends tab** (`core/ui/art/TrendsIcons.kt`, `tools/generate_trends_icon.py`): a line that rises with a dip and ends in
  an open arrow, 2 units wide, over the same wavy water line. Filled (selected): the area under the line is solid, 1 unit
  away from it; outlined (unselected): the line and the water alone. The line rises to the right in every language, like
  Material's own icon, although the charts run the other way in Arabic.
- **Me tab** (`core/ui/art/MeIcons.kt`, `tools/generate_me_icon.py`): a person, head and shoulders, over the same wavy water
  line. Filled (selected): solid; outlined (unselected): the same outline, 2 units wide. The filled one is also the picture in
  the top bar of Me and beside the key in the settings. It is a sign for "you".
- **The own profile picture** (`core/ui/components/PersonPicture.kt`; off by default, ADR 0022) takes the glyph's place and
  size: a circle of 40 dp in the top bar of Me and in the settings, and of the icon's 24 dp on the Me tab in both bars and
  the rail. The pill and the label say whether the tab is selected, as for every other tab, so the picture has no ring in the
  standard bar and the rail. Only on the selected tab of the floating bar, where the pill is dark (the light theme), a ring of 2 dp in
  `onPrimary` lifts it off the pill; it lies inside the 24 dp, so nothing moves on a tab change. Decorative for TalkBack. It never appears in a shared
  image.

## 11. Translucent bars (experimental)

The default look of the bars, marked experimental (Settings → Appearance → "Translucent bars (experimental)", DataStore
`use_translucent_bars`, on by default, only a stored choice counts and it is kept, applied at once): a translucent, blurred tab bar
that floats above the content, and translucent top and bottom bars that content scrolls under. It changes nothing but the bars;
with it off the app has the standard M3E bars.
Mapping, values and contrast numbers: `translucent-bars.md`.

- **Navigation layer only.** The tab bar becomes a floating, milky capsule (inset 16 dp, 8 dp above the gesture bar) with
  a thin edge (0.5 dp, from `outline` toward `outlineVariant`; the 1 dp `outline` on an opaque bar with the system's high contrast settings) and a soft shadow all around it. The selected tab lies on an opaque concentric pill in
  `primary` with a filled icon and `onPrimary` content. It is always in view on the tabs. Top bars keep their M3E content
  on a full-width translucent band, and so do the buttons at the bottom of an activity, of joined sessions and of Share
  (`TranslucentBottomBarContainer`): every bar fixed to an edge with content scrolling under it, no edge, no shadow. Cards, sheets, charts, data and activity colours, sport art and the surf wave stay as
  in sections 2–10.
- **Content under chrome.** Screens use `SaltboardScreenContent` + `withTranslucentChrome()` so lists scroll under the bars and
  still end above them; screens pass `saltboardScaffoldInsets()` so snackbars float above the tab bar.
- **What sticks under the top bar**, the chips of an activity and the header of a month, is one bar with it while it is stuck
  (`liftedOntoBar`, `StuckUnderTopBar`), and has no background while it scrolls with the page.
- **Material.** One for all bars: blur (30 dp) + saturation ×1.6 of the recorded content (`RenderEffect`) under a milky
  `surface` tint at 65 %, flat (no bevel). Opaque without blur in Battery Saver, with One UI
  "Reduce transparency and blur", "High contrast text" or increased contrast, followed at once.
- **Selection motion.** The lens's leading edge (in the direction of travel) moves on `fastSpatialSpec`, the trailing
  edge on `defaultSpatialSpec` (no delay), so it stretches by at most +24 % of its width (≤ 24 dp) on a jump to the
  next tab and +16 % (≤ 16 dp) on a longer one (never below 90 %, no height change), and overshoots through a soft
  limit of `cap × tanh(excess / cap)`, the cap being the room between a tab's end and its label (5 dp) and
  4 dp past the first or last tab. A tap on another tab clicks (`VirtualKey`). Drag: 1:1 with a `VirtualKey` click per tab crossed; the release ticks (`SegmentTick`) and springs with the finger's velocity, at
  least 400 dp/s towards the tab, so the settle always shows a bounce. "Remove animations" snaps.
- **Shadow.** The floating capsule casts a soft drop shadow all around it, as M3's floating elements (floating
  toolbar, FAB: elevation level 3) pair a wide ambient and a tight key shadow: ambient blur 24 dp, 4 dp down, black at
  18 % (light) / 40 % (dark); key blur 4 dp, 1 dp down, black at 10 % / 24 %. Clearly visible over light content; over
  dark content it stays subtle and the capsule's tonal contrast separates it. The same without blur.
  Drop shadows with fixed colours, not elevation: the platform scales an elevation shadow by the
  theme's shadow alphas (about 4 % ambient), which makes a soft one invisible. The standard bar is flush, tonal,
  without a shadow.
- **Per-destination sampling.** Translucent chrome samples only its own destination's content: a top or bottom bar its own
  screen, the tab bar the destination on top of the back stack (`LocalTranslucentScope`, provided per NavHost entry
  by `SaltboardDestinationFrame`). The NavHost keeps the outgoing screen composed during its exit animation, so
  chrome that sampled every recorded layer would show the previous screen for a moment (#117). Any state that
  draws one screen's content into shared chrome (backdrops, samples, snapshots) is keyed to the destination it
  belongs to, never kept in the shell across navigation.
- **Code.** `LocalSaltboardLook` (`core/ui/theme/SaltboardLook.kt`) gates it; translucent-bars parts live in `core/ui/translucent/` and
  `navigation/FloatingTabBar*.kt`. New screens: use `SaltboardScreenContent`, `withTranslucentChrome()` and `saltboardScaffoldInsets()`.

## 12. Material 3 Expressive: verified APIs and rules

There is no Android SDK in some contributor environments and CI is then the only compiler, so this section lists the
M3E API names checked against the public API dump of material3 1.5.0 (`compose/material3/material3/api/1.5.0-beta01.txt`
in AOSP; the API froze at beta01). Release notes: <https://developer.android.com/jetpack/androidx/releases/compose-material3>.

### 12.1 Names

The release notes and the API dump disagree on two names; the dump wins:

| Release-notes name | Name that compiles in 1.5.0 |
|---|---|
| `WavyLinearProgressIndicator` / `WavyCircularProgressIndicator` | `LinearWavyProgressIndicator` / `CircularWavyProgressIndicator` |
| `SplitButton` | `SplitButtonLayout` (+ `SplitButtonDefaults.LeadingButton`/`TrailingButton`) |

- **Still `@ExperimentalMaterial3ExpressiveApi`:** `LoadingIndicator`, `ContainedLoadingIndicator`,
  `LoadingIndicatorDefaults`, `PullToRefreshDefaults.LoadingIndicator`, `MaterialShapes`, `RoundedPolygon.toShape()`,
  `Morph.toPath()`, the checked/selected `DropdownMenuItem` variants. `ModalBottomSheet`, `TooltipBox` and
  `AppBarWithSearch` need `@ExperimentalMaterial3Api`.
- **Stable, no opt-in:** `MaterialExpressiveTheme`, `MotionScheme.expressive()`, `MaterialTheme.motionScheme`,
  `ButtonGroup`, `ButtonGroupDefaults.connected{Leading,Middle,Trailing}ButtonShapes()`,
  `ButtonGroupDefaults.ConnectedSpaceBetween`, `ToggleButton`, `ButtonDefaults.shapes()`, `IconButtonDefaults.shapes()`
  and the `IconButton`/`FilledTonalIconButton(onClick, shapes, …)` overloads, `TopAppBar(title, subtitle, …)`,
  `MediumFlexibleTopAppBar`, `LargeFlexibleTopAppBar`, `HorizontalFloatingToolbar`, `FloatingActionButtonMenu`,
  `LinearWavyProgressIndicator`, `CircularWavyProgressIndicator`, the `ListItem(onClick, …) { content }` overloads,
  `SegmentedListItem`, `ListItemDefaults.segmentedShapes(index, count)`, `HorizontalCenteredHeroCarousel`,
  `Shapes.largeIncreased`/`extraLargeIncreased`/`extraExtraLarge`, the `Typography.*Emphasized` roles, the
  `Typography(fontFamily = …)` constructor, `NavigationSuite(type) { NavigationSuiteItem(…) }`,
  `NavigationSuiteType.ShortNavigationBarCompact`/`ShortNavigationBarMedium`/`WideNavigationRailCollapsed`/
  `WideNavigationRailExpanded`, `DropdownMenuPopup`, `DropdownMenuGroup`, `MenuDefaults.groupShape`/`itemShape`.
  Shared transitions (`SharedTransitionLayout`, `sharedBounds`, `rememberSharedContentState`) are stable in Compose
  animation 1.10.
- **Haptics** (`compose-ui`): `HapticFeedbackType.SegmentTick`, `VirtualKey`, `ToggleOn`, `ToggleOff`,
  `Confirm`, `Reject`, `GestureThresholdActivate`, `GestureEnd`, `ContextClick`.
- **Deprecated:** `ListItem(headlineContent = …)`; use the overload whose headline is the trailing `content` lambda.

**Signature traps:**

- `ButtonGroup(overflowIndicator = …) { … }` is the only public overload and `overflowIndicator` is required. For a
  connected single-select group, use a `Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.
  ConnectedSpaceBetween))` of `ToggleButton`s with the connected shapes (the official samples' pattern).
- `CircularWavyProgressIndicator(progress: () -> Float, …, amplitude: (Float) -> Float, …)`: the determinate overload
  takes `amplitude` as a lambda; the indeterminate one takes a `Float`.
- `PullToRefreshDefaults.LoadingIndicator(state, isRefreshing, modifier, containerColor, color, elevation,
  maxDistance)` is a member of `PullToRefreshDefaults` and experimental.

### 12.2 Rules for every package

1. **Motion:** every animation takes its spec from `MaterialTheme.motionScheme`: `*SpatialSpec` for position, size,
   scale and shape, `*EffectsSpec` for alpha and colour. No `tween(…)`, no hand-written `spring(…)`. "Remove
   animations" snaps.
2. **Shapes:** corners come from `MaterialTheme.shapes` or, for anything else rounded, from `SaltboardTheme.corners`
   (§2.3), and fully rounded elements always have round ends; `MaterialShapes` only through `SaltboardExpressive.kt` wrappers. Interactive controls use the
   `shapes = …` overloads with `core/ui/components/ComponentShapes.kt`, so they morph on press or check.
3. **Typography:** numbers use the `*Emphasized` roles + `tnum` (`metricNumber()`); card and bar titles may use
   `title*Emphasized`, body text never does. Units stay two steps smaller and regular weight (§2.2).
4. **Colour and containment:** data (chart series) uses the fixed `SaltboardTheme.colors.series*` tokens, never
   dynamic `secondary`/`tertiary`, so dark mode looks as colourful as light mode. Hierarchy comes from tonal surfaces
   and corner size, not elevation. Cards take topic colours from `SaltboardTheme.topics` within the colour budget
   (§1, §2.1).
5. **Haptics:** a tap that leads elsewhere clicks (`VirtualKey`), a tap that changes a choice ticks (`SegmentTick`), a
   switch plays `ToggleOn` / `ToggleOff`, everything else is silent (table in §8). One `VirtualKey` per user page change
   (also from a TalkBack two-finger swipe) and one `Reject` per gesture at an end. One feedback per tap, through
   `core/ui/haptics` (`LocalHapticFeedback`, which follows the system setting; no `VIBRATE` permission).
   Never on plain scrolling.
6. **Edge-to-edge and predictive back:** never intercept system back. The NavHost handles screen-to-screen predictive
   back; `navigation/PredictiveBackFrame.kt` only observes the gesture to draw the card. `PredictiveBackHandler` only
   for in-screen overlays. Nothing interactive sits under the gesture bar.
7. **Experimental APIs:** only `core/ui/components/SaltboardExpressive.kt` and `core/ui/theme/TypeRoles.kt` opt into
   `ExperimentalMaterial3ExpressiveApi`.
8. **Compile safety:** use only the names in §12.1. Push an unverified API in its own commit, so a red build points at
   one change.
