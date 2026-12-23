# Illustrations: background art, card art, Login and local scenes

The surf tone that Saltboard adds on top of Material 3 Expressive: background scenes, card decorations, the
illustrated header card, the Login scene and the local sport scenes. Android tokens and component names:
`android/docs/design.md` §10. The scenes come from the generators in `design/`, with fixed placements, sizes and contrast
targets.

## 1. Principles

1. **Art lives inside shapes.** Art is contained: inside a card, clipped to its shape, or filling space that already
   exists (Login, empty states, the list end, the Settings footer). It never adds height to a screen (one exception:
   the header card, §6.3) and never floats as a faint watermark on `surface`, where it reads as a rendering glitch.
2. **Always background.** Art never carries information and never sits under a control, a chart or a number. Text sits
   on art only under the contrast rules of §3.
3. **Colour is not art.** The coloured cards and badges of the topics (`android/docs/design.md` §2.1) carry
   meaning, stay on with Illustrations off, and follow the colour budget, not the limits for tonal art below.
4. **Two modes for background scenes:**
   - **Full**: the fixed surf palette (dawn/dusk sky, sun, aqua → deep-blue sea, sand, palm, amber/coral boards), used
     only where text does not overlap it (a text-safe zone, or text placed below it).
   - **Tonal**: shapes in `colorScheme.primary` blended into `surface`; follows dynamic colour and may sit behind text.
