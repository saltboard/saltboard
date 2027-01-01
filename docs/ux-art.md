# Illustrations: background art, Login and local scenes

The surf tone that Saltboard adds on top of Material 3 Expressive: background scenes, the Login scene and the local
sport scenes of the shared images. Android tokens and component names:
`android/docs/design.md` §10. The scenes come from the generators in `design/`, with fixed placements, sizes and contrast
targets.

## 1. Principles

1. **Art lives inside shapes.** Art is contained: inside a card, clipped to its shape, or filling space that already
   exists (Login, empty states, the list end, the Settings footer). It never adds height to a screen and never floats
   as a faint watermark on `surface`, where it reads as a rendering glitch.
2. **Always background.** Art never carries information and never sits under a control, a chart or a number. Text sits
   on art only under the contrast rules of §3. **One narrow exception:** a scene may echo a value that is written beside
   it, as the footprints of the steps card do (§2.1). It adds nothing that the words do not say, never claims more than
   the value, and stays hidden from TalkBack.
3. **Colour is not art.** The coloured cards and badges of the topics (`android/docs/design.md` §2.1) carry
   meaning, stay on with Illustrations off, and follow the colour budget, not the limits for tonal art below.
4. **Two modes for background scenes:**
   - **Full**: the fixed surf palette (dawn/dusk sky, sun, aqua → deep-blue sea, sand, palm, amber/coral boards), used
     only where text does not overlap it (a text-safe zone, or text placed below it).
   - **Tonal**: shapes in `colorScheme.primary` blended into `surface`; follows dynamic colour and may sit behind text.
