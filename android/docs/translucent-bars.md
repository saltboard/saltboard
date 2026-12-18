# Translucent bars (experimental look)

An experimental look, on by default (Settings → Appearance → "Translucent bars (experimental)"; ADR 0017). Material 3
Expressive stays the reference design underneath (`design.md`); with the switch off nothing below is active. The switch is
stored in DataStore (`AppPreferences.useTranslucentBars`, key `use_translucent_bars`; nothing stored means on, a stored off
is kept) and applies at once. It changes three things: the bottom tab bar
floats above the content, translucent and blurred, and shrinks to the selected tab while scrolling; the top bars are
translucent too, with content scrolling under them; card and sheet corners follow the display's corner radius. In code
the look is `SaltboardLook.TranslucentBars` and its parts use the `Translucent` prefix (`core/ui/translucent/`); the
bottom bar itself is the floating tab bar (`FloatingTabBar`).

## 1. Principles

- **A separate navigation layer.** The tab bar and the top bars float above the content; content scrolls under them
  and shows through softly. **Never in the content layer**: cards, charts and data stay solid M3E surfaces.
- **Legibility first.** The material blurs the content behind it and lays a milky tint on top; the tint rises where
  labels would otherwise lose contrast, so buttons stay legible whatever is behind them.
- **Flat, Material 3 Expressive.** No rims, bevels, specular highlights or refraction; only a soft shadow all
  around the floating capsule. Selection, motion and type follow M3E.
- **Accessibility.** Less translucency when the system asks for it (Battery Saver, "Reduce transparency",
  "High contrast text"): a frosted, near-opaque fallback. "Remove animations" snaps the springs.
- **Minimise on scroll.** The tab bar shrinks to the selected tab while reading on and expands when scrolling back.
- **Concentric shapes.** A capsule's radius is half its height; a nested shape's radius is its parent's minus the
  padding between them, with a fallback radius when standing alone.

## 2. Mapping to Saltboard