5. **One motif vocabulary:** an island with a palm, two boards in the sand (the app icon's amber and coral boards), the
   sun on the horizon, layered waves. Sport scenes add one-colour figures (`design/sport-art/README.md`, Figure rules).
6. **Static.** Nothing loops; the loader is the only sanctioned loop (`android/docs/design.md` §10). Login has one
   entrance motion (§5.4), cards one roll-in (§6.1).
7. **One art element per screen**; data-dense screens (Week, Month, metric detail, charts, errors) stay clean. Today
   is the one exception: the hero card's wave and the Sleep card's night sky (§6.4), two quiet tonal bands of one
   family.

## 2. Placements

| Place | Art | Where exactly |
|---|---|---|
| Login | full scene | the top ~52 % of the screen, full-bleed under the status bar; the form sits on a sheet below (§5) |
| Today hero card | card wave (§6.1) | along the bottom edge of the hero card |
| Today Sleep card | night sky (§6.4) | moon and stars in the top end corner, a night swell in the bottom padding |
| Activity with GPS, water sport | card wave or sport band (§6.1, §6.2) | bottom of the stats card; the map is the header |
| Activity without GPS, water sport | illustrated header card (§6.3) | replaces the plain title block; stats card plain |
| Activity, snow sport | snow ridge (§8.1) | bottom of the stats card |
| Activity rows, water sport | row wave (`android/docs/design.md` §10) | inside the row's bottom padding |
| Empty states (no data, filtered list, first sync) | full "postcard", 300 × 160 dp, `extraLarge` corners | centred above the title, instead of the 96 dp icon |
| Settings footer | tonal | under the last item and "Made for wakesurf days", 130 dp, to the bottom edge |
| Activities, end of list | tonal | under "That's every activity since …", 170 dp; on a short list it grows to the bottom of the viewport |
| Share image | sport scene backdrop (§7) | `ux-activity-extras.md` §3.2 |
| Week, Month, Day, metric detail, sheets, dialogs, errors, offline, rate limit | none | data first; errors stay plain |

## 3. Legibility and contrast

Measured with the WCAG formula on the actual pixels behind the text (WCAG failure F83).

1. **Text over art** must reach ≥ 4.5:1 (3:1 for large text) against every pixel behind it: use a targeted scrim or
   keep the art out of the text area. Decorative art needs no contrast of its own (WCAG 1.4.11 exempts decoration)
   and is cleared from semantics (`Modifier.clearAndSetSemantics {}`).
2. **Tonal art:** no pixel above alpha 0.16 of `primary`, drawn as opaque blends so overlaps never add up. The art stays
   ≤ 1.3:1 against `surface` in light and ≤ 1.4:1 in dark; with dynamic colour the alpha is scaled down at runtime
   (`tonalAlphaScale`) when a wallpaper scheme would pass that. Text on top then keeps ≥ 7:1 (`onSurfaceVariant`).
3. **Full art:** text only in a declared **text-safe zone** (flat sky, no sun, palm or boards), ≥ 7:1 against every
   sky stop.
4. Status-bar icons follow the art behind them: dark icons on the dawn sky, light icons on the dusk sky.
5. Light and dark have their own paints (`design/sport-art/art.py` `PAL`); dark is a dusk sky with stars and a calmer
   sun, never inverted light paints.

## 4. Settings

- **"Illustrations"** (Settings → Appearance; code and preference name "Surf art", `LocalSurfArt`), subtitle "Sport
  scenes, card art and playful comparisons", on by default. Off removes every placement of §2 and the comparison rows
  of `ux-activity-extras.md` §1.3 (the numbers stay); the loader and the glyph accents stay, because they are part of
  the layout.
- **"Surf mode"**, right under it and shown only while Illustrations is on; off by default (DataStore `surf_mode`).
  Hint: "Always tropical surf scenes in shared images and activity art. Off: the scene matches where the activity
  started, worked out on this phone."
- **Surf mode shortcut on the Share screen:** a full-row M3E switch with the surfer icon (outlined off, filled on)
  under the style chips, shown only when a sport scene is drawn and the automatic setting would change it
  (`showSurfModeSwitch`), and kept visible while Surf mode is on so it can be turned off. Off: "The scene matches
  where you were: snow. Turn on for the tropical surf scene, now and for later shares." On: "Tropical surf scene,
  wherever you were. Also used for later shares." Toggling updates the preview at once and writes the same
  preference. TalkBack reads the row as one switch (title, hint, state).

## 5. Login

### 5.1 Layout (compact phone)

```text
┌──────────────────────────┐  status bar: dark icons (light) / light icons (dark)
│ [icon 72dp]              │  ┐
│ Saltboard                │  │ text-safe zone: flat sky, top-left
│ Your Garmin data,        │  │
│ beautifully.             │  ┘
│            🌴           │  island + palm (130 dp) bottom-right,
│     ( sun )    🏄🏄      │  below the tagline; sun low, centre-left
│ ~~~~~~~~~~~~~~~~~~~~~~~~ │  layered waves
╭──────────────────────────╮  sheet: surface, 32 dp top corners
│ Sign in with your Garmin │  titleMedium
│ Personal API key         │
│ [Personal API key  📋 👁]│  OutlinedTextField
│ [       Sign in        ] │  Button, shapes() morph
│ [ ↗  Create a key      ] │  OutlinedButton
│ The key stays on this    │  labelMedium, onSurfaceVariant
│ phone… · Unofficial app… │
│ Built with AI. AI can…   │
└──────────────────────────┘
```

- **Scene:** full mode, from y = 0 (edge-to-edge) to the top of the sheet + 32 dp, so the sheet's corners show sea.
  Horizon at 79 % of the scene height; the sun (radius 12 % of the width) centred at x = 36 % on the horizon with a
  glint; the island at x = 80 % with a 130 dp palm and two boards. **The palm's top stays ≥ 24 dp below the tagline
  baseline**: on short screens the palm shrinks (`fitPalm`), it never moves up.
- **Text-safe zone:** the leading 60 % of the width, from the status bar to the tagline baseline + 24 dp: the app icon
  (72 dp), the wordmark "Saltboard" (`displayMediumEmphasized`, a `heading()`) and the tagline (`bodyLarge`, 500).
  Fixed scene ink, not `onSurface`: `#0B3550` light (≥ 8.6:1 on every sky stop), `#F2F7F8` dark (≥ 10.9:1); tagline
  `#2E4A5C` / `#C9D9E2` (≥ 6.3:1 / ≥ 8.2:1).
- **Sheet:** `surface`, `extraLargeIncreased` (32 dp) top corners, from about 52 % of the height: the title "Sign in
  with your Garmin Personal API key", the key field (paste, show/hide, shake + `Reject` haptic on error), "Sign in"
  (loading indicator in the button), "Create a key" and the notes, including "Unofficial app · not affiliated with
  Garmin." and, last, "Built with AI. AI can make mistakes." (#157; the README's "Built with AI" section says
  more).