5. **One motif vocabulary:** an island with a palm, two boards in the sand (the app icon's amber and coral boards), the
   sun on the horizon, layered waves. Sport scenes add one-colour figures (`design/sport-art/README.md`, Figure rules).
6. **Static.** Nothing loops; the loader is the only sanctioned loop (`android/docs/design.md` §10). Login has one
   entrance motion (§5.4).
7. **One art element per screen**; data-dense screens (Trends, metric detail, an activity, charts, errors) stay clean. On
   Today it is the scene of the steps card.

## 2. Placements

| Place | Art | Where exactly |
|---|---|---|
| Login | full scene | the top ~52 % of the screen, full-bleed under the status bar; the form sits on a sheet below (§5) |
| Today and Day, steps card | a beach of its own with footprints (§2.1), 112 × 120 dp under a round top (`StepsBeach`) | the card's bottom end corner, beside the number and never under text; it leaves first in a window narrow for its text size (`ux-home.md` §5.1) |
| Empty states (no data, filtered list, first sync) | full "postcard", 300 × 160 dp, `extraLarge` corners | centred above the title, instead of the 96 dp icon |
| Settings footer | tonal | under the last item and "Made for wakesurf days", 130 dp, to the bottom edge |
| Activities, end of list | tonal | under "That's every activity since …", 170 dp; on a short list it grows to the bottom of the viewport |
| Share image | sport scene backdrop (§7) | `ux-activity-extras.md` §3.2 |
| Trends, metric detail, activity detail, joined sessions, sheets, dialogs, errors, offline, rate limit | none | data first; errors stay plain |

### 2.1 The beach of the steps card

- **Scene:** the sea lies behind, about the lower 40 % is a beach with a foam edge, and the palm and the two boards stand on
  it. The round top cuts no leaf of the palm.
- **Time of day:** the beach follows the phone's clock through five scenes with fixed hours (`BeachScene`), in the light
  and in the dark theme alike. The real sunrise would need the location, which the app never asks for.

  | Scene | From | Light | Sky |
  |---|--:|---|---|
  | Dawn | 5:00 | the sun half out of the sea | pink to pale yellow |
  | Day | 8:00 | the sun high | clear light blue |
  | Golden | 16:00 | the sun halfway down | soft blue to warm gold |
  | Dusk | 17:30 | a large red sun touches the water | violet to orange |
  | Night | 19:00 | a crescent moon and stars | dark blue |

  The scene changes in one step: when the screen is resumed, when the phone's time or time zone is set and when the next
  scene begins while it is shown, with a single wait for all day pages, no polling, alarm or animation.
- **Every day has the light of now**, today and every earlier day alike. The light belongs to the moment of looking and says
  nothing about the day shown, so going from day to day never changes it, and two days side by side during a swipe have one
  sky. The title and the date say which day it is. Only the footprints belong to the day shown.
- **One set of shapes:** sea, sand, palm, boards and footprints are the same paths in every scene. A scene adds its colours, its
  lights in the sky, their reflection on the water right under them and the shadows on the sand. Sun, moon and stars are whole: clear of the round
  top and of the palm, and no star stands in the dark part of the moon (`StepsSceneTest`). Beside a sun there are only a few faint stars high up at dusk.
- **Shadows:** the palm and the boards cast them along one light, the line from the point on the horizon under the sun through
  their foot, towards the viewer. The low sun of dawn and dusk throws long ones with the crown of the palm at the end, the
  golden sun shorter ones; the high sun and the moon leave only small pools at the foot. They are one flat, opaque shape with
  hard edges, so that no overlap is darker, softest at night. They lie on the dry sand and touch no place of a footprint, so
  that none reads as a sixth one.
- **Footprints:** up to five bare footprints lead from the bottom start corner to the palm, left and right in turn, the
  nearest about 12 dp long, the farthest about 8 dp. How many there are follows the steps (`ux-home.md` §5.1). Those not
  walked yet are not drawn, not even faintly. All of them lie whole on the dry sand, clear of the trunk (`StepsSceneTest`).
- **Right to left** the scene is mirrored: the trail starts beside the text and runs the way the goal bar fills. The
  other scenes are never mirrored.
- **Colours:** every scene has its own for the dark theme, the same hues with less light, so that a noon sky does not glare on
  the dark card. The footprints keep at least 3:1 to the sand in every scene and theme, and the leaves 1.3:1 to the sky
  (`StepsBeachColoursTest`); at night the palm has lighter greens, as it stands before a dark sky.
- **Drawing:** the window has one size, so the whole scene is generated in dp (§5.5). No motion: the footprints of the
  final count are there on the first frame, also while the number counts up. A layer ends just under the next one, so that none
  shines through as a hairline at the window's edges.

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
  scenes and playful comparisons", on by default. Off removes every placement of §2 and the comparison rows
  of `ux-activity-extras.md` §1.3 (the numbers stay); the loader and the glyph accents stay, because they are part of
  the layout.
- **"Surf mode"**, right under it and shown only while Illustrations is on; off by default (DataStore `surf_mode`).
  Hint: "Tropical surf scenes in shared images, unless you choose another scene for one. Off: the scene matches where the activity
  started, worked out on this phone."
- **Surf mode shortcut on the Share screen:** a full-row M3E switch with the surfer icon (outlined off, filled on)
  under the style chips, shown only when a sport scene is drawn and the automatic setting would change it
  (`showSurfModeSwitch`), and kept visible while Surf mode is on so it can be turned off. Off: "The scene matches
  where you were: snow. Turn on for the tropical surf scene, now and for later shares." On: "Tropical surf scene,
  wherever you were. Also used for later shares." Toggling updates the preview at once and writes the same
  preference. TalkBack reads the row as one switch (title, hint, state).
- **Surf mode and a chosen place** (§7.8): Surf mode changes only what "Automatic" shows. A city, a forest or a park that the person
  chose stays as it is, so the switch is not there while one is chosen.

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
  (loading indicator in the button), "Create a key", after a change of the key the note on joined sessions
  with "Remove joined sessions" (ADR 0026; only while some wait), and the notes, including "Unofficial app · not affiliated with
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
- The scene is decorative. Focus order: wordmark, tagline, sheet title, field, Sign in, Create a key, joined sessions, notes. Touch
  targets ≥ 48 dp. The window is `FLAG_SECURE` while Login is shown, and the clipboard is cleared after signing in
  when it still holds the key.

### 5.5 Sources

`design/surf-scene/surf_scene.py` writes the fixed-shape island motif and the palette (`SurfSceneData.kt`); sky, sun, waves,
foam and glint stay parametric in `SurfSceneLayout.kt` (unit-tested), so they stretch with any width.
`design/surf-scene/steps_beach.py` writes the whole beach of the steps card with its five scenes (`StepsBeachData.kt`) and
renders a preview of all of them in light and dark. `SurfScene(variant)` (`core/ui/art/SurfScene.kt`) draws every background
scene but the beach, which `StepsBeach` draws; both use `drawWithCache`, no bitmaps.

## 6. Activity screens

The list, the activity detail and the view of joined sessions carry no scene. The sport shows in its colour and its
glyph (`android/docs/design.md` §2.1): a badge in the list, the strong card with the numbers in the detail. The scene
of the sport (§7, §8) belongs to the image that is shared from there (`ux-activity-extras.md` §3.2).

## 7. Local scenes

The sport scenes (the backdrop of the share image) follow where the activity started, with the tropical scene as the
fallback; Surf mode (§4) keeps the tropical scenes. Today, list rows and the background scenes are not affected.
Illustrations off still means no sport scenes at all.

### 7.1 Settings

Each land sport keeps its own foreground; the setting swaps sky, backdrop, ground and the side props.

| Setting | Look | Props instead of palms |
|---|---|---|
| **Tropical** (default) | warm sea, sand, sunset | palms |
| **Coast** | pale sky, soft sun, cool sea, pale sand, a headland that slopes into the water | dune grass |
| **Countryside** | green rolling hills, small trees, no sea (also for towns, forests and parks, which the app cannot tell apart; §7.8) | round deciduous trees |
| **Winter** | snow with the long blue shadows of a low sun, white hills with rows of small spruces, pale pink-blue sky | spruces that carry the snow on their boughs; snow banks along roads |
| **Mountains** | grey rocky peaks with snow caps above an alpine meadow | spruces |
| **Desert** | warm sky, a bigger sun, low dunes with shaded lee sides, gravel | acacias and rocks |

A hike climbs what the setting has: a rocky peak under snow with a flag in the mountains, one that is white to the foot in winter,
a forested ridge with a cloud in the tropics, round hills in the countryside, the headland on a coast, bare rock behind the dunes
in the desert. Snow lies only in the first two. By the sea, people run, skate and ride parallel to the water, and no road ends in it.

In winter people wear a woollen hat, mittens and a jacket (cyclists keep the helmet), and the land shows what they do in it: a road lies
under a thin layer of snow with the tracks of wheels and has no centre line, a path is trodden, the infield of the track is white. The
skateboard, the inline skates and the scooter need clear ground, so their winter is without snow: a dry path, dull grass and bare
trees, with a little snow left in the hollows (the `bare` palette).

Water sports and open-water swimming keep their figures and gear; the water changes around them:

| Setting | Water | Horizon |
|---|---|---|
| Tropical | warm | open sea |
| Coast | cool | open sea |
| Countryside | cool | far shore with trees and green hills |
| Mountains | cool | far shore with spruces under a snow-capped peak |
| Winter | cold | snowy far shore with spruces and white hills |
| Winter by the sea (`WinterCoast`) | cold | open sea with low snowy islands |
| Desert | warm | far shore of low bare hills |

A lake scene never shows a sea horizon: the land runs across the whole width, low where the sun may stand. Towed sports
(wakesurf, wakeboard, waterski) run on flat water everywhere. Surf has a second scene for inland water, a small tidy wave
of a river or a pool, with a core of its own; on a coast it keeps the sea wave, in winter too. `WinterCoast` is a setting of its own for
the water only: on land it is the same as Winter. The pool, the gym and the hall sports look the same everywhere. Previews:
`design/sport-art/previews/local-scenes-{land,water}-*`.

### 7.2 Classifier

Pure logic, unit-tested (`SceneClassifier`). Inputs: the start point (summary `startLatitude`/`startLongitude`, else
the first valid track point), the local start date, the lowest believable elevation and the sport. First match wins:

1. **No position** (missing, NaN or 0,0) → **Tropical**.
2. **Winter** at or above the snow line of the place and the month (below); by the sea **WinterCoast** for the water sports.
   Poleward of 60° south snow lies all year; elsewhere no date → no winter. Snow sports are always Winter (§8.1).
3. **Mountains** at 1500 m or higher, or a hike whose lowest point is at 1000 m or higher.
4. **Tropical** on a coast (within 40 km of water) nearer the equator than 30°.
5. **Desert** inland in a desert or arid interior.
6. **Coast** on any other coast.
7. **Countryside** everywhere else.

**The snow line** is the elevation above which snow usually lies. In the middle latitudes the weather comes from the west, so the
winter is mild behind an ocean and cold behind land. The app looks along the region table (§7.3) 2000 km to the west: with a third
or more of water there, the air comes from the sea, otherwise from the land. The snow line is at sea level from a latitude that depends
on that and on the month (mirrored for the southern hemisphere), and rises in a straight line to its height at 35°, then by 150 m per
degree towards the equator.

| Months | Sea level from: air from the sea | air from the land | At 35° |
|---|--:|--:|--:|
| December to February | 59° | 43° | 1800 m |
| November | 66° | 56° | 2800 m |
| March | 60° | 45° | 2300 m |
| April | 66° | 62° | 2800 m |
| May to October (not south of 60° S) | no snow | no snow | |

| Month | Snow (unit tests) | No snow |
|---|---|---|
| January | Oslo, Helsinki, Warsaw, Moscow, Montreal, Minneapolis, Denver, Sapporo, Chamonix, Zakopane | Paris, Copenhagen, Edinburgh, Hamburg, Berlin, Milan, Vancouver, New York, Beijing |
| November | Moscow, the Alps at 2000 m, Tromsø, Kiruna, Rovaniemi | Oslo, Helsinki, Warsaw, Zakopane, Montreal, Denver, Sapporo, Chamonix |
| March | Oslo, Helsinki, Warsaw, Moscow, Montreal, Minneapolis, Denver, Zakopane, the Alps at 2000 m, Tromsø, Kiruna, Rovaniemi | Paris, Copenhagen, Edinburgh, Hamburg, Berlin, Milan, Chamonix, Vancouver, New York, Beijing, Sapporo |
| April | the Alps at 2000 m, Tromsø, Kiruna, Rovaniemi | Moscow, Oslo, Helsinki, Zakopane, Chamonix |

It says what is usual, not what the weather was: the app knows no weather and asks no one for it. A rule this coarse misses single
places that differ from others at their latitude: mild Bergen counts as snowy in January, Riga, where snow often lies then, counts as bare, and a snowy day in
Berlin or Boston does not show.

Other examples (unit tests): Dubai in December → Tropical; Lisbon in July → Coast; Chamonix at 2500 m in August → Mountains; the ski
fields above Queenstown in July → Winter; Riyadh → Desert; no GPS → Tropical. It is coarse on purpose:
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

- Share image: the frosted text panel and attribution pill keep their ink ≥ 4.5:1 over every setting's ground colours
  (unit-tested).
- The coordinates come from activity data already cached on the phone: no location permission, no reverse geocoding,
  no network. The image says only "somewhere wintry" (for a water sport also whether by the sea or on a lake, as in summer),
  not where; the share privacy rules of `ux-activity-extras.md` §3.3 apply. The Settings privacy text says the scene is worked out on the phone.

### 7.5 Implementation (Android)

- Art: `design/sport-art/` (`settings.py`, `land.py`, `gen_local_kt.py` → `SportArtLocalData.kt`). `sportArtScene(motif,
  setting)` picks the land scene, or joins a water scene with the paints and the land in the distance of its setting
  (`waterPaints`, `waterShore`); `SportArtBackdrop` takes a `setting` and a `light` (§7.7).
- Logic: `core/ui/art/SceneSetting.kt` (`SceneSetting`, `SceneRegions`, `SceneClassifier`,
  `sceneChanges`, `effectiveSceneSetting`). Preference: `AppPreferences.surfMode`.
- Tests: `SceneClassifierTest`, `LocalSceneArtTest`, `ShareLocalSceneTest`, `AppPreferencesTest`.

### 7.6 Core and parts

The share image shows a scene in four proportions, so a scene is not one fixed picture. While it draws, the generator marks:

- **the core** (`Scene.mark`, `figure`, `mark_line`): the figure and its gear, one box per group, always whole;
- **parts** (`Scene.part`, `sky_light`), which the image may move or leave out: `Sun`, `HighSun` or `Moon` with its reflection, `Cloud`, `Lamp` (a street lamp or a floodlight
  with its light), `Headlamp` (only in an image without the moon and a `Lamp`), `Prop` (palm, tree, rock,
  buoy), `Landmark` (summit flag, the glass wall behind the padel player), `Scenery` (the small trees of a row) and `Window` (of the hall);
- where the lights of the sky and the clouds may stand (`light_spans`, `cloud_spans`): a hill or peak may rise over at most 40 % of the low sun, and evenly, as at
  a real sunset, and over nothing of the high sun, the moon and a cloud.

Everything else is background and may run out of the picture. The generated data holds the core per sport (`sportCore`) and
the parts per scene (`ArtScene.parts`); `shareScenePlacement` places them by the rules of `ux-activity-extras.md` §3.2.

### 7.7 Light

A scene is painted under one light (`SceneLight`): the high sun of the day, the low sun of a sunrise or a sunset, or the moon. The light is a
parameter of the scene; the share style picks it (Day the high sun, Sunset the low sun, Night the moon, Time of day one of the three). Every shape has a
paint for each light, or for some only: a sun; the clouds by day; the moon, the stars and the lamps at night (`Scene.only` in
`design/sport-art/`, `ArtScene.under` in the app). The three share all shapes of the land, the people and the gear.

**Which light** the style "Time of day" takes follows the height of the sun over the horizon in the middle of the activity, from its first start to
its last end when sessions are joined (`SkyLight`, `shareLight`):

| Sun | Light |
|---|---|
| 6° above the horizon or higher | day |
| between 6° above and 6° below | low sun |
| lower than 6° below | night |

Up to 6° above the horizon photographers call the light golden, and at 6° below it the civil twilight ends. So a polar night at noon and a midnight
sun get the right sky by themselves. The phone works the height out from the place of the start and the time in UTC by the formulas of the
Astronomical Almanac (`SkyLight.sunHeight`, within half a degree), without a permission or a request. Without a place the clock of
the activity decides by the hours of the beach on the Steps card (§2.1: day from 8:00, low sun from 5:00 and from 16:00, night from 19:00), and without
any time it is a sunset. The light is settled with the first image: a part that loads later does not change the sky.

**Day**

- **Sky:** the blue of the day on the Steps card, paler over snow and hazy over the desert, with a few soft clouds that stand alone: a cloud moves to where neither
  an edge, a hill, a palm, the sun nor the figure touches it, or goes. They have two silhouettes, also mirrored, and stand in other places in other scenes.
  The sky runs in one gradient from the top of the image to the horizon, and a story with a map has two weaker clouds above it (`shareSkyClouds`).
- **Sun:** high over the place of the low one, whole and clear of everything by half its radius, with two short stripes of light on the water under it.
- **Colours:** the land keeps the bright colours of the sunset; the water is brighter, so that the dark figure stands out on it. Snow is white with light blue
  shadows, and everybody casts a short one.
- **Contour:** what a person rides, holds or wears keeps its colours and has a thin dark line around it (`ArtPaint.Outlined`), because orange, yellow and white
  are too close to a bright sky, sand and snow. A rope or a chain, too thin for that, is dark.

**Night**

- **Sky:** dark blue to violet, never black, with small stars between everything that stands in it: none on the land or the sea, at the horizon or
  behind the text.
- **Moon:** the crescent of the beach on the Steps card (§2.1), smaller than the sun, high enough to be whole over every hill, with a soft light in the
  air. No star shines through its dark part. It is at the place of the sun, so the lit sides and the shadows are right for both.
- **Moonlight** makes everything a little blue. A path of light lies on the water straight under the moon. Snow is blue, with darker tracks and shadows.
- **Lamps** where people use them: street lamps along the promenade, the park path and the roads near people (not in the mountains and the desert, and not on
  the beach); floodlights over tennis, padel, pickleball, basketball, football and the track, whose light on the ground goes with the mast; a headlamp for trail running, hiking, ski touring, snowshoeing and cross-country
  skiing, and for running and walking in the mountains and the desert; a white and a red light on every bike.
  Where an image has room for neither a lamp nor the moon, as under a map, runners, walkers and skaters wear a headlamp too. A beam has no hard edge: it fades along its way
  and to its sides, with its pool of light over its end. Water sports, golf, downhill skiing and ice
  skating have only the moon.
- **Halls** are lit by their lamps; their windows show the sky of the light, at night with a few stars. A lamp that the edge of the image would cut is left out with its light.

**Readable:** by day and at night the figure and the colours of its gear keep 3:1 to what is behind them along most of their outline (a person at least 80 %,
gear 60 %; the rest crosses court lines, snow tracks, spray or other gear), in every setting and on every pool of light. A contour counts for its shape, and
the colour keeps 3:1 to it. The frames of the elliptical and the stair climber are quieter at night, so that the person is the lightest;
their coloured parts keep the rule. At night a sail and a wing keep their colours and are deeper in the part before which the rider stands, and buoys are dim and stand clear
of the moonlight, so that none looks like a sun.

`DaySceneTest`, `NightSceneTest` and `SceneReadableTest` check these rules, `ShareScenePlacementTest` the composition under every light, `SkyLightTest` and
`ShareLightTest` the height of the sun and the choice. **Outlines** are curves through the points of the data
(`SceneOutline.kt`), so a sun is round and a wave smooth in a full-size image (`SceneOutlineTest`).

### 7.8 Chosen places

The app cannot tell a city, a forest or a park from the countryside, so it never picks one. On the Share screen the person can:
the row "Scene" has "Automatic" (what §7.2 works out, or the tropics in Surf mode) and the places that the sport has.

| Place | Look | In snow |
|---|---|---|
| **City** | a promenade of pale slabs with a railing by a river, a calm skyline on the other bank, street trees | snow on the roofs, the trees and the quay |
| **Forest** | a clearing between tall trunks, conifers and broadleaved trees mixed, walls of far trees in the haze, ferns and spots of light | snow on the boughs and the ground, the broadleaved trees bare |
| **Park** | a lawn with a pond and a small wooden bridge, a winding path, a bench and round trees, which stand clear of the water in every image | white trees and lawn |

No building is a real one, and nothing is written on any.

| Sports | Places | In snow |
|---|---|---|
| Run, walk, road bike | city, forest, park | the same |
| Inline skating | city, forest, park | city and park, on clear ground |
| Skateboard, scooter, football | city, park | the same, on clear ground |
| Track | city, park | the same |
| Tennis, padel, pickleball, basketball | city, park | none: they are in the hall |
| Gravel | forest, park | the same |
| Trail run, hike, mountain bike | forest | the same |
| Golf | forest | none |
| Cross-country (both styles), snowshoeing, ice skating | | forest, park |
| Rowing, kayak, sailing, SUP, open water, the towed, foil and wind sports, kitesurf | city, forest: the skyline or the trees on the far shore of the water | the same |
| Surf, downhill skiing, snowboard, ski touring, everything indoors | none | none |

- **Season:** the place has snow when the setting that the app works out is a snowy one (§7.2), Surf mode or not. "Clear ground" is the winter without snow of
  the small wheels (§7.1), with bare trees and dull grass.
- **Fallback:** a place that the sport does not have is not offered, and the image keeps the setting of "Automatic"
  (`effectiveSceneSetting`).
- **Night:** windows are lit in the city, and street lamps stand along the paths of the city and the park; in the forest people wear a headlamp.
- **Person and gear** are those of the sport (§7.6), and so are the rules of their size, place and light.
- **Kept for one activity only,** with the screen's saved state: the next one is somewhere else. Nothing about the choice is stored with the options, and the
  image says nothing about where the person really was.
- **Data:** one environment per place and season, drawn by `design/sport-art/places.py`, which all its sports share, and a foreground per sport
  (`SportArtFamilyData.kt`); `scenePlaces` lists what each sport has. Tests: `ScenePlaceTest`, and all rules of §7.6 and §7.7.

## 8. Scene families

Sports beyond the originals come in families, built once from shared parts (`design/sport-art/families.py` lists them and their files): an
**environment** per setting and a **foreground** per sport (figure, equipment and what it stands on). The generator
stores each distinct part once and the app joins them (`SportArtFamilyData.kt`, `familyScene`). Every family scene
follows the figure rules and keeps its core (§7.6) in the same place in every setting, so the share image centres it
the same way (the generator checks it).

### 8.1 Winter

| Sport (Garmin `typeKey`) | Scene |
|---|---|
| Resort skiing (`resort_skiing`, `resort_skiing_snowboarding[_ws]`) | a skier in a carved turn on a groomed slope under high peaks, both skis on their edges, a curved track behind |
| Snowboarding (`resort_snowboarding`, `backcountry_snowboarding`) | a rider sideways on the edge of the board, knees bent, on the same slope |
| Ski touring (`backcountry_skiing`, `backcountry_skiing_snowboarding_ws`) | a tourer on skins up a steep slope of untouched snow, one skin track behind |
| Cross-country classic (`cross_country_skiing[_ws]`) | the diagonal stride in two pairs of grooves, in the forest |
| Cross-country skate (`skate_skiing_ws`) | a push off the turned-out ski, both poles planted, on ribbed snow with herringbone marks |
| Snowshoeing (`snow_shoe_ws`) | a walker in deep snow between large spruces, prints as large as the shoes |
| Ice skating (`skating_ws`, `ice_skating`) | a skater stroking across a frozen lake with long curved cuts, between swept snow |

- **Ground of its own:** slope, untouched slope, grooves, ribs, deep prints and ice tell the sports apart in a small picture.
- **Peaks** are white to the foot, with bands of dark rock above a tree line.
- **At night** the snow is a dark blue, so that the light figure keeps at least 3:1 to it (`LocalSceneArtTest`).
- **Always snow:** a snow sport is Winter wherever it was recorded (an indoor slope, no GPS fix).
- **Surf mode twist:** the snow foreground under a tropical sky: a piste running down to a turquoise sea, a palm with
  snow on its fronds and a surfboard stuck upright in the snow. The Share screen offers the switch for every snow sport.

### 8.2 Board family

Water boards and boats keep the water scenes and palettes (`design/sport-art/water.py`, `boats.py`); land boards ride a paved promenade in the setting's environment.

| Sport (Garmin `typeKey`) | Scene |
|---|---|
| Surf, wakesurf, wakeboard, kitesurf (`kite_foiling` too), windsurf, wing foil, SUP, waterski | the original water scenes |
| Foil (`hydrofoil`, `e_foil`, `surf_foiling`, any other `*foil*`) | a rider flying on a short foil board; a water sport |
| Snowboard | the winter scene (§8.1) |
| Rowing (`rowing`) | a single scull seen from the side at the end of the drive: the rower faces the stern, legs down, handles at the lower ribs, both blades in the water |
| Kayak (`kayaking`) | a paddler with a buoyancy aid in a sea kayak, whose deck is closed by a spray deck around the waist, one blade beside the feet in the water, the other one high |
| Sailing (`sailing`) | a dinghy seen from behind that heels away from the wind, mainsail and jib to leeward, the sailor hiking out on the windward side |
| Skateboard (`skate_boarding`, `skateboarding`, `longboarding`) | a skater rolling along the promenade, low with the arms out |
| Inline skating (`inline_skating`, `roller_skating`) | a skater pushing off along the promenade, in cuffed boots with four wheels |
| Scooter (`scooter`, `e_scooter`) | a rider kicking a scooter along the promenade |

### 8.3 Racket and court sports

The court is laid out in metres and seen from the side and a little above, so its lines, net and walls are where the rules of the
sport put them; one large player and the ball.

| Sport (Garmin `typeKey`) | Scene | Where |
|---|---|---|
| Tennis (`tennis*`) | a serve from behind the baseline of a clay court, net 0.914 m in the middle and 1.07 m at the posts | outdoors |
| Padel (`padel`, `paddelball`, `platform_tennis`, `paddle_tennis`) | a forehand in the glass corner of a blue court with a mesh fence, a solid racket with holes, net 0.88 m | outdoors |
| Pickleball (`pickleball`) | a dink from behind the purple kitchen of an open court, net 0.86 m, a holed ball | outdoors |
| Badminton (`badminton`) | a jump smash, the shuttle cork first, net 1.524 m with open air under its mesh | hall |
| Table tennis (`table_tennis`, `ping_pong`) | a player over bent knees at the end of the table, the bat in front | hall |
| Squash (`squash`, `racquetball`) | a lunge in a closed white court with out line, service line and tin, seen through its glass side wall | its own court |

Outdoor courts stand behind a hedge in the setting's environment and move into the hall in winter. The hall has pale walls, a light
wooden floor and large windows with the sky of the style; at night its lamps shine. No wall runs up behind the map: the squash court
has a ceiling across the whole picture.

### 8.4 Running and cycling

| Sport (Garmin `typeKey`) | Scene | Where |
|---|---|---|
| Road running (`running`, `street_running`) | a promenade along the shore, inland a quiet road that bends away | every setting |
| Trail running (`trail_running`, `ultra_run`, `obstacle_run`) | a narrow path that winds into the hills | every setting |
| Track running (`track_running`) | a runner in lane on a tartan track | every setting |
| Treadmill (`treadmill_running`, `indoor_running`, `virtual_run`) | a runner on the belt facing the console | gym |
| Road cycling (`road_biking`, `cycling`, `e_bike_fitness`) | a road bike on the road | every setting |
| Mountain biking (`mountain_biking`, `e_bike_mountain`) | a full-suspension bike on a rocky singletrack | every setting |
| Gravel (`gravel_cycling`, `cyclocross`) | a gravel bike on a dirt road | every setting |
| Indoor cycling (`indoor_cycling`, `virtual_ride`) | a road bike on a smart trainer before a screen with a road | gym |

No card decoration. The classifier has no city: it cannot tell one from the countryside without data the app does not ship. The person can choose one (§7.8).

### 8.5 Gym, climbing wall and pool

One bright room for the gym: warm walls, large windows with the sky of the style, a blue-grey floor, lamps that shine at night. Each sport
has its own machine or mat, so that they are told apart in a small picture. The treadmill and the indoor bike (§8.4) stand in it too.

| Sport (Garmin `typeKey`) | Scene |
|---|---|
| Indoor rowing (`indoor_rowing`) | a rower at the end of the drive on an ergometer |
| Strength (`strength_training`) | a deadlift at lockout on a platform, a rack of dumbbells behind |
| Cardio (`indoor_cardio`, `hiit`) | a rope jumper with one knee high on a mat, a box and a kettlebell |
| Elliptical (`elliptical`) | upright on the two pedals, each hand on a moving arm; the arm of the front foot is the back one |
| Stairs (`stair_climbing`) | a stair climber with its moving steps, one foot pushing, the other one a step higher, the hands on the grips |
| Yoga (`yoga`) | the second warrior pose on a mat |
| Pilates (`pilates`) | the teaser on a mat: trunk and legs in a V, the arms along the legs; an exercise ball |
| Climbing (a key with `climbing` or `bouldering`, but not ice, floors, stairs, outdoors or mountains) | a boulderer on a wall with coloured holds in the sports hall, without a rope over a thick mat, one hand reaching for the next hold |
| Pool swim (`lap_swimming`) | a freestyle swimmer in a lane between ropes of discs, the tiled end with its starting blocks ahead |

They look the same in every setting (`SportMotif.isIndoor`, `sceneChanges`), as do the hall sports, so the Share screen offers no Surf mode
switch for them.

### 8.6 Other ball games

Laid out in metres like the courts (§8.3), with one large player and what the game is played to.

| Sport (key) | Scene | In winter |
|---|---|---|
| Basketball (with `basketball`) | the top of a jump shot from the free-throw line, the ball over the forehead, a ring at 3.05 m with its net and backboard, the painted lane and the three-point line | in the hall |
| Football (with `soccer`, or `football` alone) | the backswing of a shot beside the ball, a goal of 7.32 × 2.44 m from the side with its net, the lines of the goal area, stripes of mown grass | outdoors on dull grass |
| Golf (with `golf`, but not disc golf) | the finish of a full swing, the ball in the air, a green with its flag behind a bunker, the fairway | outdoors on dull grass |

Nobody plays football or golf in lying snow, so their winter is the one without snow of the small wheels (§7.1, the `bare` palette). Floodlights
stand over the basketball court and the football pitch at night; golf has only the moon.
Their light, like that over the other courts and the track, lies on the ground only in an image that has room for the mast.