| Element | Saltboard with translucent bars on | Code |
|---|---|---|
| Floating tab bar | Translucent capsule 64 dp high, 20 dp from the sides (12 dp below 360 dp; there only the selected tab shows its label, design.md §4.1), 8 dp above the gesture bar (max 560 dp wide, centred on large screens). Replaces the M3E short bar / wide rail; hidden on detail screens | `navigation/FloatingTabBar.kt`, `SaltboardApp.TranslucentBarsShell` |
| Selection lens | The selected tab sits under a **tonal lens** in the M3 navigation-indicator style, the only selection visual (no per-tab background): a flat capsule one tab wide and 4 dp inside the bar (concentric), `secondaryContainer` at 90 % over the milky bar (a very light pill, barely darker than the bar in light); no rim or highlight. It highlights the whole button, not only the icon; the selected icon is filled and icon and label are `onSecondaryContainer`, the label in the emphasized style (`labelMediumEmphasized`). A soft cue (≥ 1.15:1 against the bar over calm content) and ≥ 4.5:1 for its label, in light and dark, default and dynamic colour (section 3). On a tab change it **springs** to the new tab (design.md §11): its two edges move on the motion scheme's springs, the leading edge (in the direction of travel) on `fastSpatialSpec` and the trailing edge on `defaultSpatialSpec`, so the pill stretches while travelling (at most +24 % of its resting width, capped at 24 dp, on a jump to the next tab, where the stretch shows most; +16 %, capped at 16 dp, on a longer jump, where the springs' lag always reaches the limit; never narrower than 90 %; no change in height), overshoots the target and settles. The overshoot goes through a soft limit, `cap × tanh(excess / cap)`: the cap is the room between a tab's end and its label (the label inset below, about 8.4 dp at 100 % font, at least 4 dp), so it never reaches the neighbouring label, and 4 dp past the first or last tab, the bar's inner padding, so it never runs into the bar's rounded end. A new tap mid-flight continues from the current position and velocity. The tab switches to its selected look at once when the lens's centre crosses into a tab, so exactly one tab looks selected at any moment. A **horizontal drag** across the bar moves the same lens 1:1 with the finger, with one haptic click (`VirtualKey`, a step above a tick, as a page change) at each tab it crosses, selects the nearest tab on release with a light tick (`SegmentTick`) and springs there with the finger's velocity, at least 400 dp/s towards the tab, so the settle always shows a bounce (about 5 dp) even when the finger stopped. The haptics go through `SaltboardHaptic` and follow the system's touch-feedback setting. Minimising and expanding move both edges with the tab widths on the bar's size motion (below), without stretch or overshoot. Positions are in start/end terms, mirrored in RTL both when drawn and when dragged. Only the label is inset from the pill's ends, by the depth of the capsule's curve at the label's edge farthest from the pill's centre line (`r − sqrt(r² − d²)`, or with "Smooth corners" the smooth outline's depth there for the tab's width; between 4 and 12 dp; about 8.4 dp at 100 % font), so the rounded ends do not cut it; at large fonts the curve would be the whole radius deep, so the inset stops at 12 dp and the label may sit slightly over the curve rather than shrink to "…" (only the press ripple is clipped to the pill's capsule, so the label's glyphs are never cut); a label shows only **whole** (#231): never ellipsized, cut or abbreviated, and never widening the pill. Whether a label fits is measured in the emphasized style (the wider one, so a label never comes or goes when its tab is selected) against the tab's width minus both insets. The selected tab shows its label when it fits; the other tabs show theirs only when there is room for all (design.md §4.1) and every label fits, so they are labelled all alike. A tab without its label shows its icon, named by the label for TalkBack and Switch Access (as the hidden labels of a narrow phone). On a 360 dp phone at 100 % font, for example, Polish "Aktywności", German "Aktivitäten", Spanish "Actividades", French "Aujourd’hui", Portuguese "Atividades" and Japanese "アクティビティ" do not fit, so there only the selected tab is labelled, and the Activities tab is its icon; at 200 % font on 360 dp most selected labels do not fit and the bar shows icons (`FloatingTabBarLabelsRenderTest` prints what each language shows). Reduced motion ("Remove animations"): the lens jumps | `SelectionLens` (`core/ui/translucent/SelectionLens.kt`), `FloatingTabBar` |
| Minimise on scroll | Reading on for 32 dp shrinks it to the selected tab's icon (52 dp capsule at the start); scrolling back 32 dp or tapping it expands it. Never minimises while TalkBack is on. **Size motion** (#233): the bar's height, the tabs' widths, the labels' height and both edges of the lens move on one critically damped spring (damping ratio 1, no overshoot) at the stiffness of the motion scheme's `defaultSpatialSpec`, so the capsule follows the scroll at the scheme's tempo without settling past its size; the lens keeps its bouncy springs for tab changes and drags. Each tab's icon and label are laid out at the tab's resting width throughout and the tab's animated width only clips them, so a label is revealed or covered whole, never laid out again narrower, so a long label never shows an ellipsis mid-way. "Remove animations" snaps the size | `TabBarMinimizer` (`core/ui/translucent/TranslucentPolicy.kt`) |
| Bars / toolbars | `SaltboardTopAppBar` and `SaltboardPeriodTopBar` keep their M3E content (titles, channel badge, morphing icon buttons) but have no container; they sit on a full-width translucent band with a hairline | `TranslucentTopBarContainer` |
| Content under chrome | Screen content fills the window (`SaltboardScreenContent`); lists add the bar heights as content padding (`withTranslucentChrome()`), so cards scroll under the top bar and the tab bar and the last card still ends above the bar. Pull-to-refresh and the surf-wave bar start below the top bar | `core/ui/translucent/Translucent.kt` |
| Translucent materials | The content under a bar is redrawn from the recorded content layers into the element's own backdrop `GraphicsLayer`, which carries a `RenderEffect` chain: blur, saturation and a luminosity band. **Top bars** ("regular" material, they carry titles): blur 24 dp, saturation ×1.6, band 50–100 % of white (light) / 0–45 % (dark), a 55 % / 60 % `surface` tint and a 22 % / 5 % top sheen. **Floating tab bar** (translucent "milky" material): blur 24 dp, saturation ×1.6, the content's full range (no luminosity band) under a milky `surface` tint of 55 % (light) / 65 % (dark), so colours and shapes behind the bar show softly and text is only a faint smudge. Flat: no rim, top highlight, sheen or refraction | `TranslucentBackground`, `TranslucentMaterial` |
| Shadow | The floating capsule casts a soft drop shadow visible all around it (above and at the sides too), as M3's floating elements (floating toolbar, FAB: elevation level 3) pair two shadows: **ambient** blur 24 dp, offset 4 dp down, black at 18 % (light) / 40 % (dark), and **key** blur 4 dp, offset 1 dp down, black at 10 % / 24 %. Light theme: clearly visible over light content; dark theme: subtle, the capsule's tonal contrast does most of the separation. The same in the frosted fallback and when minimised; no rim, bevel or sheen. Drop shadows with fixed colours (`Modifier.dropShadow`), not an elevation shadow: the platform scales an elevation shadow's colours by the theme's `ambientShadowAlpha` / `spotShadowAlpha` (about 4 % and 19 %) and casts it mostly below the element, so a soft one disappears over a light screen. With blur the capsule's backdrop copy is opaque, so the shadow never shows through it or under the labels; under the 94 % frosted fallback it darkens the capsule by under 2 %, which only raises the labels' contrast | `FloatingTabBarDefaults.ambientShadow`, `keyShadow` |
| Adaptive tint | A safety net for the labels: every 0.4 s while the app is resumed the bar records the content under it into a 64 × 10 px layer, puts it through the same colour matrix, averages 3 × 3 and finds the hardest colour (darkest under the light material, brightest under the dark material). The tint would rise just enough for 5:1 (a margin above 4.5:1), at most 90 %, animated with `slowEffectsSpec`. It stays at 55 % / 65 % over calm content and rises only over near-black (light) / near-white (dark) content under the labels, to ≈ 56 % / ≈ 68 %. Before the first sample it assumes black / white content | `TranslucentMaterial.floatingTint`, `sampleBackdrop` |
| Reduced transparency | Frosted fallback: `surface` at 94 %, no blur, the same lens. Used with Battery Saver, One UI "Reduce transparency and blur", or "High contrast text". **Not** gated on cross-window blur (`WindowManager.isCrossWindowBlurEnabled`): that is about blurring other windows behind ours, and some devices (One UI) report it off. The material is an in-app `RenderEffect`, which every hardware-rendered window draws | `translucentQuality`, `rememberTranslucentQuality` |
| Sheets | Filter sheets: larger top radius (the display's corner radius) and a frosted 94 % container over the scrim. A sheet is its own window, so it cannot sample app content | `saltboardSheetShape`, `saltboardSheetContainerColor` |
| Concentric corners | Shapes follow the display corner radius (`RoundedCorner`, fallback 40 dp): cards = display − 16 dp gutter (20–32 dp), inner tiles = card − 16 dp padding (≥ 12 dp), hero/sheets = card + 8 dp; small controls keep the M3E steps. These are radii; with "Smooth corners" on (design.md §2.3) the same radii are drawn smooth, the capsule and the lens included | `translucentBarsShapes` (`core/ui/theme/SaltboardLook.kt`), `SaltboardCorners` |
| Content layer | Unchanged: cards stay solid M3E surfaces, charts, data colours, activity colours, sport art and the surf wave are untouched (nothing translucent in the content layer) | – |

Not done (by design or platform limits): refraction, rims and specular highlights (a 3D bevel is at odds with M3E), adaptive light/dark flipping of small bars by the content's brightness (the tint follows the app
theme and only its strength adapts, which keeps the label colours fixed), a search tab or accessory in the tab bar,
translucent chrome over the activity map (MapLibre renders into a `SurfaceView` that cannot be sampled; the detail screen keeps
its M3E header), and inset partial sheets.