- **Dark:** dusk sky (`#06121F` → `#0B2A44` → `#3A3352`) with stars, a coral-red sun and deep-blue waves.

### 5.2 Keyboard open

When the IME is visible the scene collapses to a 250 dp header: a 48 dp icon and the wordmark in `headlineMedium`, no
tagline, a 76 dp palm at the trailing edge. The sheet moves up with the IME so the field and "Sign in" stay visible;
height on `defaultSpatialSpec()`, tagline fade on `defaultEffectsSpec()`.

### 5.3 Other sizes

- **Landscape or width ≥ 600 dp:** two panes, the scene full-height in the leading pane, the form in the trailing pane
  (at most 480 dp wide, vertically centred).
- **Font scale up to 200 %:** the wordmark auto-sizes down to `headlineLarge`, the tagline wraps, the palm shrinks by
  the 24 dp rule, the sheet scrolls.

### 5.4 Motion and accessibility

- One entrance: the sun rises 16 dp (`slowSpatialSpec`), the wave layers settle from +8 dp with a 40 ms stagger, the
  sheet slides up 24 dp and fades in. Nothing loops; "Remove animations" snaps.
- The scene is decorative. Focus order: wordmark, tagline, sheet title, field, Sign in, Create a key, notes. Touch
  targets ≥ 48 dp. The window is `FLAG_SECURE` while Login is shown, and the clipboard is cleared after signing in
  when it still holds the key.

### 5.5 Sources

`design/surf-scene/surf_scene.py` writes the fixed-shape island motif and the palette (`SurfSceneData.kt`); sky, sun,
waves, foam and glint stay parametric in `SurfSceneLayout.kt` (unit-tested), so they stretch with any width.
`SurfScene(variant)` (`core/ui/art/SurfScene.kt`) draws every background scene with `drawWithCache`, no bitmaps.

## 6. Card art

Cards get their decoration through a strategy (`core/ui/art/CardDecoration.kt`): `sealed interface CardDecoration`
with `Wave(size)`, `SportBand(kind)`, `SnowRidge`, `NightSky` and `None`. Each variant owns its bottom inset, so the card padding
and the skeleton's follow it. `CardDecorationStrategy.forActivityStats(motif, surfArt, showsHeaderCard)` picks the
stats card's decoration; the Today hero passes `Wave(Hero)` directly (there the wave is the app's mark, not a sport).
A new variant is one implementation plus one branch in `Modifier.cardDecoration` (`CardWave.kt`).

| Activity | Stats card |
|---|---|
| Wakesurf, wakeboard, kitesurf, surf (with GPS) | `SportBand(kind)` (§6.2) |
| Windsurf, wingfoil, foil, SUP, waterski (with GPS) | `Wave(Stats)` |
| Water sport without GPS | `None`: the header card (§6.3) is the screen's art |
| Snow sport | `SnowRidge` (§8.1) |
| Every other sport, or Illustrations off | `None` |

### 6.1 Card wave

- **Size:** a band 7.5 % of the card width on the hero (24–32 dp) and 6 % on the stats card (20–26 dp); layers are
  fractions of the band height and card width, so the composition is the same on every width.
