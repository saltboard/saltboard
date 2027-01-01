# Translucent bars (experimental look)

The default look of the bars, marked experimental, with a switch to turn it off (Settings → Appearance → "Translucent bars
(experimental)"; ADR 0023). With the switch off the app has the standard Material 3 Expressive bars, which are complete and
tested too, and nothing below is active. For everything except the bars Material 3 Expressive is the reference design (`design.md`).
The switch is stored in DataStore (`AppPreferences.useTranslucentBars`, key `use_translucent_bars`): only a stored choice
counts, on or off, and nothing is written for a person who never chose. It applies at once and changes the bars and
nothing else: the bottom tab bar floats above the content, translucent and blurred, and the bars fixed to the top and the
bottom edge of a screen are translucent too, with content scrolling under them. Corners, sheets and colours are the same in both looks. In code the look is
`SaltboardLook.TranslucentBars` and its parts use the `Translucent` prefix (`core/ui/translucent/`); the bottom bar itself
is the floating tab bar (`FloatingTabBar`).

## 1. Principles

- **A separate navigation layer.** The tab bar, the top bars and the bottom bars lie above the content; content scrolls
  under them and shows through softly. **Never in the content layer**: cards, charts and data stay solid M3E surfaces.
- **The rule for a fixed bar.** A bar fixed to the top or bottom edge with content scrolling under it sits in the
  Scaffold's bar slot on the shared full-width band (`TranslucentTopBarContainer`, `TranslucentBottomBarContainer`),
  without an edge, a shadow or a divider; only the tab bar floats. Its screen uses `SaltboardScreenContent`, and the content
  ends above the bar. Solid: a bar that nothing scrolls under (the top bar of Share), the small buttons on the map, sheets, dialogs, menus and
  snackbars, and loading, error and empty states. `BarMaterialRulesTest` checks every `bottomBar`.
- **The rule for what sticks under the top bar.** The chips of an activity and of joined sessions and the header of a month
  are one bar with the top bar while they are stuck: one material, one blur, no seam, with their text and chips sharp on
  top. What stands between the two, the source line and the filters of Activities, joins them. While such a strip still
  scrolls with the page it has no background of its own. It gets there through `liftedOntoBar` (section 4), never
  through a second blur or a background under the bar.
- **Legibility first.** The material blurs the content behind it and lays a milky tint on top, so
  buttons stay legible whatever is behind them. The pill is told from the bar over every content.
- **Flat, Material 3 Expressive.** No bevels, specular highlights or refraction; only a thin, quiet edge and a soft shadow
  around the floating capsule. Selection, motion and type follow M3E.
- **Accessibility.** Less translucency when the system asks for it (Battery Saver, "Reduce transparency",
  "High contrast text", increased contrast): without blur the bars are opaque. "Remove animations" snaps the springs.
- **Always in view.** On the tabs the bar never shrinks or slides away, and every tab shows its whole label.
- **Concentric shapes.** A capsule's radius is half its height; a nested shape's radius is its parent's minus the
  padding between them, with a fallback radius when standing alone.

## 2. Mapping to Saltboard

| Element | Saltboard with translucent bars on | Code |
|---|---|---|
| Floating tab bar | Translucent capsule, 64 dp high at 100 % font and growing with the label, with round ends of 32 dp radius at every height, 16 dp from the sides like the cards (8 dp below 360 dp), 8 dp above the gesture bar (max 560 dp wide, centred on large screens), with a thin, quiet edge (row "Edge"). Every tab shows its whole label, all in one size (design.md §4.1). Replaces the M3E short bar / wide rail; hidden on detail screens. `FloatingTabBarLayout` works out its height, and the shell measures it and gives the tabs exactly that room and 8 dp (`TabBarShell`, design.md §4) | `navigation/FloatingTabBar.kt` (sizes in `FloatingTabBarDefaults.kt`, the lens motion in `FloatingTabBarLens.kt`, the labels in `TabLabels.kt`), `SaltboardApp.TranslucentBarsShell` over `TabBarShell.kt` |
| Selection lens | The selected tab lies on a **lens**, the only selection visual (no per-tab background): a flat, opaque pill in `primary` (in Calm the quiet one, design.md §2.1), one tab wide and 4 dp inside the bar (concentric), so its tone never depends on the content. It highlights the whole button, not only the icon; the selected icon is filled and icon and label are `onPrimary`, the label in the same style and size as the others. At least 3:1 against the bar and 4.5:1 for its label over every content (section 3). On a tab change it **springs** to the new tab (design.md §11): its two edges move on the motion scheme's springs, the leading edge (in the direction of travel) on `fastSpatialSpec` and the trailing edge on `defaultSpatialSpec`, so the pill stretches while travelling (at most +24 % of its resting width, capped at 24 dp, on a jump to the next tab, where the stretch shows most; +16 %, capped at 16 dp, on a longer jump, where the springs' lag always reaches the limit; never narrower than 90 %; no change in height), overshoots the target and settles. The overshoot goes through a soft limit, `cap × tanh(excess / cap)`: the cap is the room between a tab's end and its label (the label inset below, 5 dp), so it never reaches the neighbouring label, and 4 dp past the first or last tab, the bar's inner padding, so it never runs into the bar's rounded end. A new tap mid-flight continues from the current position and velocity. The tab switches to its selected look at once when the lens's centre crosses into a tab, so exactly one tab looks selected at any moment. A tap on another tab clicks (`VirtualKey`). A **horizontal drag** across the bar moves the same lens 1:1 with the finger, with one haptic click (`VirtualKey`, a step above a tick, as a page change) at each tab it crosses, selects the nearest tab on release with a light tick (`SegmentTick`) and springs there with the finger's velocity, at least 400 dp/s towards the tab, so the settle always shows a bounce (about 5 dp) even when the finger stopped. The haptics go through `SaltboardHaptic` and follow the system's touch-feedback setting. Positions are in start/end terms, mirrored in RTL both when drawn and when dragged. Labels are inset from the pill's ends by 5 dp, the depth of the round end where the letters stand. Reduced motion ("Remove animations"): the lens jumps | `SelectionLens` (`core/ui/translucent/SelectionLens.kt`), `FloatingTabBar` |
| Bars / toolbars | `SaltboardTopAppBar` and `SaltboardMainTopBar` keep their content (titles, morphing icon buttons) but have no container; they sit on a full-width translucent band without a dividing line | `TranslucentTopBarContainer` |
| What sticks under the top bar | The band of the top bar reaches down behind it. It grows in the first 8 dp that the page scrolls on, with the scrolling and not with time, so nothing jumps. The next month pushes the last one out at the top of the list, and the band goes from the height of the one to that of the other. The buttons of the parts of joined sessions have 8 dp above and below them in it, in both looks, taken from the gaps to the cards. Unselected chips there are filled with `surface`. The refresh bar and the pull indicator lie over it, sharp. With the switch off a strip has the colour of the page | `StuckStrips.kt`, `SessionPageScope.Sticky`, `ActivityList` with `StuckMonths.kt` |
| Bottom bars | The actions that stay in reach at the bottom of a screen: "Share" of an activity and of joined sessions, "Save image" and "Share…" of the Share screen. They sit on a full-width translucent band, like the top bars, 16 dp from its edges; the band runs on behind the gesture area and a display cutout, and the buttons stay clear of both. On a wide window the band keeps the full width and the buttons the width of the page (640 dp). A capsule around a full-width button would be a pill in a pill and look like a second tab bar. "Save image" has a label in `onSurfaceVariant` and an outline in `outline` there. TalkBack reads the bar after the page; snackbars stand above it. With the switch off the bar is `surfaceContainer` | `TranslucentBottomBarContainer`, `SessionPage`, `ShareExportBar` |
| Content under chrome | Screen content fills the window (`SaltboardScreenContent`); lists add the bar heights as content padding (`withTranslucentChrome()`), so cards scroll under the top bar and the bar at the bottom and the last card still ends above it. On the Share screen only the options do; the preview above them ends above the bar, keeps its size and is not recorded. An item with the keyboard's focus scrolls clear of both (`ClearOfBars`, design.md §8). Pull-to-refresh and the surf-wave bar start below the top bar | `core/ui/translucent/Translucent.kt` |
| Translucent material | One material for the top bars, the bottom bars and the floating tab bar, in both themes. The content under a bar is redrawn from the recorded content layers into the element's own backdrop `GraphicsLayer`, which carries a `RenderEffect` chain: blur 30 dp, saturation ×1.6 and a luminosity band that keeps 74 % of the content's brightness range (26–100 % of white in light, 0–74 % in dark), narrowed only as far as section 3 needs it. A milky `surface` tint of 65 % lies on top, so about 26 % of the content shows through: its colours show clearly and its text is a smudge. Flat: no highlight or refraction. The bars differ in their shape, and in the edge and shadow of the tab bar | `TranslucentBackground`, `TranslucentMaterial` |
| Edge | A line of 0.5 dp, rounded up to whole pixels and so never below 1 px, 65 % of the way from `outline` to `outlineVariant` (in Calm about `#9CA6A3` in light and `#586260` in dark). It is decoration: labels, icons and the pill say what the tabs are, so it does not reach 3:1. The same with blur and without. With "High contrast text" or increased contrast (Android 14, from "Medium" on) it is the 1 dp `outline` that cards get then, too (design.md §2.1), and the bar is opaque, so that this edge reaches 3:1 | `FloatingTabBarDefaults.EdgeWidth`, `TranslucentMaterial.edgeColor`, `SaltboardTheme.cardBorder` |
| Shadow | The floating capsule casts a soft drop shadow visible all around it (above and at the sides too), as M3's floating elements (floating toolbar, FAB: elevation level 3) pair two shadows: **ambient** blur 24 dp, offset 4 dp down, black at 18 % (light) / 40 % (dark), and **key** blur 4 dp, offset 1 dp down, black at 10 % / 24 %. Light theme: clearly visible over light content; dark theme: subtle, the capsule's tonal contrast does most of the separation. The same without blur; no bevel or sheen. Drop shadows with fixed colours (`Modifier.dropShadow`), not an elevation shadow: the platform scales an elevation shadow's colours by the theme's `ambientShadowAlpha` / `spotShadowAlpha` (about 4 % and 19 %) and casts it mostly below the element, so a soft one disappears over a light screen. The capsule is opaque to its shadow, through the backdrop copy with blur and through the tint without, so the shadow never shows under the labels | `FloatingTabBarDefaults.ambientShadow`, `keyShadow` |
| Reduced transparency | Opaque: plain `surface` without blur, in every bar, and the tab bar has the same lens, edge and shadow. Without blur even a faint trace of the content would be sharp and shade the titles and the names of the tabs. Used with Battery Saver, One UI "Reduce transparency and blur", "High contrast text" or increased contrast (Android 14, from "Medium" on); the bars listen to all of them while they are shown, and only then, so a switch in the quick settings takes effect at once, in both directions. **Not** gated on cross-window blur (`WindowManager.isCrossWindowBlurEnabled`): that is about blurring other windows behind ours, and some devices (One UI) report it off. The material is an in-app `RenderEffect`, which every hardware-rendered window draws and every supported Android version has (API 31 is the `minSdk`, ADR 0009) | `translucentQuality`, `rememberTranslucentQuality` |
| Corners | The bar, its shadow, edge and clip, the lens and the tabs' press ripple have round ends, as every fully rounded element (design.md §2.3), so the lens is concentric with the bar | `FloatingTabBarDefaults.BarShape`, `PillShape`, `FloatingTabBarShapeTest` |
| Content layer | Unchanged: cards stay solid M3E surfaces, charts, data colours, activity colours, sport art and the surf wave are untouched (nothing translucent in the content layer) | – |

