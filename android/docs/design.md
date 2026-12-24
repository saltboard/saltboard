# Saltboard — Design spec (Material 3 Expressive)

Read with `docs/product.md` (IA and data are defined there). Target: Compose Material 3 **1.5.0**, Material 3
Expressive. Why M3E and smooth corners: `docs/adr/0017-translucent-bars-and-smooth-corners-on-by-default.md`; why the
standard bars are the default and the translucent ones an option: `docs/adr/0019-standard-bars-by-default.md`.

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
`core/ui/components/SaltboardExpressive.kt` (`SaltboardLoadingIndicator`, `SaltboardPullToRefreshBox`, `ActivityGlyph`, `SaltboardStateIcon`, …), the only file
that opts into `ExperimentalMaterial3ExpressiveApi`, so that an API change touches a single file.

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
Dynamic color is **off by default** (Settings toggle "Use wallpaper colors", `AppPreferences.DEFAULT_DYNAMIC_COLOR`; a
stored choice is kept) and changes the page, bars and buttons, not the cards. The app's own schemes below follow M3
tonal roles. Regenerate them with Material Theme Builder from the seed and keep these values unless the builder disagrees by more than one tone.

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

**Dark surfaces are brand-tinted and stepped** (dark mode must look as colorful as light mode). The container
levels are far enough apart that blocks separate from the background: the neutral card (topic colors below) on `surface`
1.21:1, `surfaceContainer` 1.28:1, `surfaceContainerHighest` 1.71:1. `onSurface` stays 8.4:1 and `onSurfaceVariant`
6.4:1 even on `surfaceContainerHighest`. With dynamic color on, the dynamic roles keep the chrome (bars, buttons, surfaces).

**Topic colors.** `SaltboardTheme.topics` (`core/ui/theme/TopicColors.kt`) holds the neutral card and, per topic, the
filled card (`block`), the `accent` with the glyph colour on it (`onAccent`), the chart `series` (the accent) and the
badge's shape. **Every card of the app is the neutral card** (`SaltboardCard`, `MetricTile`) unless its
screen gives it a topic block or the hero tone, so two neutral surfaces never stand side by side. Light and dark, **never** dynamic; feature code names a topic, never a hex value.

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

The glyph on the accent is `#FFFFFF` in light and `#101818` in dark. Contrast, lowest value of all topics
(`TopicColorsTest`): text 9.4:1, quieter text 5.6:1, accent on its own block 3.8:1 and on the neutral card 5.2:1, glyph
on accent 5.2:1. **Data shapes** (bars, lines, calendar days, stages) reach at least 3:1 against their card, or have an
outline that does. On the hero, text has 8.0:1 and quieter text 5.9:1; its badge and bar are drawn in its text colour. On the hero of Me
it is 8.7:1 and 6.0:1, and its chart is drawn in the text colour, too (`ChartInk`).
`topics.data` holds the shades of parts of one whole, which no topic has: the sleep stages on the sleep block, the resting
share of stress and of calories on the neutral card, and the bars and filled days on the hero (`heroBar`, with
`onHeroBar` for the numbers in them). `topics.inner` is the tone of a tile inside a neutral card (`#EEF1F4`, dark `#263541`),
so it never mixes the greenish surface steps with the blue-grey card. Shades that lie beside each other also differ by height, stripes or
a gap, and by name in the legend (`SaltboardStackedBar`).
Color-vision check (Machado 2009, full severity, ΔE76): some topics look alike to a color-blind person, above all
**sleep and energy** (0.5 apart for deutan in light, 3 in dark), so the badge shape and the name are required, not
decoration, and no chart tells two topics apart by color alone. The test lists every such pair; heart and energy, side
by side in the vitals row, stay at least 61 apart.

**Data-series colors.** `SaltboardColors.seriesSteps` / `seriesIntensity` / `seriesBattery` are fixed identity colors for data, like
the activity colors: they **never** follow dynamic color and never come from `secondary`/`tertiary`, so charts stay vivid
in dark mode and with a low-chroma wallpaper. The metric details use one each for steps,
intensity minutes and Body Battery. `seriesSteps` is the brand teal and is also the default chart series color and the
"today / selected bar" accent. Charts always carry labels, so color is never alone.

| Token | Light | Dark | Light contrast (`surface` / `surfaceContainerHighest`) | Dark contrast (`surfaceContainer` / `surfaceContainerHighest`) |
|---|---|---|---|---|
| `seriesSteps` | `#00806E` | `#2DE0C4` | 4.6 / 3.8 | 8.7 / 6.5 |
| `seriesIntensity` | `#A86400` | `#FFB23E` | 4.5 / 3.6 | 8.1 / 6.1 |
| `seriesBattery` | `#1F6FD1` | `#7AA7FF` | 4.7 / 3.8 | 6.1 / 4.6 |

All ≥ 3:1 (graphics). WCAG 2.x formula. Color-vision check (Machado 2009 simulation at full severity, CIELAB ΔE76, smallest pair):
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

| Type (`typeKey` group) | Light | Dark | Icon (Material Symbols Rounded) |
|---|---|---|---|
| Run (running, treadmill) | `#B35900` | `#FFB067` | `directions_run` |
| Bike (cycling*) | `#0061A4` | `#9ECAFF` | `directions_bike` |
| Swim (open water, pool) | `#00739A` | `#7FD0F5` | `pool` |
| Water sports (wakesurf, wakeboard, surf, kite, wing and foil, SUP, kayak, sailing, water ski, rowing) | `#007A5E` | `#5FE0B4` | `surfing` |
| Walk / hike | `#6750A4` | `#CFBCFF` | `hiking` |
| Strength / cardio (strength, HIIT, yoga, indoor cardio machines: rowing machine, elliptical, stair climber) | `#A03B7A` | `#FFAEDA` | `fitness_center` |
| Other | `#5A6461` | `#BEC9C5` | `exercise` |

Activity colors **do not** follow dynamic color. They are identity colors.