- **Shape:** three swells, back to front, each `cos θ + 0.3 · cos 2θ` (sharper crests, flatter troughs): baseline
  36 / 56 / 76 % of the band, amplitude 24 / 20 / 15 %, wavelength 70 / 52 / 38 % of the card width, clipped to the
  card's shape; a 1.5 dp foam line along the front crest.
- **Paint:** back `tertiaryContainer`, middle and front `primaryContainer`, each **toned** to a contrast target against
  the card by scaling its linear RGB (hue and saturation kept): light 1.15 / 1.38 / 1.70:1 (darker than the card).
  **Dark is night water**, not a scaled-down light wave: layers lighter than the card, deep blue at the back to teal at
  the front, 1.20 / 1.45 / 1.80:1, the front held to 1.4–2.2:1 in every tested dark scheme; the foam is the front tone
  mixed with `primary`, toned to 2.2:1 (light: front tone with 55 % white). `onSurfaceVariant` stays ≥ 4.5:1 on every
  layer.
- **Never under text:** the inset is `band × (1 − highest crest) + 6 dp − content bottom padding`; the skeleton applies
  the same inset without drawing (`cardDecorationInset`), so loading → loaded does not jump.
- **Motion:** one roll-in the first time a card appears (each layer rises and slides into place on
  `motionScheme.slowSpatialSpec()`); the played flag is saved; none with "Remove animations".

### 6.2 Sport bands

Four water sports get a picture at the bottom of the stats card instead of the plain wave
(`CardDecorationStrategy.sportBandFor`):

| Kind | Picture |
|---|---|
| `Wakesurf` | a long, low wake boat (about 3.5 rider heights, raked bow, low tower arch, swim platform); its wake a long wave behind the stern, the surfer riding its face ropeless, board flat, relaxed upright stance |
| `Wakeboard` | the same boat, tow rope, the rider in the air over the wake holding the handle at the hips |
| `Kite` | a crescent kite high on long lines, the rider slightly in the air, bar at the hips |
| `Surf` | a surfer on the face of a wave whose lip curls over |

- The band is 13 % of the card width (46–60 dp); the card wave's three layers fill its bottom 46 % and a generated
  scene (`CardBandData.kt`, viewport `width × 100`) stands on them. The group (boat, rope, rider, kite, wake crest) is
  centred on the card and kept 12 dp inside it.
- **Never under text:** the content ends 6 dp above the scene's highest point (`cardBandInsetDp`), at every width and
  font scale (unit-tested).
- **Colour roles, not colours** (`cardBandColors`): water in the wave's tones and foam; the figure, board, boat and
  lines in a calm ink (the front wave colour with 35 % grey, toned to 3.1:1 against the front layer, so ≥ 3:1 against
  every wave tone and the card); the kite canopy in a `tertiary` accent (≥ 3.4:1, only above the water).
- Rides in with the front layer; decorative, no semantics. The share scenes of these sports show the same riders.
- Sources and previews: `design/card-bands/README.md`.

### 6.3 Illustrated header card (water sport without GPS)

- **When:** `SportMotif.isWater`, no track, Illustrations on. Other sports without GPS keep the plain title block.
- **Layout:** a card with `extraLarge` (28 dp) corners in the 16 dp gutters. The top 136 dp is the sport scene
  (`SportArt`, scaled to the height and centred with an optional per-scene x nudge; the top 40 viewport units of empty
  sky cut, except for the kite, sail and wing). Below it the scene's front wave colour continues as a flat fill, with
  a sea-ink scrim (0 → 50 % at 45 % → 72 % at the bottom edge) under the title (`#FFFFFF`, 24 sp, 500), date · place
  and the attribution (`#DCE8EE`).
- **Contrast:** the ink is ≥ 7:1 on scrim-over-sea for every water scene, water palette and theme (unit-tested).
- The card is one TalkBack node (title, date, attribution); the scene is cleared from semantics. It grows with the font
  scale (the scene keeps 136 dp) and text never moves into the scene. Sessions and notes stay below the card.
