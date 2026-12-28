# Sport art generator

Flat vector sport scenes of the surf art (`android/docs/design.md` §10) and the local scenes
(`docs/ux-art.md` §7). Original art, no third-party data: every figure and scene is drawn by these scripts.
Requirements: Python 3 with shapely, cairosvg and Pillow.

| File | What |
|---|---|
| `art.py` | Palette, viewport (600 × 216), geometry helpers, the `Scene` class |
| `scenes.py` | The tropical scene of every sport (the default); the water sports come from `water.py` |
| `runner.py` | The runner of the running scenes, with its shadow and its feet on the surface |
| `figures.py` | The people of the land, snow and pool scenes: riders, swimmer, walker, hiker, a road bike with its rider |
| `water.py` | The scenes of the water sports and open-water swimming |
| `water_figures.py` | The people of the water scenes, posed by their joints |
| `water_gear.py` | Water, boats, boards, foil and spray, with the checks of a water scene (`WaterScene`) |
| `water_shore.py` | The far shores of the inland waters and how they join a water scene |
| `settings.py` | The local settings: land scenes per setting, water palettes |
| `out.py` | SVG and Kotlin writers |
| `gen_kt.py` | Writes `SportArtData.kt` (tropical scenes) |
| `gen_local_kt.py` | Writes `SportArtLocalData.kt` (land scenes per setting, water paints and far shores, ground colours) |
| `preview.py` | Phone-size header previews of the tropical scenes |
| `preview_settings.py` | Preview sheets of the local scenes (`previews/`) |
| `preview_sports.py` | Every sport's scene with its figure (`previews/sports-{light,dark}.png`) |
| `families.py` | Scene families (winter, board, racket, running and cycling): one environment per setting plus one foreground per sport (`docs/ux-art.md` §8) |
| `gen_family_kt.py` | Writes `SportArtFamilyData.kt` (each distinct environment and foreground once, joined by the app) |
| `preview_families.py` | Every family sport in every distinct setting (`previews/family-<family>-{light,dark}.png`) |

    python3 gen_kt.py && python3 gen_local_kt.py && python3 gen_family_kt.py && python3 preview_settings.py previews \
        && python3 preview_sports.py previews && python3 preview_families.py previews

Never edit the generated Kotlin files by hand; change the generator and run it again.

## Figure rules

Every figure (share scenes, water-sport icons) follows these:

- **Board orientation:** the nose points where the rider travels; fins sit under the tail, never the nose.
  Twin-tips (wakeboard, kiteboard) are symmetric with bindings or straps and have fins at both ends.
- **Scale:** equipment relative to a 1.8 m person: a wake boat is about 3.5 rider heights long (drawn
  smaller, as it is farther away), a kite is much larger than the rider and high on long lines, a windsurf mast is about
  twice the rider's height, a SUP board 1.85 and its paddle about 1.2 rider heights, a water ski about one, a kiteboard
  or wakeboard 0.8, a foil mast half a rider height, a road-bike wheel about 0.37 rider heights.
- **People** are one-colour silhouettes in the scene ink (`figures.py`), posed by joints with two-bone IK so limbs
  always connect; no faces or detail. Limbs are tapered capsules, wide at the body and narrow at the hands and feet,
  and a closing pass rounds the joints, so the outline has no lumps.
- **Shadow:** a figure standing on the ground (runner, cyclist) casts a small flat ellipse under it in a fixed deep
  blue (`Scene.shadow`), part of the core.
- **Feet:** both soles of a runner stand on the road, path or track, at least 2 units inside its edges, so clear of the
  kerb and the snow bank. `check_feet` in `art.py` fails generation otherwise; `RunnerFeetTest` checks the generated
  scenes. A road that rises across the figure leaves less room, so the figure stands where it is flat enough.
- **Run road:** the road comes in from the left foreground and bends away to a vanishing point under the sun
  (x 452) on the right, so the side-on runner, facing right, runs along it in the near lane (`run_road` in `art.py`,
  shared by the tropical scene and every local setting). The scene does not mirror in right-to-left languages.
- **Road:** the light road is a mid grey (`road` in `art.py` and `settings.py`), so the dark ink keeps at least 3:1 on
  it in every setting (`LocalSceneArtTest`).