**Sport tones.** In the activity list the row's colour means the sport: `SaltboardTheme.topics.of(group)` (`SportTones.kt`) is a
pale tone of the activity color, and the badge on it is filled with the activity color itself, its icon in the tone. Paler
than the topic blocks, because a list can hold one sport from top to bottom; the rest of that screen stays neutral.

| Sport | Light: container, text, quieter text | Dark: container, text, quieter text |
|---|---|---|
| Run | `#FFE9C6` `#402800` `#6A4F20` | `#4A2F0A` `#FFE0B0` `#D8B989` |
| Bike | `#D5E7FF` `#002848` `#2A5070` | `#0A3158` `#D0E8FF` `#A2C0DC` |
| Swim | `#CAEEFA` `#00303F` `#22566A` | `#073B4F` `#C6ECFC` `#98C4D6` |
| Water sports | `#C2F3E7` `#00302A` `#215A50` | `#044438` `#B8F8E4` `#90CDBB` |
| Walk / hike | `#E6DFFF` `#241A50` `#4B4378` | `#352C5E` `#E6DEFF` `#BDB4DE` |
| Strength / cardio | `#FFDFED` `#451030` `#70395A` | `#4F2441` `#FFDDEF` `#DDB1CB` |
| Other | `#E4E9E7` `#1D2725` `#47524F` | `#2C3836` `#E2EAE7` `#B4C0BC` |

Lowest contrast of all sports (`TopicColorsTest`): 9.3:1, quieter text 6.1:1, badge on its row 4.0:1. Some of them
look alike to a color-blind person, so the icon and the name are required.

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
  `core/ui/components/ComponentShapes.kt`: the M3E defaults in the app's corner style) so they morph on press or check.