## 3. Legibility and accessibility

- **Vibrancy.** Unselected labels and icons on the floating tab bar use full-strength `onSurface` (never the
  muted `onSurfaceVariant`); the selected tab shows its filled icon and an emphasized label in `onSecondaryContainer`
  on the tonal lens. Top bars keep
  the M3E content colours (`onSurface` titles, `onSurfaceVariant` subtitles and icons) on their calmer tint.
- **Worst case, not average.** Top bars: the luminosity band bounds what the content can do (under the light material
  the darkest content becomes 50 % grey, under the dark material the brightest becomes 45 % grey), then the fixed tint
  (and in dark the 5 % sheen, which lifts a dark background) is composited. Over pure black / pure white content
  (WCAG 2.x, app colours):

  | Element | Light | Dark |
  |---|---|---|
  | Top bar (tint 55 % / 60 %), subtitle `onSurfaceVariant` | ≈ #C1C2C2, 5.2:1 | ≈ #404343, 5.9:1 |
  | Top bar title `onSurface` | 9.6:1 | 7.8:1 |

  The tab bar's tint is 55 % / 65 % `surface`; `TranslucentMaterial.floatingTint` raises it only where the labels would
  fall below 5:1 (pure black content in light: ≈ 56 %; pure white in dark: ≈ 68 %). Even at the floor the worst
  case stays above 4.5:1.