| Sport | Pose |
|---|---|
| Wakesurf | No rope; sideways and low, feet wider than the shoulders, knees bent 40 to 62 degrees, front arm to the boat, back arm over the wave; in the pocket of a waist to chest high wave, one to two rider heights behind a boat whose stern lies deep |
| Wakeboard | In the air over the wake, knees up, ankle-high boots, handle at the front hip, a long rope from the tower |
| Surf | Across the face, nose down the line and away from the curl, back foot over the fins; the lip throws over a hollow behind the surfer |
| Kitesurf | One line from the feet to the head that leans away from the kite, harness hooked to the bar, low straps |
| Windsurf | Mast raked back; the sailor hangs from the boom with two nearly straight arms, hands shoulder-width apart, hips out, front leg straight; the sail is behind the sailor and the boom crosses neither chest nor head |
| Wingfoil | The wing beside the rider with its leading edge to the wind, both hands along the strut, the back one a forearm behind the front one, its lower tip above the knees; foil mast a little behind the middle |
| Foil | Surf stance on a short flying board; a large front wing and a small tail wing under water, apart from the board's shadow |
| SUP | A slight bend at the hips, head up, top hand on a fist-wide T-grip in front of the eyes, the other near the middle of the shaft, the blade under water ahead of the feet |
| Waterski | Parallel bent legs, a foot on each ski, leaning back, straight arms, handle at the waist |
| Open-water swim | The body in one line with the head just under the surface, one arm recovering, the other reaching ahead, a small kick; a cap no larger than the head and a bright tow float on a visible leash, half a float behind the feet |
| Pool swim | Freestyle swimmer with a cap, high-elbow recovery, kick splash behind |
| Run, trail run, walk, hike | Lean runner (build 0.8) mid-stride, 10° forward lean, front foot reaching ahead, back toe pushing off the ground, arms bent and swinging opposite the legs, feet shown; upright walker; hiker leaning into the slope with a pole |
| Cycling | Real road-bike geometry, seated rider with hands on the hoods |
| Strength, indoor cardio | No figure: still lifes (kettlebell and dumbbell; heartbeat line) |

`preview_sports.py` renders every sport's scene with its figure (`previews/sports-{light,dark}.png`) to check these.

## Water scenes

`WaterScene` knows the direction of travel, and generation fails when a scene breaks one of these rules:

- the nose of the board points in the direction of travel;
- spray flies only behind the tail (behind the mast of a foil), and a wake starts at the stern of its boat;
- both feet are on the board and both hands on the grip they hold (`GRIP`);
- a limb is never stretched to reach its hand or foot (`two_bones`);
- the blade of the paddle is under water and its grip in front of the paddler's eyes;
- the arms of the windsurfer and the waterskier are nearly straight (`straight`);
- the boom crosses no head, the lower tip of a hand wing is above the knees, and the swimmer's cap and the gap to the
  tow float keep their size;
- the far shore of a lake covers the whole horizon (`check_shore`).

A water scene begins with the sky, the sun, the far water and the reflection of the sun, so that a shore fits in at the
same place in each (`SHORE_AT`). Its water is `flat` for the towed sports, `calm` or `chop` for the others. What is under
water is painted whole and then covered by a thin layer of water (`veil`).

## Core and parts

The share image moves the sun and the props of a scene, so each scene says what is what (`docs/ux-art.md` §7.6):

- `sc.figure`, `sc.mark(…, group=…)` and `sc.mark_line` add to the **core**, which is always whole: every person and all gear,
  splashes and shadows included. The core is the same in every setting, except for a sport with a scene of its own on inland water (`INLAND` in
  `water_shore.py`); `kt_core` in `out.py` fails generation otherwise.
- `with sc.part(kind, …):` makes one **part** of all that is painted inside: `Prop`, `Landmark`, `Scenery` or `Window`. A new
  palm, tree, buoy or building is always a part, and stands on ground that is level enough to move sideways; on a slope it
  is `Scenery`, which stays.
- `sc.sun` and `sc.sun_layer` mark the sun and its reflection.
- What is neither is background (sky, sea, ground, road, court, mountains) and has to look right cut at any place.

## Bottom-row rule

The share image repeats the scene's bottom row (y 215.5 to 216) down to the image's bottom edge
(`SportArtBackdrop`). A layer either stays above that row or covers it across the whole width (`X0` to `X1`), such
as the ground or the sea; a road, path or trail that ends in the row would continue below the scene as a column with
a corner. The run road, the trail path and the singletrack stay at y 212 or above. `check_bottom_row` in `art.py`
fails generation when a layer breaks the rule; `ShareSceneBottomRowRenderTest` checks the rendered share image.
