# Sport art generator

Flat vector sport scenes of the surf art (`android/docs/design.md` §10) and the local scenes
(`docs/ux-art.md` §7). Original art, no third-party data: every figure and scene is drawn by these scripts.
Requirements: Python 3 with shapely, cairosvg and Pillow.

| File | What |
|---|---|
| `art.py` | Palette, viewport (600 × 216), geometry helpers, the `Scene` class |
| `scenes.py` | The tropical scene of every sport (the default) |
| `runner.py` | The runner of the running scenes, with its shadow and its feet on the surface |
| `figures.py` | The people: riders, swimmer, paddler, walker, hiker, a road bike with its rider |
| `settings.py` | The local settings: land scenes per setting, water palettes |
| `out.py` | SVG and Kotlin writers |
| `gen_kt.py` | Writes `SportArtData.kt` (tropical scenes) |
| `gen_local_kt.py` | Writes `SportArtLocalData.kt` (land scenes per setting, water palette layers, ground colours) |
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
- **Scale:** equipment relative to a 1.8 m person: a wake boat is about 3.5 rider heights long, a kite is much
  larger than the rider and high on long lines, a windsurf sail is taller than the rider, a SUP paddle is about the
  rider's height plus a hand, a road-bike wheel about 0.37 rider heights.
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
| Wakesurf | Ropeless, nose towards the boat, upright relaxed stance (knees slightly bent), board flat on the wake's face behind a long low wake boat with a tower arch |
| Wakeboard | Twin-tip in the air over the wake, handle at the hips, arms nearly straight, rope from the tower |
| Surf | Facing the nose, low stance, front arm forward, riding the face of a curling wave |
| Kitesurf | Twin-tip with straps, bar in front of the hips, leaning back against a crescent kite high on long lines |
| Windsurf | Sailor behind the mast, both hands on the boom, hips out, leaning back; fin under the tail |
| Wingfoil | Rider on the flying board holding the wing up with both hands; foil mast a little behind the middle |
| SUP | Upright paddler, top hand on the T-grip, blade angled forward in the water ahead of the feet |
| Waterski | A foot in each binding, leaning back, handle at the hips |
| Swimming | Freestyle swimmer with a cap, high-elbow recovery, kick splash behind |
| Run, trail run, walk, hike | Lean runner (build 0.8) mid-stride, 10° forward lean, front foot reaching ahead, back toe pushing off the ground, arms bent and swinging opposite the legs, feet shown; upright walker; hiker leaning into the slope with a pole |
| Cycling | Real road-bike geometry, seated rider with hands on the hoods |
| Strength, indoor cardio | No figure: still lifes (kettlebell and dumbbell; heartbeat line) |

`preview_sports.py` renders every sport's scene with its figure (`previews/sports-{light,dark}.png`) to check these.

## Core and parts

The share image moves the sun and the props of a scene, so each scene says what is what (`docs/ux-art.md` §7.6):

- `sc.figure`, `sc.mark(…, group=…)` and `sc.mark_line` add to the **core**, which is always whole: every person and all gear,
  splashes and shadows included. The core is the same in every setting; `kt_core` in `out.py` fails generation otherwise.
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