- **Selection: a soft cue, not 3:1.** WCAG 1.4.11 asks 3:1 for the visual information needed to identify a
  state. As in the M3 navigation bar (whose `secondaryContainer` indicator is ≈ 1.1–1.2:1 against its bar), the
  selected state is not carried by the pill's colour alone: the icon switches from outlined to filled, the label
  becomes emphasized (bolder), and TalkBack announces the tab as selected. The pill only has to be visible over
  calm content (≥ 1.15:1); over mid-grey content it may fade, and the icon and label still mark the tab. A stronger pill
  (`primary` at 3:1, or a deepened pill at 1.4–1.7:1) reads too heavy for a navigation layer. Contrasts (`TranslucentMaterialTest`: labels over content from black to white with the adaptive tint; lens
  over the app background and white cards; frosted fallback over black and white):

  | Palette | Labels on bar (worst) | Selected label on lens (worst) | Lens vs bar, calm | Frosted labels (worst) |
  |---|---|---|---|---|
  | App light | 5.0:1 | 12.1:1 | 1.21–1.23:1 | 13.2:1 |
  | App dark | 5.0:1 | 7.0:1 | 1.8:1 | 7.8:1 |
  | Dynamic, any hue, light (tones 98 / 10 / 90 / 10) | 5.1:1 | 12.2:1 (6.6:1 with a T30 `onSecondaryContainer`) | 1.21:1 | 13.3:1 (7.2:1) |
  | Dynamic, any hue, dark (tones 6 / 90 / 30 / 90) | 5.0:1 | 7.0:1 | 1.8:1 | 7.6:1 |

  WCAG luminance depends only on the tone, so the bare dynamic-colour tones stand for every wallpaper; the test
  also runs the M3 baseline (purple) scheme. Change `TranslucentMaterial` and the test together.
- TalkBack is unchanged: the tab bar is a `selectableGroup` of `Role.Tab` items with their labels, the top bars are
  the same components, and the bar never minimises while touch exploration is on (a minimised tab still has its
  label as content description). The selection lens and the drag are decorative: tabs are still selected by
  tapping (or by TalkBack's double tap) exactly as before. Touch targets stay ≥ 48 dp. "Remove animations" snaps
  the springs and makes the lens jump to the new tab.

## 4. How it is built

No library: `SaltboardScreenContent` records the screen into a `GraphicsLayer` (`rememberGraphicsLayer`, `record`,
`drawLayer`) and registers it in the shell's `TranslucentBackdrop`, tagged with its destination (`LocalTranslucentScope`: the
NavHost entry id, provided by `SaltboardDestinationFrame`). Each `TranslucentBackground` records the layers of **its own
destination** (a top bar: its screen; the tab bar, outside every destination: the entry on top of the back stack, which the
shell sets), shifted to its own position, into **its own backdrop layer** and sets `GraphicsLayer.renderEffect` on that layer:
`RenderEffect.createChainEffect(colorFilter(saturation + luminosity), createBlurEffect(…, CLAMP))`. The effect
therefore applies to the captured copy of the content, never to the chrome drawn on top (the tint, the lens, labels
and icons stay sharp). The `RenderEffect` is rebuilt only when the element's size changes (while minimising; read in
the draw phase, so no recomposition per frame); the lens is drawn over the material, so a slide never rebuilds it. The adaptive tint's sample is a
second small `GraphicsLayer` read back with `toImageBitmap()` (a hardware bitmap is copied before reading). Chrome never
sits inside a source (top bars are Scaffold siblings of the content, the tab bar is outside the NavHost). The NavHost keeps
the outgoing screen composed until its exit animation ends, and a recorded layer carries none of the transition's fade or
slide, so sampling every registered layer would show the previous screen under the new screen's bars for a moment (#117);
the adaptive tint's sampling loop restarts on a new destination for the same reason. The NavHost
is `movableContentOf`, so switching the look keeps the back stack. `LocalSaltboardLook` (theme) gates everything; with M3E
the wrappers return the exact M3E defaults.

## 5. Device checklist

Today, Week, Month, Activities, metric detail and Settings in light and dark, dynamic colour on and off: cards
visibly blur under the top bar and the tab bar (text under the tab bar must not be readable, colours still show);
the tab bar reads as clearly translucent white milk (light) / smoky glass (dark, no white haze): content visibly
shows through, but text under it is only a blurred smudge, never legible; the bar is flat (no rim, highlight or bevel) with a soft
shadow visible all around it (clearly over light content in light, subtle in dark), also when minimised and in the frosted look; the selected tab has a very light `secondaryContainer` pill over the whole button (barely darker
than the bar in light), a filled icon and a bold label, and the labels stay readable over the darkest and brightest cards; tapping a tab springs one lens to it
(the leading edge first, a clear stretch, an overshoot that never covers the next label, in LTR and RTL,
for neighbouring and first-to-last jumps, and rapid taps continue smoothly) and only one tab ever looks selected; dragging along the bar moves the lens, clicks
at each tab, selects on release and springs there with the finger's speed, with a visible bounce; with "Remove animations" the lens jumps; the tab bar minimises on reading on and expands on scrolling back or tapping, without bouncing past its size, and no label shows an ellipsis while it does or at rest (a label that does not fit leaves its tab the icon); detail
screens hide it; the last card and the snackbar sit above it; Battery Saver (or One UI "Reduce transparency and
blur") switches to the frosted look on return to the app; TalkBack reads tabs as before; turning the switch off
restores the M3E bar without leaving Settings; after a navigation (Settings → App language, a tab change, opening a
detail screen and going back) the new screen's bars never show the previous screen's colours, not even for a frame.