Not done (by design or platform limits): refraction and specular highlights (a 3D bevel is at odds with M3E), adaptive light/dark flipping of small bars by the content's brightness (the tint follows the app
theme, which keeps the label colours fixed), a search tab or accessory in the tab bar,
and inset partial sheets.

**The map of an activity** scrolls under the translucent top bar like every other card. MapLibre draws into a `TextureView`
(`TrackMap`), which is drawn with the page and so is part of the recorded content; a `SurfaceView` would not be. The renders
show a stand-in in its place, so the real map under the bar is a check on a phone.

## 3. Legibility and accessibility

- **Vibrancy.** Unselected labels and icons on the floating tab bar use full-strength `onSurface` (never the
  muted `onSurfaceVariant`); the selected tab shows its filled icon and its label in `onPrimary` on the lens. Top bars
  keep the M3E content colours (`onSurface` titles, `onSurfaceVariant` subtitles and icons). An arrow that leads nowhere has M3's disabled
  look (38 % of the icon's colour), and the badge of the build's channel its own opaque colour. The outlined button of a
  bottom bar has the strength of a subtitle (`onSurfaceVariant`) and the full `outline`, which is at least 2:1 from the bar
  over every content; `outlineVariant` would vanish over some. So an unselected chip that sticks under the top bar has an
  opaque `surface` fill (`chipColorOnBar`), which shows its shape where its outline does not. The filled button is `primary`, as the pill is.
- **Worst case, not average.** The luminosity band bounds what the content can do (in light the darkest content becomes
  26 % grey, in dark the brightest becomes 74 % grey), then the tint is composited. The band is set by the quietest text
  on a bar, the subtitle (`onSurfaceVariant`): with 75 % of the range Calm's would fall to 4.47:1.
- **Labels, pill and edge.** Whatever the page has scrolled under the bar, light or dark, the labels are 4.5:1 and the
  pill is 3:1 against the bar around it. The pill is opaque, so only the bar changes with the content. The edge is
  decoration with a promise of its own: a line that is always there, at least 1.3:1 from the bar inside it or from
  the content outside it, and about 2.2:1 (light) and 2.9:1 (dark) from a plain page. The worst
  values over every grey and 4096 colours (`TranslucentMaterialTest`; `FloatingTabBarContrastRenderTest` reads the drawn
  pixels over a card's edge):

  | Palette | Titles, labels | Subtitles, quiet icons | Selected label on pill | Pill on bar | Edge |
  |---|---|---|---|---|---|
  | Calm light | 8.2:1 | 4.5:1 | 7.5:1 | 3.6:1 | 1.3:1 |
  | Calm dark | 6.4:1 | 4.8:1 | 8.3:1 | 4.0:1 | 1.9:1 |
  | Vivid light | 8.6:1 | 4.7:1 | 6.4:1 | 3.2:1 | 1.3:1 |
  | Vivid dark | 6.4:1 | 4.8:1 | 7.7:1 | 4.8:1 | 1.9:1 |
  | Dynamic, any hue, light (tones 98 / 10 / 30 / 50 / 40 / 100) | 8.6:1 | 4.6:1 | 6.1:1 | 3.0:1 | 1.3:1 |
  | Dynamic, any hue, dark (tones 6 / 90 / 80 / 60 / 80 / 20) | 6.4:1 | 4.8:1 | 7.1:1 | 4.7:1 | 1.8:1 |

  WCAG luminance depends only on the tone, and Calm's pill in the wallpaper's `secondary` has the tones of `primary`, so the
  dynamic rows hold for both color styles; the test runs both in twelve hues and in grey, and the M3 baseline (purple) scheme. The opaque bar
  passes the same checks, and there the strong edge is at least 4.2:1. Over blurred content it would fall to 2.2:1, so
  increased contrast makes the bars opaque, too.
- **Change the material.** How see-through and how blurred the bars are is decided only in `TranslucentMaterial`
  (`core/ui/translucent/TranslucentPolicy.kt`): `BLUR_RADIUS_DP`, `SATURATION`, `BAND` and `TINT`. `TranslucentBackground`
  draws with them and takes no parameter for them, so all bars always change together; none has a
  value of its own (`BarMaterialRulesTest`). `TranslucentMaterialTest` guards the contrast of the subtitle, the labels and
  the pill. The blur has no contrast limit, so look at it in a render. The values in section 2 and the table above change with the numbers.
- **Accessibility services.** The tab bar is a `selectableGroup` of `Role.Tab` items named by their visible labels, so
  TalkBack, Voice Access and Switch Access find all tabs at any scroll position; it is read after the screen's content.
  The top bars are the same components as in the standard look. The selection lens and the drag are decorative: tabs are
  selected by tapping (or by TalkBack's double tap). Targets are at least 48 dp. "Remove animations" makes the lens jump
  to the new tab.

## 4. How it is built

No library: `SaltboardScreenContent` records the screen into a `GraphicsLayer` (`rememberGraphicsLayer`, `record`,
`drawLayer`) and registers it in the shell's `TranslucentBackdrop`, tagged with its destination (`LocalTranslucentScope`: the
NavHost entry id, provided by `SaltboardDestinationFrame`). Each `TranslucentBackground` records the layers of **its own
destination** (a top or bottom bar: its screen; the tab bar, outside every destination: the entry on top of the back stack, which the
shell sets), shifted to its own position (in its own pixels, so a screen that the back gesture shrinks keeps its bars aligned), into **its own backdrop layer** and sets `GraphicsLayer.renderEffect` on that layer:
`RenderEffect.createChainEffect(colorFilter(saturation + luminosity), createBlurEffect(…, CLAMP))`. The effect
therefore applies to the captured copy of the content, never to the chrome drawn on top (the tint, the lens, labels
and icons stay sharp). The `RenderEffect` is rebuilt only when the theme or the density changes; the lens is drawn over
the material, so a slide never rebuilds it. With the standard bars nothing is recorded or blurred. Chrome never
sits inside a source (top and bottom bars are Scaffold siblings of the content, the tab bar is outside the NavHost). The NavHost keeps
the outgoing screen composed until its exit animation ends, and a recorded layer carries none of the transition's fade or
slide, so sampling every registered layer would show the previous screen under the new screen's bars for a moment (#117).
The NavHost
is `movableContentOf`, so switching the look keeps the back stack. `LocalSaltboardLook` (theme) gates everything; with M3E
the wrappers return the exact M3E defaults.

**What sticks under the top bar** is part of the content, and the blur would show it as a smudge behind itself. So only its
drawing moves. A strip with `Modifier.liftedOntoBar` stays in the page, with its touches, its keyboard focus and its place
for TalkBack. While it is stuck it records itself into a layer of its own and draws nothing in the page; the top bar
(`TopBarBand`) draws its material over the bar and the strip in one piece, and then the layers of the strips on top. The
band only draws below the bar: it takes no touches there and has no semantics.

- The screen says with `StuckUnderTopBar` what is stuck, as a `StuckZone`: how far the band reaches below the bar and how much
  of it is there. Page and band read the same zone while they draw, so a strip is in exactly one of the two in every frame,
  and scrolling composes nothing again.
- The blur takes in the place of the strip also before anything is stuck, and a strip that has just left the page fades out of the blurred
  copy as the band grows, so the bar does not change when the band starts.
- The zone and the strips belong to the `TranslucentSource` of their screen and so to its destination.
- A strip that is not stuck is in the recorded content like every card, so the tab bar and the bar under "Share" show it.

## 5. Device checklist

Today, Trends, Activities, an activity with a map, metric detail and Settings in light and dark, dynamic colour on and off: cards
visibly blur under the top bar and the tab bar, which look like one material: white milk (light) / smoky glass (dark, no
white haze); colours under both show clearly, text only as a smudge that leaves the title, the subtitle and the labels
easy to read; the tab bar's thin, quiet edge and soft shadow set it apart from light and dark cards; the selected tab has an opaque `primary`
pill, a filled icon and a light label, and at every scroll position the pill and the bar around it are
clearly different; every tab shows its whole label at every font size; tapping a tab springs one lens to it
(the leading edge first, a clear stretch, an overshoot that never covers the next label, in LTR and RTL,
for neighbouring and first-to-last jumps, and rapid taps continue smoothly) and only one tab ever looks selected; dragging along the bar moves the lens, clicks
at each tab, selects on release and springs there with the finger's speed, with a visible bounce; with "Remove animations" the lens jumps; the tab bar never moves while scrolling; detail
screens hide it; the last card and the snackbar sit above it; the map and the photos of an activity show softly through the band
under "Share", the chips of an activity (over the map, too) and the months of Activities are one bar with the top bar while they are stuck, without a seam, and a quick fling through many months stays smooth; a stuck chip shows its ripple and a tap beside it opens nothing; the options of the Share screen scroll smoothly under "Save image" and "Share…", and both buttons are easy to read; Battery Saver, switched from the quick settings (or One UI
"Reduce transparency and blur"), makes all bars opaque at once, and see-through again when it goes off, and so do "High contrast text" and increased contrast; TalkBack reads tabs as before; turning the switch off
restores the M3E bars without leaving Settings and changes no corner; after a navigation (Settings → App language, a tab change, opening a
detail screen and going back) the new screen's bars never show the previous screen's colours, not even for a frame.