- It is the accepted exception to "art never adds height": its header is still shorter than the 40 % map header.

### 6.4 Night sky (Today Sleep card)

The Sleep card carries the night, in the wave's family: flat tonal shapes, no figure, nothing that reads as data.

- **Motif:** a crescent moon with three small four-point stars in the card's top end corner, and a calm night swell
  along the bottom edge. Of the candidates (a moon with stars, a moonlit swell, a moon reflected on low waves, a bed)
  it is the quietest that still ties into the surf art: the swell repeats the list-row wave, and the moon sits where
  the card has free space. A reflection would put art under the stage legend, and a bed reads as an icon.
- **Where:** the moon (26 dp) and the stars between the header's text and its chevron at 100 % font, above the hero
  row (duration and score), so they never sit behind the numbers or the stage bar; at a large font the header text
  may pass over the moon, which the tonal limits allow. The swell (10–12 dp, the row wave's two layers) stays inside
  the card's 16 dp bottom padding. In right to left the moon and stars sit at the end, now the left; the motif has no
  direction of its own.
- **Paint:** `primary` blended into the card (`surfaceContainerLow`) as opaque colours: moon and stars 0.12, swell
  0.06 (back) and 0.10 (front), within the 0.16 cap and scaled down by `tonalAlphaScale` with dynamic colour; ≤ 1.3:1
  against the card in light and ≤ 1.4:1 in dark; `onSurfaceVariant` ≥ 7:1 over every shape.
- **Size and motion:** no inset, so the card keeps its size with Illustrations on or off; static.
- **Accessibility:** decorative, no semantics; TalkBack reads only the card's content.
- **Off:** Illustrations off (§4) leaves a plain card.
- **Source:** original geometry, drawn in code (`CardNightSky.kt`); no third-party data.

## 7. Local scenes

The sport scenes (share image backdrop and header card) follow where the activity started, with the tropical scene as
the fallback; Surf mode (§4) keeps the tropical scenes. Today, list rows, the card wave and the background scenes are
not affected. Illustrations off still means no sport scenes at all.

### 7.1 Settings

Each land sport keeps its own foreground; the setting swaps sky, backdrop, ground and the side props.

| Setting | Look | Props instead of palms |
|---|---|---|
| **Tropical** (default) | warm sea, sand, sunset | palms |
| **Coast** | pale sky, soft sun, cool sea, pale dunes, a lighthouse on a headland | dune grass |
| **Countryside** | green rolling hills, small trees, no sea (also covers towns and parks) | round deciduous trees |
| **Winter** | snow ground with blue shade, snowy hills with small pines, pale pink-blue sky | snowy spruces; snow banks along roads |
| **Mountains** | grey rocky peaks with snow caps above an alpine meadow | spruces |
| **Desert** | warm sky, a bigger sun, dunes with shaded lee sides, red mesas | rocks |

Water sports and open-water swimming keep their geometry; only the water paints change: **cool** water on a coast, in
the countryside and in the mountains, **cold** water in winter (steel-blue sea, snow on the beach), tropical water in
the tropical and desert settings. The pool swim and the hall sports look the same everywhere. Previews:
`design/sport-art/previews/local-scenes-{land,water}-{light,dark}.png`.

### 7.2 Classifier

Pure logic, unit-tested (`SceneClassifier`). Inputs: the start point (summary `startLatitude`/`startLongitude`, else
the first valid track point), the local start date, the lowest believable elevation and the sport. First match wins:

1. **No position** (missing, NaN or 0,0) → **Tropical**.
2. **Winter** in snow season (month mirrored for the southern hemisphere). Dec–Feb: poleward of 55°, or inland
   (≥ 40 km from water) poleward of 44°, or at or above the snow line. Nov and Mar: poleward of 60°, or 500 m above the
   snow line. The snow line is 0 m from 55°, rises 75 m per degree to 1500 m at 35°, then 150 m per degree towards the
   equator. No date → no winter. Snow sports are always Winter (§8.1).
3. **Mountains** at 1500 m or higher, or a hike whose lowest point is at 1000 m or higher.
4. **Tropical** on a coast (within 40 km of water) nearer the equator than 30°.
5. **Desert** inland in a desert or arid interior.
6. **Coast** on any other coast.
7. **Countryside** everywhere else.

Examples (unit tests): Dubai in December → Tropical; Oslo in January → Winter; Lisbon in July → Coast; Chamonix at
2500 m in August → Mountains; Queenstown in July → Winter; Riyadh → Desert; no GPS → Tropical. It is coarse on purpose:
the art should feel right, not be a climate map; Surf mode brings the surf scene back with one tap.

### 7.3 Offline region table

"Near water" and "desert" come from a table built into the app, never from the network:

- **Source:** Natural Earth 1:50m land, lakes and geography regions (the `Desert` class, without Punjab and the
  Caatinga), public domain, plus four coarse arid boxes (Arabian interior, Dasht-e Kavir, Australian outback, Mojave
  and Great Basin).
- **Grid:** 0.25° (about 28 km), 1440 × 720 cells, four classes: water, inland, coast (land within 40 km of water),
  desert (inland only). Run-length encoded in `SceneRegionData.kt` (35 KB), decoded once (about 128 KB in memory) and
  looked up by binary search.
- **Generator:** `tools/generate_scene_regions.py` from the Natural Earth GeoJSON files; listed in `NOTICE` and on the
  Open-source licences screen.

### 7.4 Contrast and privacy

- Share image: the frosted text panel and attribution pill keep their ink ≥ 4.5:1 over every setting's ground colours;
  the header card keeps ≥ 7:1 on the scrim over every water palette (unit-tested).
- The coordinates come from activity data already cached on the phone: no location permission, no reverse geocoding,
  no network. The image says only "somewhere wintry", not where; the share privacy rules of `ux-activity-extras.md`
  §3.3 apply. The Settings privacy text says the scene is worked out on the phone.

### 7.5 Implementation (Android)

- Art: `design/sport-art/` (`settings.py`, `gen_local_kt.py` → `SportArtLocalData.kt`). `sportArtScene(motif,
  setting)` picks the land scene or applies the water paints; `SportArt` and `SportArtBackdrop` take a `setting`.
- Logic: `core/ui/art/SceneSetting.kt` (`SceneSetting`, `SceneWater`, `SceneRegions`, `SceneClassifier`,
  `sceneChanges`, `effectiveSceneSetting`). Preference: `AppPreferences.surfMode`.
- Tests: `SceneClassifierTest`, `LocalSceneArtTest`, `ShareLocalSceneTest`, `AppPreferencesTest`.

## 8. Scene families

Sports beyond the originals come in families, built once from shared parts (`design/sport-art/families.py`): an
**environment** per setting and a **foreground** per sport (figure, equipment and what it stands on). The generator
stores each distinct part once and the app joins them (`SportArtFamilyData.kt`, `familyScene`). Every family scene
follows the figure rules and keeps its subject group in the same place in every setting, so the share image centres it
the same way (`ShareSceneCompositionTest`).

### 8.1 Winter

| Sport (Garmin `typeKey`) | Scene |
|---|---|
| Resort skiing (`resort_skiing`, `resort_skiing_snowboarding[_ws]`) | a skier carving down a groomed piste |
| Snowboarding (`resort_snowboarding`, `backcountry_snowboarding`) | a rider sideways on a twin board on the piste |
| Ski touring (`backcountry_skiing`, `backcountry_skiing_snowboarding_ws`) | a tourer skinning up a zigzag track |
| Cross-country classic (`cross_country_skiing[_ws]`) | diagonal stride in a pair of groomed tracks |
| Cross-country skate (`skate_skiing_ws`) | V2 skating on corduroy, both poles planted |
| Snowshoeing (`snow_shoe_ws`) | a walker on snowshoes leaving a trail of prints |
| Ice skating (`skating_ws`, `ice_skating`) | a skater stroking across a frozen lake |

- **Always snow:** a snow sport is Winter wherever it was recorded (an indoor slope, no GPS fix), in an alpine
  environment.
- **Surf mode twist:** the snow foreground under a tropical sky: a piste running down to a turquoise sea, a palm with
  snow on its fronds and a surfboard stuck upright in the snow. The Share screen offers the switch for every snow sport.
- **Card decoration:** `SnowRidge` (`CardSnowRidge.kt`): a far ridge in a tonal primary-container colour with snow caps
  and a near drift with a fine primary edge, as tall as the stats wave; list rows stay plain.

### 8.2 Board family

Water boards keep the water scenes and palettes; land boards ride a paved promenade in the setting's environment.

| Sport (Garmin `typeKey`) | Scene |
|---|---|
| Surf, wakesurf, wakeboard, kitesurf (`kite_foiling` too), windsurf, wing foil, SUP, waterski | the original water scenes |
| Foil (`hydrofoil`, `e_foil`, `surf_foiling`, any other `*foil*`) | a rider flying on a short foil board; a water sport (wave, row wave, header card) |
| Snowboard | the winter scene (§8.1) |
| Skateboard (`skate_boarding`, `skateboarding`, `longboarding`) | a skater pushing along the promenade |
| Inline skating (`inline_skating`, `roller_skating`) | a skater stroking along the promenade |
| Scooter (`scooter`, `e_scooter`) | a rider kicking a scooter along the promenade |

Land boards keep plain cards.

### 8.3 Racket and court sports

A slightly oblique side view of the court with its lines, the net at regulation height, one player mid-shot and the
ball.

| Sport (Garmin `typeKey`) | Scene | Where |
|---|---|---|
| Tennis (`tennis*`) | a serve on a blue hard court, net 0.914 m | outdoors |
| Padel (`padel`, `paddelball`, `platform_tennis`, `paddle_tennis`) | a forehand in front of the glass back wall, net 0.88 m | outdoors |
| Pickleball (`pickleball`) | a dink at the kitchen line, net 0.86 m, a holed ball | outdoors |
| Badminton (`badminton`) | a jump smash, the shuttle dropping cork first, net 1.524 m | hall |
| Table tennis (`table_tennis`, `ping_pong`) | a forehand at the end of the table | hall |
| Squash (`squash`, `racquetball`) | a forehand drive towards the front wall | hall |

Outdoor courts take the setting's environment and move into the hall in winter. Hall sports (and the pool) look the
same everywhere: a pale hall with high windows that take the sky paints, and a wooden floor; the setting and Surf mode
change nothing for them (`SportMotif.isIndoor`, `sceneChanges`). Plain cards.

### 8.4 Running and cycling

| Sport (Garmin `typeKey`) | Scene | Where |
|---|---|---|
| Road running (`running`, `street_running`) | a road bending away to the sun, the runner running along it | every setting |
| Trail running (`trail_running`, `ultra_run`, `obstacle_run`) | a trail over the hills | every setting |
| Track running (`track_running`) | a runner in lane on a tartan track | every setting |
| Treadmill (`treadmill_running`, `indoor_running`, `virtual_run`) | a runner on the belt facing the console | hall |
| Road cycling (`road_biking`, `cycling`, `e_bike_fitness`) | a road bike on the road | every setting |
| Mountain biking (`mountain_biking`, `e_bike_mountain`) | a full-suspension bike on a rocky singletrack | every setting |
| Gravel (`gravel_cycling`, `cyclocross`) | a gravel bike with a frame bag on a dirt road | every setting |
| Indoor cycling (`indoor_cycling`, `virtual_ride`) | a road bike on a smart trainer | hall |

No card decoration. A city setting is deliberately left out: the classifier cannot tell a city from the countryside
without data the app does not ship.