- **Smooth corners (experimental, #42):** a corner style (Settings → Appearance → "Smooth corners
  (experimental)", DataStore `use_smooth_corners`, on by default, a stored off is kept, applied at once). With it on, every rounded corner keeps
  its radius but is drawn with continuous curvature (a "superellipse" corner): `CornerRounding(radius, 1.0)` of
  `androidx.graphics.shapes` (the library `MaterialShapes` is built on, already part of material3): two flanking curves
  ease from the straight sides towards the circle of the same radius and meet at the corner's middle, so the curvature
  never jumps and the corner starts 2 × radius from the vertex. Smoothing 1 (the library's maximum) because at the same
  radius smaller values barely show: at 0.6 the outline leaves the circular arc by under 1 % of the radius (a third of a
  pixel on a card), at 1 by up to about 3 %, most visible on sheets, dialogs, the hero card and the
  cards; the apex stays on the arc, so no corner looks sharper. Where a side is too short, the library gives up
  smoothing before radius, so capsules keep round ends (only their long sides ease into them) and circles stay circles.
  The setting does not apply to the floating tab bar (translucent-bars.md): its capsule (with its
  shadow, edge and clip), the selection lens and the tabs' press ripple always have circular ends
  (`FloatingTabBarDefaults.Corners`). On a capsule only 64 dp tall the smooth long sides make the middle of the bar read
  thick, and the lens's 4 dp inset from the rim looks uneven where the two smooth outlines meet the ends; circular ends
  keep the lens concentric with the bar and the inset even all the way round.
  - **One source.** `SaltboardCorners` (`core/ui/theme/SaltboardCorners.kt`, read as `SaltboardTheme.corners`) builds every
    rounded shape: the theme's scale (`follow(Shapes)`), `shape(radius)`, `capsule`,
    `Circle`, component shapes (`follow(shape)` rebuilds an M3 default with the same corner sizes), and for canvases
    `roundRectPath(rect, radii)` and `fillRoundRect(…)` (chart bars, tooltips, reference chips, the tab bar's lens, the
    share image's map credit); the floating tab bar uses `SaltboardCorners.Circular` whatever the
    setting. `ArchitectureRulesTest` fails on a `RoundedCornerShape`, `CircleShape`, `drawRoundRect`,
    `RoundRect` or `CornerRadius` anywhere else. With the option off it returns exactly the circular shapes.
  - **Smooth shapes are `CornerBasedShape`s** (`SmoothCornerShape`), so M3 can `copy` them (top-only sheet shapes,
    segmented list items) and animate between their sizes (`lerp`: button press and toggle check morphs).
  - **Performance.** Outlines are cached by size and radii (256 entries, `SmoothCorners`); a shape is built once per size
    it is drawn at, then reused while scrolling.
  - **Not covered:** the floating tab bar (always circular, above); M3 parts that take no shape and draw their own
    capsule or circle (the `Switch` track and thumb, the radio button, `Badge`, the M3E navigation bar's indicator,
    slider, progress indicators, date picker day cells), and `MaterialShapes` (cookie and burst shapes, which have no
    rectangle corners).
- **Spacing:** 4, 8, 12, 16, 24, 32, 48 dp. Screen gutter 16 (24 at medium width or wider). Card padding 16.
  Card-to-card gap 12. Section gap 24. Number-to-label gap 4.
- **Elevation:** show hierarchy with tonal surfaces and corner size, not shadows (M3 Expressive containment). Cards are `Card`
  (filled, the neutral card of §2.1, `large`) at 0 dp. The steps card of Today has the hero tone and `extraLarge` corners; tiles inside cards use `surfaceContainer` blocks; insight messages use `secondaryContainer`
  with icons and text in `onSecondaryContainer`. No `ElevatedCard`.
  The top app bar takes `surfaceContainer` when scrolled. Sheets sit at level 1 tone.

### 2.4 Motion

- Root: `MaterialExpressiveTheme(motionScheme = MotionScheme.expressive())` (stable). Components pick up
  spring specs automatically. Every hand-written animation takes its spec from `MaterialTheme.motionScheme`: no `tween(…)`, no `spring(…)`.
- Navigation: pushed screens slide in a quarter width (`defaultSpatialSpec`) and fade (`defaultEffectsSpec`); switching tabs only fades.
- Use the **expressive** springs (`defaultSpatialSpec`, `fastSpatialSpec`) for spatial moves: goal bar fill, card expand
  and the shared-element transition from row to detail. Use `defaultEffectsSpec` for color and alpha, because it does not overshoot.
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
  hand-written swipe gesture elsewhere). The screens that step through days, weeks or months host it through one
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
| App nav (Today · Trends · Activities · Me) | `NavigationSuite` + `NavigationSuiteItem` in the app's own `TabBarShell` (§4): short navigation bar on phone, wide navigation rail ≥ 600 dp; filled icon when selected, outlined otherwise; every tab with its label (§4.1); or the floating tab bar (§11) | stable |
| Top bar (Today, Trends, Activities, Me; Day and the list of all metrics, metric details and joined sessions with a back arrow, the last with a menu for `⚙`) | `SaltboardMainTopBar`: title with `arrow_drop_down` and the whole date under it, one button that opens the picker; then `‹` `›` with `saltboardIconButtonShapes()` (morph on press), and `⟲` off the current period where there is room. On Me the person's glyph before the title (40 dp, on the water block), and the channel badge and `⚙` at the end; with large text in a narrow window (effective width under 240 dp) the badge stands under the date, which needs the width. On the page's colour, no divider, no change of colour on scroll. Laid out in the app, not with M3's `TopAppBar`: its fixed height cuts large text, and it has no place for the arrows under the date. Three forms by effective width (§4.1). Title and date slide on a change of period (`fastSpatialSpec`, `defaultEffectsSpec`). Spec: `docs/ux-period-navigation.md` §1 | custom |
| Top bar (Settings and its screens) | `SaltboardTopAppBar`: `MediumFlexibleTopAppBar` with `exitUntilCollapsedScrollBehavior` (large title collapsing on scroll), subtitle + channel badge (`ChannelBadge`); small `TopAppBar` without a scroll behavior | stable |
| Top bar (detail) | `TopAppBar` transparent over map → `surfaceContainer` after collapse | stable |
| Period pickers | Day and Week: `DatePickerDialog` (+ "Today" / "This week"); Month: `SaltboardMonthPicker` (`AlertDialog`, year row + 3×4 grid of `ToggleButton`s; the selected month is checked and morphs). No in-content stepper | stable |
| Period swipe | `SaltboardPeriodPager` on `SaltboardHorizontalPager` (reverse, current page = latest) on Today, Trends and the metric details (§2.4); arrows, picker and `⟲` spring the pager there (`springToPage`); title animates with `AnimatedContent` (`fastSpatialSpec` slide + `defaultEffectsSpec` fade). The new page, and the preview during the swipe, opens at the reader's place (same first card and offset, `PagedScrollMemory`); only a tab reselect goes back to the top | stable |
| Metric tile | `MetricTile` in a `MetricTileRow` (`core/ui/components`): neutral card, `CardHeader` with a `TopicBadge`, number, `StatusLine`s; one height, labels and numbers aligned (§4.1), one TalkBack stop, `CardTap` haptic. Used by the vitals row; elsewhere `Card` (filled) for most; tonal hero (`surfaceContainer`, `extraLarge`); `OutlinedCard` for empty/locked cards | stable |
| Two tiles side by side | `MetricTilePair`: `MetricTile` or `TopicTile` (a tile with content of its own); the label stands beside the badge while every label of the pair fits there (`CompactLayout.pairForm`) | stable |
| Goal bar | `GoalBar` (straight) and `WavyGoalBar` (`LinearWavyProgressIndicator`, still) on a track of the same hue | stable / [exp] |
| Parts of one whole | `SaltboardStackedBar`: 2 dp gaps, each part with its colour, height and fill (plain or striped); `SegmentSwatch` in the legend | custom |
| Curve of a day | `DayCurve`: 24 hours wide, highest and lowest value marked, a dot at the last sample, dots for the hours to come | custom |
| Quiet row | `QuietRow`: an outlined row on the page's colour with glyph, name, value and small dated text; `QuietLink`: the same row that leads somewhere, with an icon and no value | stable |
| Dots of a small group | `DotPlot`: one dot per value on an axis, equal ones on each other, one marked by its shape and label; the whole plot is the tap target (the own months of Me) | custom |
| Bars of a week or month | `PeriodBars`: from zero, one slot per day, the value in its bar, above it or left to the touch, a dashed line for a goal, today as an outline (steps and nights of Trends) | custom |
| Calendar of a month | `MonthCalendar`: a filled Sunny shape at the goal, else a ring with a thick arc for the share, a dot, a frame for today; `PeriodLegendItem` explains the marks | custom |
| Rows of a list card | `RowsCard` with `MetricTextRow` or `MetricListRow`: badge, title, small text and a value at the end, each row a button of its own (Trends, Me) | stable |
| Small chart of a tile | `SmallLine` (gaps in the data break it, a dot at the end, a band for the usual range) and `SmallBars`: no axis; the values that matter are written beside them, and TalkBack reads those | custom |
| Status chips (HRV "Balanced") | `AssistChip` (non-clickable → `SuggestionChip`) with trend-color leading icon | stable |
| Activity filters | `FilterChip` row: the period, every sport, a chip per sport with its time, "More sports" with a sheet (`docs/ux-activities.md` §3) | stable |
| Activity rows | `ActivityRow`: `SaltboardCard` in the sport's tone (§2.1) with `ActivityLine` (glyph, name, date and time, duration and distance, key value with its name, `rowMetric`) and a chevron; the card of Today uses the same line | custom |
| Month group headers | sticky `stickyHeader` with `titleLarge` and the month's number and time at the end (`BesideOrBelow`) | stable |
| Metric explanation | `ModalBottomSheet` opened by tapping the card's `ⓘ` | stable |
| Refresh (user pull) | `SaltboardPullToRefreshBox`: `PullToRefreshBox` + `PullToRefreshDefaults.IndicatorBox` (56×40 dp pill, loading-indicator colors) with the surf wave inside, `GestureThresholdActivate` haptic | stable / [exp] |
| Background refresh (automatic) | `SaltboardRefreshBar`: the surf wave as a 16 dp full-width bar (primary on `secondaryContainer`) under the top bar, never together with the pull indicator | custom |
| First-load / blocking | `SaltboardContainedLoadingIndicator` (surf wave in a 48 dp `primaryContainer` circle: first load, load more); `SaltboardLoadingIndicator` (uncontained) inside buttons (Login sign-in) | custom |
| Skeletons | `Card` with `surfaceContainerHighest` pills that do not touch, in the size of the text they stand for (`SkeletonText`, `SkeletonLine`), shimmer via `defaultEffectsSpec` alpha | custom |
| Errors | `SnackbarHost` in scaffold: "Couldn't refresh" + "Retry" action, through `RefreshMessages` | stable |
| Attribution line with the state of the data | `DataSourceLine`: "Data from Garmin", then the age or "Offline" (`cloud_off` icon) in `onSurface`. A tap refreshes. Each state of the data is said in one place: `docs/ux-empty-states.md` §1.1 | custom |
| Login buttons | `Button` (Sign in), `OutlinedButton` with `open_in_new` (Create a key) | stable |
| Key field | `OutlinedTextField` (expressive `roundedShape`), `PasswordVisualTransformation`, trailing paste + visibility icons | stable |
| Settings | `ListItem`s in `Card` groups; `Switch` for dynamic color; `AlertDialog` for log out | stable |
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
│ ←                    ⋮   │ over map│ ← Settings              │
│      ~~~ track ~~~       │ 40% h   │ ACCOUNT                  │
│   ●start      ⚑end       │         │  Display name            │
│╰────────────────────────╯│ 28dp    │ API KEY                  │
│ (🏄) Wakesurf            │ bottom  │  Keys are valid 1 year…  │
│ Sun 2 Mar, 18:25 · Lagoon│ corners │  Create a key ↗          │
│ ┌1:12:04┬6.4 km─┬31 km/h┐│ stats   │  Replace key             │
│ │Duration│Dist. │Max spd││ grid    │ APPEARANCE               │
│ ├────────┼──────┼───────┤│ 3 col   │  Use wallpaper colors [○]│
│ │132 bpm │171   │ 640   ││         │ ABOUT                    │
│ ╰────────┴──────┴───────╯│         │Saltboard 0.1.0 BETA·3 Dec│
│ ╭ Heart rate ──────────╮ │         │  Made by B. Krukowski    │
│ │                      │ │         │  Contact & feedback ↗    │
│ │                      │ │         │  Releases on GitHub ↗    │
│ ╰──────────────────────╯ │         │ [  Log out  ] (error)    │
└──────────────────────────┘        └──────────────────────────┘
```

**Detail map behavior:**

- The map is 40% of the screen height and draws edge-to-edge under the status bar. Its bottom corners are 28 dp. On scroll it collapses with parallax
  (0.5×) down to 0. The `TopAppBar` fades in over the last 20 % of the collapse that brings the content up to the bar, so
  it is fully solid before any content can scroll under it (content never shows through a top bar, on any screen).
- The map does not take scroll gestures inside the scroll view. Tap it to open a full-screen map route.
- With no GPS there is no header image: a plain solid top bar and the title block; a water sport gets the illustrated
  header card instead (`docs/ux-art.md` §6.3).
- The stats show before the track (the activity details, the largest download). While the details load, while the FIT
  file loads after details without a track (its positions stand in), or after the details failed, the header keeps
  its 40 % with a `surfaceContainerHigh` placeholder when the summary has a start position (TalkBack: "Loading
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
**200 %** (docs/ux-i18n.md §2.8). Every width and font threshold lives in `core/ui/CompactLayout.kt` (pure
functions, `CompactLayoutTest`); screens read the window width with `windowWidthDp()`
(`LocalWindowInfo.containerSize`) and the font scale with `currentFontScale()`, never `Configuration.screenWidthDp`.

| Below 360 dp (narrow) or at a large font | Rule |
|---|---|
| Tab bars (M3E bar and rail, floating tab bar) | Every tab always shows its icon and its whole label, all labels in one size, so nothing moves or changes when the tab does; the label is also the tab's name. The labels are single words, so a second line cannot help: where the longest one does not fit its tab ("Actividades", "Aktywności", "Aujourd’hui" at a large font), all of them first lose the extra space between their letters and then get smaller until it fits: never below 12 dp, their size at 100 %, and never cut (`TabLabels`). With the four tabs, in Spanish, the tightest language, at 200 % on a 360 dp phone they are about 1.3 times their size at 100 % in the M3E bar and 1.1 times in the floating bar. The bars grow with the label. The room of a label: a tab's share of the window less 4 dp on each side in the M3E bar (72 dp at 320 dp), 60 dp less where it stands beside the icon (a phone on its side), 80 dp in the rail; in the floating bar 10 dp less than its tab, whose ends are round (64 dp at 320 dp and 70 dp at 360 dp). "Actividades" needs 68.5 dp at 100 %, 63 dp without the space between the letters; the Japanese tab says 運動, because アクティビティ, the word everywhere else and the title of the screen, needs 88 dp. |
| Floating tab bar | Side inset 8 dp instead of 16 dp below 360 dp. |
| Metric tile rows (`MetricTileRow`; every row that moves to the new look) | By **effective width** = window width ÷ font scale (`CompactLayout.effectiveWidthDp`, `tileForm`), one number for narrow windows and large text. From 400 dp three tiles share the row and show a chevron; from 340 dp they share it without one; below 340 dp each has its own row; below 240 dp a card also holds one item per line (the label goes under the badge). Texts in a shared row are worded to fit it: a label on one line, at most two lines under the number. A word that is still wider than its tile's share (bold text of the system) sends the tiles into rows of their own too: never a cut or a break inside a word. Heights are minimums: tiles side by side are as tall as the tallest needs. |
| Legends and other small entries | `EvenColumns`: as many equal columns as the widest entry allows, down to one. `BesideOrBelow`: two parts side by side while both fit, else one under the other. |
| Chip rows | Scroll horizontally (Activities filter bar) or wrap (`FlowRow`, Share options); never squeeze. |
| Connected button groups (History range buttons, metric switches, Week and Month of Trends) | `ConnectedChoiceRow`: the buttons share the row while every label fits its share whole (at most two lines, range labels one, broken only between words, `ChoiceLabelFit`); otherwise the group scrolls horizontally at the labels' natural one-line width, with the edge spring and edge haptics, and the selected choice is scrolled into view. A switch inside a card that must show all its choices (`wraps`, the own months of Me) puts them two in a row, or one, instead. Never an ellipsis, never a word cut in the middle. |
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
- **Gridlines:** at most 3 horizontal gridlines, 1 dp, `outlineVariant` at 50%. No vertical gridlines. No chart border.
- **Axes:** the Y axis sits on the right with 3 to 5 labels at round steps (`roundTicks`: 1, 1.5, 2, 2.5, 3, 4, 5, 6 or 8 times a power of ten). The X axis shows day initials (Week) or 1/8/15/22/29 (Month), or
  hour marks 0/6/12/18 (24 h). Labels use `labelSmall` with `tnum`.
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
- **Line:** 2 dp stroke, round joins, no points, area fill gradient from 20% to 0% only for HR.
- **Bars:** 60% of slot width with 4 dp top corner radius.
- **Interaction:** tap or drag shows a **marker**: a 1 dp vertical guide and an `extraSmall` tooltip (`inverseSurface`) with the value
  and unit. A haptic `SegmentTick` fires per step. The tooltip hides on release after 2 s. Charts do not zoom.
- **Height:** 160 dp in cards, 200 dp on detail.

## 6. Map (MapLibre)

- **Tiles:** OpenFreeMap vector styles, `liberty` for light and `dark` for dark mode. Choose the style with `isSystemInDarkTheme()`.
  Show attribution with the MapLibre attribution button at the bottom start and the credit "© OpenFreeMap ©
  OpenMapTiles © OpenStreetMap" at the bottom end, both 8 dp above the map's bottom edge and 16 dp from its side
  edges (plus the navigation bar and cutouts on the full-screen map), so they stay at the bottom at every font size.
  The credit is laid out left to right in every language without letter spacing, follows the font scale up to 130 %
  (at most two lines on the narrowest header map, a 320 dp window) and grows upwards and towards the start
  (`MapCredit`).
- **Track:** the activity color at 5 dp width, with a 7 dp casing underneath (white in light mode, `#0F1514` in dark).
  Joins and caps are round. Skip `valid == false` points. Under a selected lap the whole track is the context: 3 dp in
  `outline`, never translucent, over a 5 dp casing (`TrackWidths`), at least 3:1 against both basemaps
  (`LapContextContrastTest`).
- **Markers:** start is a 14 dp circle filled `#1A6B3C` (`trendGood`) with a 2 dp white ring.
  End is a 16 dp checkered-flag disk (black and white). The two differ **by shape**, not only by color.
- **Camera:** fit to bounds with padding of 48 dp on the sides and 48 dp on top plus the status-bar inset,
  plus 56 dp at the bottom (for the rounded corner). Max zoom 17. No animation on first render.
  A 250 ms ease applies on rotation.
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
    It also has `customActions` "Next day" and "Previous day" that announce each bar's value.
  - Units are spelled out in descriptions ("beats per minute", not "bpm").
  - Every top app bar title is a heading (`SaltboardTopAppBar`), so heading navigation reaches each screen's title.
- **Font scale up to 200%:** use no fixed heights on text containers. The totals row wraps into a 2×2 grid when
  `fontScale > 1.3`. The 3-column stats grid becomes 2 columns. Hero numbers are capped at `fontScale` 1.5 with
  `TextAutoSize` and a minimum of `headlineLarge`, so they never truncate.
- Predictive back and "Remove animations" are respected. Edge-to-edge content uses `WindowInsets.safeDrawing`, and nothing interactive sits
  under the gesture bar.

**Haptics** (Android 16 / M3E): chart scrubbing per step `SegmentTick`; toggles `ToggleOn` / `ToggleOff`; connected button
group change `SegmentTick`; pull-to-refresh threshold `GestureThresholdActivate`; goal-met badge `Confirm`; login error `Reject`.
Paging (`SaltboardHorizontalPager`, `ScrollHapticPolicy`): one `VirtualKey` (a full click) per user page change, played
when the position first reaches the new page (before the overshoot), none when a swipe snaps back, never two within
60 ms; one `Reject` (a double click, a different pattern, so the end never reads as another page) per gesture when a
drag pulls past the first or last page (today / the oldest day) or the end of a scrolling chip row (activity detail,
Activities filters) or of a connected button group that scrolls (§4.1). Only drags play them. A TalkBack
two-finger swipe reaches the app as a drag, so it gives the same one click per page change as a one-finger swipe:
the same feedback with and without TalkBack, one tick per page (not per scroll step), on the
vibration channel next to TalkBack's spoken announcement of the new period (#160).
Accessibility scroll actions (TalkBack's scroll actions, Switch Access, Voice Access) and arrows, pickers and "Today"
jumps are silent: nothing is under a finger, and TalkBack or the button gives its own feedback. "Remove animations"
keeps both. `LongPress` is not used: a heavy click is too much for fast swiping. No other haptics on scrolling.
A tap on a metric tile plays one `VirtualKey` (`SaltboardHaptic.CardTap`, in `MetricTile` only).
Floating tab bar drag: one `VirtualKey` per tab the finger crosses (a step above `SegmentTick`, as a page change) and a
`SegmentTick` on release (§11).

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

> **Naming:** the setting is shown to users as **"Illustrations"** ("Sport scenes, card art and playful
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
  holding the wing up), SUP (an upright paddler), waterski (a skier leaning back on two skis). Land sports and swims have
  a person too: runner, trail runner, walker, hiker (backpack, pole), cyclist on a road bike, freestyle swimmer in the pool
  and in open water; strength and indoor cardio stay still lifes. People are one-colour silhouettes in the scene ink
  built from tapered limbs with no lumps at the joints (`design/sport-art/figures.py`, shared with the sport bands); the
  runner is a lean figure mid-stride with visible feet, and the runner and the cyclist cast a small flat shadow on the
  ground. The light road is a mid grey, so the dark ink keeps at least 3:1 on it in every setting. Boards point their nose where the rider travels, fins
  under the tail; equipment keeps real proportions to a person (`design/sport-art/README.md`, Figure rules).
  Other sports: run (a road that comes in from the left foreground and bends away to the sun on the right, so the
  side-on runner runs along it), trail run (hill trail), walk (beach with footprints), hike (peaks with a summit flag),
  pool swim (lane ropes), open water (course buoys), cycling (road bike), strength (kettlebell and dumbbell on the beach),
  indoor cardio (heartbeat line over the sea). Mapping from `typeKey`: `SportMotif.fromTypeKey` (treadmill, indoor cycling and
  rowing count as indoor cardio). Each layer has a light paint (pale dawn sky, so dark status-bar icons stay readable) and a
  dark one (dusk sky, light icons); the art follows light/dark but not dynamic color, like the activity colors.
- **Where (`docs/ux-art.md` §2, §6): art lives only inside cards.** A water sport (`SportMotif.isWater`:
  wakesurf, wakeboard, surf, kitesurf, windsurf, wingfoil, SUP, waterski) without GPS gets the **illustrated header card**
  (`SportHeaderCard`): the full-colour scene on top of an `extraLarge` card (136 dp, empty sky cut except for the kite,
  sail and wing), the scenes' front wave colour (`w4`) continuing below it with a sea-ink scrim, and the title, date ·
  place and attribution in fixed light ink (≥ 7:1 in light and dark, unit-tested). The card is one TalkBack node; it grows
  with the font scale and never puts text on the scene. It is the accepted exception to "art never adds height" (its
  header is still shorter than the 40 % map header). With GPS the map is the header and the title block has no art.
  Art is never drawn inside stat tiles.
  List rows (Activities, Today) get a small accent at the bottom of the activity glyph (`ActivityGlyph(motif = …)`): water,
  a lane rope, hills or a road in the activity color, kept below the icon so its contrast is unchanged; strength and indoor
  cardio get none.
- **Micro-moments:** a reached goal is said in words with a check ("Goal of 8,000 met"), without confetti. Copy: "No activities yet. Time to catch a wave?", the 150-intensity-minutes insight ends
  "Nice work." No text contains an emoji: TalkBack reads its name aloud. Errors, numbers and labels stay plain.
- **Background art (`docs/ux-art.md` §2, §5):** `SurfScene(variant)` in `core/ui/art/SurfScene.kt` draws the island
  with a palm and two boards, the sun on the horizon and layered waves. Sky, sun, waves, foam and glint are parametric
  (`SurfSceneLayout.kt`, unit-tested); the island motif is generated into `SurfSceneData.kt`. Two modes: **full** (fixed
  palette, light dawn / dark dusk with stars) where no text overlaps it, and **tonal** (`primary` blended over `surface`,
  opaque blends so overlaps never add up; alpha ≤ 0.16 and, with dynamic colour, scaled down at runtime when the
  strongest pixel would pass 1.3:1 light / 1.4:1 dark). Placements: Login (full, §5 of the spec), the steps card of Today (full, in its
  end corner), the empty-state postcard
  (`SaltboardStateView(postcard = true)`: no data, filtered list, first sync; errors keep the icon), the Settings footer
  ("Made for wakesurf days", 130 dp to the bottom edge; with translucent bars it also runs behind the bars) and the end of
  the Activities list (170 dp under "That's every activity since …"; on a short list the item grows to the bottom
  of the viewport with the beach anchored to its bottom, and the water also runs behind the floating tab bar, so it
  never stops mid-screen; `listEndMinHeightPx`). Every placement reads `LocalSurfArt` ("Surf art"
  in Settings, provided by `MainActivity`); the art is cleared from semantics and never sits under a control. With
  translucent bars the art is content, so it scrolls under the translucent chrome like everything else.
- **Card wave (`docs/ux-art.md` §6.1):** cards get their decoration through
  `CardDecoration` (`core/ui/art/CardDecoration.kt`, a sealed interface: `Wave(size)`, `SportBand(kind)`, `None`);
  each variant owns its bottom inset, so padding and skeletons follow the variant. To add a variant, implement it
  there and add its branch to `Modifier.cardDecoration` (`CardWave.kt`). `CardDecorationStrategy.forActivityStats`
  gives the activity stats card the wave only for a water sport (`SportMotif.isWater`) with GPS, or that sport's band
  (below); every other sport, and a water sport that shows the header card, keeps a plain card.
  The wave: three Stokes-like swells (`cos θ + 0.3 cos 2θ`) in a band 6 % of the width of the stats card (20–26 dp), clipped to the card's shape, with a 1.5 dp foam line on the front crest;
  tones from `tertiaryContainer` (back) and `primaryContainer` (middle, front), each toned to a contrast target
  against the card with its hue kept (light 1.15 / 1.38 / 1.70:1; `onSurfaceVariant` stays ≥ 4.5:1 on every layer).
  **Dark mode** is its own design, night water rather than a scaled-down light wave: layers lighter than the card,
  deep blue at the back to lighter teal at the front (1.20 / 1.45 / 1.80:1, the front held to 1.4–2.2:1 in every
  tested dark scheme), and a slightly luminous foam line (front tone + `primary`, 2.2:1 against the card), never grey
  mud and never a glow. The inset keeps the last line 6 dp above the highest crest. A one-shot roll-in with `motionScheme.slowSpatialSpec()`
  plays the first time a card appears; no loop; none with "Remove animations". One art element per screen.
- **Sport bands (`docs/ux-art.md` §6.2):** four water sports get a picture at the
  bottom of the stats card instead of the plain wave: `SportBand(Wakesurf)` (a long, low wake boat about 3.5 rider
  heights long with a raked bow, a low tower arch and a swim platform; its wake a long wave behind the stern, and a
  few rider lengths back the surfer rides its face ropeless, board flat on the water, relaxed stance), `SportBand(Wakeboard)` (boat, tow rope, the rider in the air holding the handle), `SportBand(Kite)` (kite in
  the sky, lines to the rider slightly in the air) and `SportBand(Surf)` (a surfer on a wave whose lip curls over).
  Mapping: `CardDecorationStrategy.sportBandFor` (wakesurf, wakeboard, kitesurf, surf); windsurf, wingfoil (a
  hand-held wing, not a kite), SUP and waterski keep `Wave(Stats)`. The band is 13 % of the card width (46–60 dp,
  49 dp on a 380 dp card); the card wave's three layers fill its bottom 46 %, and a small generated scene
  (`CardBandData.kt`, viewport `width × 100`) stands on them; its group (boat, rope, rider, kite, wake crest) is centred on the card and kept 12 dp inside it
 . The
  inset clears the scene's highest point by 6 dp (`cardBandInsetDp`; 27–46 dp on a 380 dp card, kite tallest), so text
  never overlaps it, also at 200 % font. Shapes carry roles, not colours (`cardBandColors`): the wave's tones and
  foam for water, the figure in a calm ink (a shade of the water, not a strong accent: the
  front wave colour with 35 % grey, toned to 3.1:1 against the front layer, darker in light and lighter in dark, so
  ≥ 3:1 against every wave tone and the card, WCAG 1.4.11; about 5.3:1 / 5.6:1 against the card) and the kite canopy in a `tertiary` accent (≥ 3.4:1,
  only over the plain card). The scene rides in with the front layer in the same one-shot roll-in; still with
  "Remove animations". Decorative: no semantics. **Adding a band:** a scene in `design/card-bands/bands.py`, a
  `SportBandKind`, a line in `sportBandFor`, regenerate (`gen_kt.py`, `preview.py`). Previews of every band
  (light/dark, 360/412/600 dp) and of the matching share scenes: `design/card-bands/previews/`.
- **Share image backdrop:** with "Surf art" on, the story/post backdrop is the activity's own sport scene
  (`SportArtBackdrop`, `shareScene`), tinted per style (Sunset light paints, Night dark paints, Lagoon light paints under
  a teal wash, Match theme resolving to Sunset or Night). Without a map or route the scene sits in the empty top slot;
  with one it moves to the bottom of the image, so the map and route keep priority. The metrics panel and the
  attribution pill are unchanged. Without "Surf art", or for a sport without a scene, the generic surf backdrop stays.
  The wakesurf, wakeboard, kite and surf scenes show the same riders as their sport bands, so the card and the
  shared image tell the same story (in every local scene setting and with Surf mode).
  The scene is placed by its subject group (`sportSubject`: figure and gear, plus the palms or local side props and
  the walk and run scenes' sun, unioned over every local setting): whole in the free band next to the text panel and the
  pill, centred across the image, scaled down only when it would not fit (`shareScenePlacement`,
  `docs/ux-activity-extras.md` §3.2; real-render previews in `design/share-previews/`). The card clips to its
  bounds, so the Share preview shows exactly what the exported PNG holds.
  Below the scene the image repeats the scene's bottom row (`SportArtBackdrop`), so no shape touches that row unless
  it spans the whole width (a road, path or trail stays above it); otherwise it would continue below the scene as a
  column with a corner. The generator checks it (`check_bottom_row`) and `ShareSceneBottomRowRenderTest` checks that
  the image's last row is one colour.
- **Local scenes (`docs/ux-art.md` §7):** the sport scenes follow where the activity started. Six settings:
  Tropical (default, the scenes above), Coast (dune grass, cool sea, lighthouse), Countryside (green hills, trees),
  Winter (snow, snowy spruces, pale sky), Mountains (rocky peaks, alpine meadow), Desert (dunes, mesas). Land sports
  get their own scene per setting (`SportArtLocalData.kt`); water sports keep their geometry and take a cool or cold
  water palette on the sky, sun, sea and sand layers (also the header card's sea under the text). `SceneClassifier`
  picks the setting offline (`SceneSetting.kt`, Natural Earth table `SceneRegionData.kt`); "Surf mode" (Settings →
  Appearance, and a switch on the Share screen) always uses the tropical scenes. Today and the background scenes are
  unchanged.
- **Sources:** the sport-art generator (`art.py`, `scenes.py`, `figures.py`, `settings.py`, `gen_kt.py`,
  `gen_local_kt.py`, previews) lives in `design/sport-art/`; the sport bands in `design/card-bands/`; the region table generator is `tools/generate_scene_regions.py`; the
  background-scene motif generator is `design/surf-scene/surf_scene.py` (writes `SurfSceneData.kt` and a
  light/dark preview sheet). Change a generator and regenerate rather than editing the data files. Check each change in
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
- **Decorative** next to a label (`contentDescription = null`); each glyph has a description string
  (`strings_metric_icons.xml`, `MetricGlyph.contentDescriptionRes`) for a place where it stands alone.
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
| `Duration` | stopwatch holding a water level | Duration, moving / active / session time, time on the water, intervals |
| `Speed` | surfboard with speed lines | Avg/max speed, avg pace, avg split (rowing, also on the share image) |
| `Elevation` | swell peaking high with an up arrow | Elevation gain |
| `Power` | bolt in a ring | Avg power |
| `Training` | target over a line of sea (a lone fin read as a shark fin) | Aerobic training effect |
| `Swim` | freestyle swimmer (head, body, arm reaching forward) over a wave line | SWOLF, strokes, stroke rate, distance per stroke, pace /100 m or /100 yd (share) |
| `WaterTemp` | thermometer standing in the sea | Water temperature |
| `Waves` | breaking wave: back, crest and a lip curling over the hollow | Total runs (wakesurf), waves (share) |
| `SweatLoss` | the coconut with a straw (full colour on the sweat tile with Surf art on) | Sweat loss |

Not shown in the app yet, planned glyphs when they arrive: hydration (coconut or a water drop), respiration (a breeze),
floors (dune steps), training readiness/status (the target).

- **Where:** Today, Trends and Me (every card, tile and row, in a `TopicBadge`), the list of all metrics, the metric detail hero (`duo` in `onSecondaryContainer`
  on a 48 dp `Cookie9Sided` in `secondaryContainer`), the activity stat tiles (18 dp `onSurfaceVariant` before the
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
  24 dp icon per board or boat water sport — wakesurf (ropeless surfer), surf (the same with a small breaking crest),
  wakeboard (twin-tip, rope), waterski (ski tip up, rope), kitesurf (crescent kite high on long lines), windsurf (sail
  taller than the sailor, clew toward the tail), wingfoil (board on its foil, wing held up), SUP (upright paddler, blade
  ahead of the feet). `ActivityGlyph` shows `SportMotif.typeIcon()` when the row has a motif (Activities, Today,
  Activity detail) and the type's Material icon otherwise (`activityTypeIcon`: the group's icon unless the type has
  its own, as rowing does). Type chips use the type's icon, group chips and Trends the group's; swims keep the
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
  the top bar of Me. It is a sign for "you", never a photo or an avatar from the account.

## 11. Translucent bars (experimental)

An experimental look of the bars, off by default (Settings → Appearance → "Translucent bars (experimental)", DataStore
`use_translucent_bars`, only a stored choice counts and it is kept, applied at once): a translucent, blurred tab bar
that floats above the content, and translucent top bars that content scrolls under. It changes nothing but the bars.
Mapping, values and contrast numbers: `translucent-bars.md`.

- **Navigation layer only.** The tab bar becomes a floating, milky capsule (inset 16 dp, 8 dp above the gesture bar) with
  a 1 dp edge in `outline` and a soft shadow all around it. The selected tab lies on an opaque concentric pill in
  `primary` with a filled icon and `onPrimary` content. It is always in view on the tabs. Top bars keep their M3E content
  on a full-width translucent band. Cards, sheets, charts, data and activity colours, sport art and the surf wave stay as
  in sections 2–10.
- **Content under chrome.** Screens use `SaltboardScreenContent` + `withTranslucentChrome()` so lists scroll under both bars and
  still end above them; screens pass `saltboardScaffoldInsets()` so snackbars float above the tab bar.
- **Material.** Blur 24 dp + saturation ×1.6 of the recorded content (`RenderEffect`), a milky `surface` tint at 84 %
  on the tab bar, flat (no sheen or bevel). Frosted fallback (94 % tint, no blur) in Battery Saver, with One UI
  "Reduce transparency and blur" or "High contrast text".
- **Selection motion.** The lens's leading edge (in the direction of travel) moves on `fastSpatialSpec`, the trailing
  edge on `defaultSpatialSpec` (no delay), so it stretches by at most +24 % of its width (≤ 24 dp) on a jump to the
  next tab and +16 % (≤ 16 dp) on a longer one (never below 90 %, no height change), and overshoots through a soft
  limit of `cap × tanh(excess / cap)`, the cap being the room between a tab's end and its label (5 dp) and
  4 dp past the first or last tab. Drag: 1:1 with a `VirtualKey` click per tab crossed; the release springs with the finger's velocity, at
  least 400 dp/s towards the tab, so the settle always shows a bounce. "Remove animations" snaps.
- **Shadow.** The floating capsule casts a soft drop shadow all around it, as M3's floating elements (floating
  toolbar, FAB: elevation level 3) pair a wide ambient and a tight key shadow: ambient blur 24 dp, 4 dp down, black at
  18 % (light) / 40 % (dark); key blur 4 dp, 1 dp down, black at 10 % / 24 %. Clearly visible over light content; over
  dark content it stays subtle and the capsule's tonal contrast separates it. The same in the frosted fallback.
  Drop shadows with fixed colours, not elevation: the platform scales an elevation shadow by the
  theme's shadow alphas (about 4 % ambient), which makes a soft one invisible. The standard bar is flush, tonal,
  without a shadow.
- **Per-destination sampling.** Translucent chrome samples only its own destination's content: a top bar its own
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
   (§2.3 "Smooth corners"); `MaterialShapes` only through `SaltboardExpressive.kt` wrappers. Interactive controls use the
   `shapes = …` overloads with `core/ui/components/ComponentShapes.kt`, so they morph on press or check.
3. **Typography:** numbers use the `*Emphasized` roles + `tnum` (`metricNumber()`); card and bar titles may use
   `title*Emphasized`, body text never does. Units stay two steps smaller and regular weight (§2.2).
4. **Colour and containment:** data (chart series) uses the fixed `SaltboardTheme.colors.series*` tokens, never
   dynamic `secondary`/`tertiary`, so dark mode looks as colourful as light mode. Hierarchy comes from tonal surfaces
   and corner size, not elevation. Cards take topic colours from `SaltboardTheme.topics` within the colour budget
   (§1, §2.1).
5. **Haptics:** one `VirtualKey` per user page change (also from a TalkBack two-finger swipe) and one `Reject` per
   gesture at an end (§8),
   through `core/ui/haptics` (`LocalHapticFeedback`, which follows the system setting; no `VIBRATE` permission).
   Never on plain scrolling.
6. **Edge-to-edge and predictive back:** never intercept system back. The NavHost handles screen-to-screen predictive
   back; `navigation/PredictiveBackFrame.kt` only observes the gesture to draw the card. `PredictiveBackHandler` only
   for in-screen overlays. Nothing interactive sits under the gesture bar.
7. **Experimental APIs:** only `core/ui/components/SaltboardExpressive.kt` opts into
   `ExperimentalMaterial3ExpressiveApi`.
8. **Compile safety:** use only the names in §12.1. Push an unverified API in its own commit, so a red build points at
   one change.
