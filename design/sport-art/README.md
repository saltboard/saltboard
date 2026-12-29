# Sport art generator

Flat vector sport scenes of the surf art (`android/docs/design.md` §10) and the local scenes
(`docs/ux-art.md` §7). Original art, no third-party data: every figure and scene is drawn by these scripts.
Requirements: Python 3 with shapely, cairosvg and Pillow.

| File | What |
|---|---|
| `art.py` | Palette, viewport (600 × 216), geometry helpers, the `Scene` class |
| `sky.py` | The low sun, the high sun, the moon and the stars with their reflections, the clouds, and the rules of the sky |
| `lamps.py` | The lamps of the night: street lamps, floodlights, headlamps, the lights of a bike |
| `scenes.py` | The tropical scene (the default) of the sports of `water.py` and `land.py` |
| `land.py` | The land scenes in every setting: run, trail run, walk, hike, cycling, with their roads and paths |
| `land_figures.py` | The people of the land scenes, posed by the angles of their limbs: runner, walker, hiker, skateboarder, inline skater, scooter rider |
| `bikes.py` | The bikes with their riders: road, gravel, mountain, trainer |
| `props.py` | Palms, trees, dune grass, acacias, rocks and signs, lit from the side of the sun |
| `snow.py` | What snow does to a landscape: white peaks with rock bands, spruces that carry snow, rows of small spruces, bare trees, long blue shadows |
| `figures.py` | The geometry that all figures share, and the treadmill |
| `water.py` | The scenes of the water sports and open-water swimming |
| `water_figures.py` | The people of the water scenes, posed by their joints; `person`, on which all other figures are built too |
| `water_gear.py` | Water, boats, boards, foil and spray, with the checks of a water scene (`WaterScene`) |
| `water_shore.py` | The far shores of the inland waters, the snowy islands of a coast in winter, and how they join a water scene |
| `boats.py` | The single scull, the kayak and the sailing dinghy, laid out in metres |
| `settings.py` | The settings: a palette, sky, backdrop and ground for each, and the water palettes |
| `places.py` | The places that a person can choose: the city, the forest and the park, with their palettes, also in winter, and the list of the sports that have them |
| `out.py` | SVG and Kotlin writers; the curves between the points of an outline; shapes and layers that return are written once |
| `gen_kt.py` | Writes `SportArtData.kt` (tropical scenes) |
| `gen_local_kt.py` | Writes `SportArtLocalData.kt` (land scenes per setting, water paints and far shores, ground colours) |
| `preview.py` | Phone-size header previews of the tropical scenes |
| `preview_settings.py` | Preview sheets of the local scenes (`previews/`) |
| `preview_sports.py` | Every sport's scene with its figure (`previews/sports-*`) |
| `family_scene.py` | The scene of a family: one environment per setting plus one foreground per sport (`docs/ux-art.md` §8) |
| `families.py` | The list of the families, and the scenes of the board family and of more running and cycling |
| `winter.py` | The snow scenes: slopes, trails and a frozen lake |
| `winter_figures.py` | The people of the snow scenes with their skis, boards, snowshoes, skates and poles, and the winter clothes of the land scenes |
| `view.py` | The camera of the courts and halls: a place in metres becomes a point of the scene |
| `halls.py` | The rooms of the indoor sports: the gym and the sports hall, with windows by day and lamps at night |
| `gym.py` | Rowing machine, cardio, strength, treadmill and indoor bike |
| `gym_figures.py` | The rower on the ergometer, the lifter with the barbell, the rope jumper |
| `machines.py` | The elliptical and the stair climber |
| `mats.py` | Yoga and pilates |
| `climbing.py` | The bouldering wall |
| `pool.py` | The pool: lanes, ropes of discs, the tiled end with its starting blocks, the swimmer |
| `courts.py` | The racket and court scenes, laid out in metres |
| `ball_games.py` | Basketball, football and golf, laid out in metres |
| `court_figures.py` | The players of the racket sports, their rackets, bats and shuttle |
| `gen_family_kt.py` | Writes `SportArtFamilyData.kt` (each distinct environment and foreground once, joined by the app; also those of all sports on land in the places of `places.py`), then writes what the three files share once |
| `preview_places.py` | Every sport in the places that it has (`previews/places-*`) |
| `preview_families.py` | Every family sport in every distinct setting (`previews/family-<family>-{light,dark}`) |

Run the three writers in this order, always all three, and commit the three files together: the last one moves what the files share into
the first file that has it, and stops when a file is not fresh.

    python3 gen_kt.py && python3 gen_local_kt.py && python3 gen_family_kt.py && python3 preview_settings.py previews \
        && python3 preview_sports.py previews && python3 preview_families.py previews && python3 preview_places.py previews

The sheets are half as large as they are drawn and in WebP (`save_sheet` in `out.py`), because each change of a scene writes them anew.

Never edit the generated Kotlin files by hand; change the generator and run it again.

**Shapes are written once.** A layer in the generated files is a place, a shape and its paints: `L(x, y, shape, …)`. The shape is
the outline as steps from point to point, so it is the same text wherever it stands. A shape that several layers draw,
in any scene, setting or file, becomes one constant `P_…` that they all name, and a layer that returns with the same place and paint becomes one
function `l_…` (`share` in `out.py`). To keep the files small, draw a
figure, palm or tree that returns with the same size and seed, and move it by whole tenths of a unit; a new size or seed is a new shape.

**Outlines are curves.** The data holds points; the app and the previews join them by curves (`curved` in `out.py`, `SceneOutline.kt`), at each point
in the direction of the circle through it and its neighbours. So a circle of a few points is round. A turn of more than 40 degrees is a corner, and an edge
that a curve would leave by more than 0.2 units (0.6 in the landscape) is straight: an arm, a line of a court, a ridge. `SceneOutlineTest` checks the sun, the moon and
the waves. The data holds whole tenths, and that rounding dents a small circle with many points: `disc` and `arc` in `art.py` take few points that lie close to the
grid, painted `with sc.exactly()`.

## Lights

Every shape has a paint under the low sun ('light'), the high sun ('day') and the moon ('dark'); without a paint of its own the day takes that of the low sun. What is
painted in `with sc.only('dark')` is there at night only, `only('light', 'day')` under both suns, and so on (`docs/ux-art.md` §7.7).

### Day

The day costs little data: only the sky, the water, the sun and what a person rides or wears have a paint of their own (`PAL['day']`, `settings.DAY`). Rules, checked by
`check_lights` in `sky.py`, `DaySceneTest` and `SceneReadableTest`:

- the high sun stands over the place of the low one, whole over every hill, and its reflection straight under it;
- each cloud is a part of its own (`Cloud`), so that the image can move it to free sky; `sky.CLOUDS` has four groups of them, which `Scene.sky_key` picks from;
- gear is painted with `sc.gear` or `sc.piece`, which give it a dark contour by day (`art.outlined`). The app and the previews draw it as a line, so it needs no shape.
  A rope or a chain is too thin for one: `sc.cord` paints it dark;
- figure and contours keep 3:1 to what is behind them, so a colour of the ground or the water has a luminance of about 0.2 or more by day;
- shadows are short: `snow.add_cast` paints a long one for the low sun and the moon and a short one for the day.

### Night

Rules, checked by `check_lights` in `sky.py`, `NightSceneTest` and `SceneReadableTest`:

- no sun at night, and no moon, star or lamp by day;
- the moon stands over the place of the sun (`sun_x`), from which the scene is lit, and its reflection straight under it;
- the stars lie right behind the lights of the sky, so that everything on the land and the sea covers them, and never in the top row, which is stretched
  behind the text;
- figure and gear keep 3:1 to what is behind them. A new night colour for the ground has a luminance of about 0.1 or less, one behind a rider too.

A lamp is a part of its own kind (`lamps.street_lamp`, `lamps.floodlight`): its post and head have to be whole, its light may run out of the picture. A beam
(`lamps.headlamp`, `lamps.beam`) is painted before the figure, so that it never lies on it; a `spare` headlamp is shown only in an image without the moon and a
lamp (the preview sheets show every part). Soft light is a radial paint (`rad` in `art.py`), which may be a turned oval, not a stack of circles. A cone is dark before its shape ends (`lamps.cone`), so it
has no visible edge.

## Figure rules

Every figure (share scenes, water-sport icons) follows these:

- **Board orientation:** the nose points where the rider travels; fins sit under the tail, never the nose.
  Twin-tips (wakeboard, kiteboard) are symmetric with bindings or straps and have fins at both ends.
- **Scale:** equipment relative to a 1.8 m person: a wake boat is about 3.5 rider heights long (drawn
  smaller, as it is farther away), a kite is much larger than the rider and high on long lines, a windsurf mast is about
  twice the rider's height, a SUP board 1.85 and its paddle about 1.2 rider heights, a water ski about one, a kiteboard
  or wakeboard 0.8, a foil mast half a rider height, a road-bike wheel about 0.37 rider heights.
- **Outlines:** people, gear and props keep a finer outline than the landscape, the water and its foam (`FINE` and `COARSE` in `art.py`).
- **People** are one-colour silhouettes in the scene ink, posed by joints with two-bone IK so limbs
  always connect; no faces or detail. Limbs are tapered capsules, wide at the body and narrow at the hands and feet,
  and a closing pass rounds the joints, so the outline has no lumps. Shoes, a cap, a helmet, a rucksack or a vest may take
  an accent colour: they tell the sport and keep the feet readable in a small picture.
- **Shadow:** a figure on the ground (runner, walker, hiker, cyclist, skater) casts a small flat ellipse under it in a fixed
  deep blue (`Scene.shadow`), part of the core.
- **Feet:** the soles that carry a figure stand on the road, path or track, at least 2 units inside its edges, so clear of the
  kerb and the snow bank (`check_feet` in `art.py`): both of a walker and a hiker, only the back toe of a runner.
  `RunnerFeetTest` checks the generated scenes.
- **Stride** (`check_stride` in `land_figures.py`): a runner is at toe-off. The back leg is almost straight (at most 15 degrees
  bent), the front thigh lifted 45 to 60 degrees with the foot clear of the ground, the elbows bent about 90 degrees, the arms
  opposite to the legs. Both feet on the ground would be a lunge.
- **Road:** the light road is a mid grey and the light paving a pale stone (`road`, `paving`), so the ink keeps at least 3:1 on
  them in every setting (`LocalSceneArtTest`).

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
| Pool swim | The body of the open-water swimmer with cap and goggles and no float, a high elbow over the head, foam at the kick |
| Run, trail run, track, treadmill | Toe-off: see Stride; a 9° forward lean. On a trail with a small vest and a cap, running into the picture |
| Walk | Heel strike: the front leg straight on its heel, the back foot rolling over the toe, the arms swinging opposite to the legs |
| Hike | Up a slope of 12°, the front foot higher on the path, a rucksack, two poles, one planted ahead and one behind, each in a hand that shows; the shadow climbs with the path |
| Skateboard | Rolling sideways, a short foot across the deck over each truck, the hips over its middle, the knees bent 35 to 65 degrees towards nose and tail, shoulders turned, arms out |
| Scooter | Upright behind a tall handlebar, one foot on the deck, the other straight behind the wheel with its toe just off the ground, a helmet |
| Inline skating | Low over the bent gliding leg, whose four wheels all stand on the ground; the other leg stretched behind, its skate leaving the ground; cuffed boots |
| Cycling | Real geometry; a seated rider with the hands on the hoods, on the mountain bike standing with the hips back; a short neck in line with the back, a helmet that is lower at the back, shoes on the pedals, the chain on the visible right side |
| Alpine ski | A carved turn: both skis parallel on their edges, the legs inclined 18 to 40 degrees into it, the outer one straighter, the hands wide with a pole in each, low spray behind the tails |
| Snowboard | Sideways, a foot in each binding, the knees bent 45 to 100 degrees, the hips low, the head to the nose, the board on its edge |
| Ski touring | Skis flat on the slope with skins, the toes in their pins, the back heel up, a long stride, a rucksack |
| Cross-country classic | The front knee over the gliding ski; the back leg stretched, its ski turning on the tip so that the tail lifts; one pole planted, one swung back |
| Cross-country skate | The two skis make a V with the tails close; the weight on the gliding ski, both poles pushing, the hands at face height |
| Snowshoe | A wide stride, shoes 0.35 of the height long, the tail of the front one dragging, large baskets |
| Ice skate | Low over the gliding knee, the push leg stretched with its blade on the edge, slim boots with a longer blade |
| Indoor rowing | The end of the drive: the legs nearly straight, a slight lay-back, the handle at the lower ribs and the elbow behind the back, a straight chain to the flywheel in front, the seat on its rail |
| Strength | A deadlift at lockout from the front: upright, arms and knees straight, the bar over the middle of the flat feet, full-size plates 0.25 of the height across |
| Cardio | Skipping rope on a mat, the chest to the viewer: one knee high, the other foot on its ball, the rope over the head |
| Tennis | The trophy pose of a serve behind the baseline: the free arm up to the ball, the racket arm bent behind the head, knees bent |
| Padel | A low forehand between the glass and the service line, a solid racket with holes |
| Pickleball | A dink, low on both knees behind the kitchen line, a solid paddle and a holed ball |
| Badminton | A jump smash, the arm stretched up, the shuttle ahead, cork first |
| Table tennis | Over bent knees at the end of the table, the bat in front above the table |
| Squash | A lunge: the front knee over the foot, the back leg stretched, the racket low in front |
| Rowing | The end of the drive, the back to the bow: the legs down, a lay-back of 10 to 15 degrees, the handles at the lower ribs with one bent elbow past the back, the oars through rowlocks 1.6 m apart on two stays each, both blades in the water behind them |
| Kayak | Low in a closed deck with hatches and a dark spray deck around the waist, a paddle of 2.15 to 2.3 m: the near blade buried beside the feet, the upper hand in front of the forehead and clear of the face, the lower arm nearly straight |
| Sailing | Hiking on the windward side: the feet under the strap, the knees over the edge, the trunk out over the water, sheet and tiller in the hands; the boat heels, the boom and the jib lie to the other side, the wake starts at the stern |
| Elliptical | Upright, both feet flat on the pedals, the knees never locked; the hand of the front foot is the back one; the machine is darker than the person at night |
| Stairs | A foot on each of two steps in a row, the whole sole on the step, the front knee at least 20 degrees more bent, a slight lean, the hands light on the grips |
| Yoga | The second warrior: the front knee over the ankle and bent 65 to 90 degrees, the back leg straight, the trunk upright, the arms level in one line |
| Pilates | The teaser: balanced behind the seat bones, trunk and legs straight in a V, the toes pointed, the arms along the legs |
| Climbing | Seen from behind: each hand and foot on a hold, the low leg straight, the other foot high with the knee turned out, one arm reaching, the hips between the feet |
| Basketball | The top of a jump shot: off the floor, a waist and two legs, the ball over the forehead, the shooting hand under it and the guide hand at its side, both elbows bent |
| Football | The backswing: the standing foot flat right beside the ball with a soft knee, the kicking leg far back with a bent knee, the arms out for balance |
| Golf | The finish: the weight on the straight front leg, the back foot on its toes, the hips pushed to the target, both forearms high in front of the head, the club down behind the back |

`preview_sports.py` renders every sport's scene with its figure (`previews/sports-*`) to check these.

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
same place in each (`shore_at`). Its water is `flat` for the towed sports, `calm` or `chop` for the others. What is under
water is painted whole and then covered by a thin layer of water (`veil`).

## Land scenes

Every land scene is built for all six settings from the same figure at the same place (`kt_core` checks it).

- **Run road:** inland a quiet road without a centre line comes in from the left foreground and bends away on the right
  (`run_road` in `land.py`), so the side-on runner, facing right, runs along it. By the sea he runs on a promenade parallel to
  the water. No road ends in the sea. The scene does not mirror in right-to-left languages.
- **Shore:** deep blue at the horizon, turquoise over the sand bank, pale at the beach, a line of foam and a strip of wet sand.
  A verge or a low wall lies between a road and the beach.
- **Palms:** a slender curved trunk with a swollen base and long, feathered, drooping fronds, two to three times as tall as the
  figure in a post, in uneven groups. The trunk and the heart of the crown have to be whole; the fronds, which end in a thin point, may leave the picture.
  Crowns do not merge: `props.palms` checks a group, and `shareScenePlacement` leaves out a palm that would cover another.
- **Nothing floats:** what stands on the horizon goes down behind the land in front of it. `check_standing` in `art.py` fails
  generation when the sky shows under the sun, wherever the share image may put it.
- **Light:** a scene knows where its sun and its moon stand (`sun_x`), and trees, rocks and peaks are dark on the other side
  (`props.lit`). The hills and peaks leave a gap for the sun (`PASS`). `ShareScenePlacementTest` checks that the sun stays
  on its side of the figure in an image without a map.
- **Mountains:** snow caps and a summit flag only in the mountains and in winter; a rounded forested ridge in the tropics, hills
  in the countryside, a headland that slopes into the water on a coast, bare rock behind the dunes in the desert. A summit near
  the figure lies at y 74 or below, so that a post shows it whole (`settings.peaks`).
- **Foam** lies along the waterline and never climbs the rock (`settings.foam_line`).
- **Footprints** only on sand and snow; elsewhere there is a path.

## Places

The city, the forest and the park (`docs/ux-art.md` §7.8) are settings of their own: `sc.place` names the place and `sc.snowy`, `sc.bare` and `sc.cold` the season.

- `places.env` paints one environment for all sports of a place, down to the bottom row: what a sport adds is its foreground. The trees at the side stand at the
  same spots for all sports (`land.beside_both`), so that the data has them once.
- The sky is free over `settings.PASS`, where the sun and the moon stand: low buildings in the city, far small trees in the forest and the park.
- No near trunk stands behind a figure (`TRUNKS`), and what is far is pale by day and dark at night, so that the ink keeps 3:1 on it.
- **Beside a skyline** the lights of the sky stand whole in a gap, `BESIDE_TOWERS` away from the high buildings (`Scene.gaps`, `light_spans`). The buildings under the street
  lamps are low, and the skyline is open where the kayaker raises a blade.
- **In a park** a tree or a bench stands on grass only: `on_grass` gives each the places where its foot is clear of the pond and the bridge, and the image keeps
  it there (`ShareScenePlacementTest`). The pond has ripples on open water only: under snow it is frozen.
- The skyline is a row of plain blocks, gables and steps from a random seed: no known building, no sign and no letters.
- The far shore of a water sport is the skyline or the forest of the same drawing (`places.shore`).
- `places.SPORTS` and `places.IN_SNOW` say which sports have which places; a new sport on land or water gets its line there.

## Snow scenes

Generation fails when one of these rules is broken:

- a boot is fixed to its ski at the toe, so the heel may be above the ski but never below it (`on_ski`);
- a pole that is planted reaches the snow with the length of its sport (`POLE`, `planted`): 0.68 of the height downhill, 0.72 for
  touring, 0.83 (the armpit) for the classic stride, 0.90 (the mouth) for skating;
- the back ski of the classic stride lifts its tail by 4 to 16 degrees, and the skis of a skating skier make a V;
- a snowshoe is 0.32 to 0.40 of the height long, and the prints have the size of the shoes;
- the gliding skate stands on the ice and the pushing one above it, and the reflection begins at the standing blade;
- the toes of a snowboarder point to the nose and to the tail, and each highback stands behind its heel;
- a carved track runs into the tail of its ski or board, in the same direction;
- in the forest and the park the trees and the bench stand on the snow bank, clear of the ice, and no crack
  in the ice runs over the swept snow (`check_bank`);
- a shadow is whole above the scene's bottom row (`snow.cast`);
- small wheels never stand in a scene with lying snow (`path_env` in `families.py`, `LocalSceneArtTest`).

The sun of the winter is low: in the snow and in the bare winter everybody casts a long blue shadow away from it, towards the viewer
(`snow.cast`, `land.stand`). It is not part of the core. The hat and the mittens of the land scenes cover the head and the hands, so
the core stays the same in every setting (`land.warm`).

Snow lies on top of the boughs, and a mound that fades into the ground has buried the trunk; trees cast the same kind of shadow as
people (`snow.grove`), painted after the road on which it falls; spruces stand in uneven groups. Peaks are white from the summit to the foot,
blue on the side away from the sun, with bands of dark rock under the ridges.

## Halls and courts

A court is laid out in metres (`courts.Court`) and seen through a camera (`view.View`), so lines, net, walls and lane ropes have the
size and place that the rules of the sport give them, and everything runs to one horizon. Generation fails when one of these rules is broken:

- the server stands behind the baseline, the pickleball player behind the kitchen line, the padel player between the glass and the
  service line, which is 3 m from the glass and 6.95 m from the net (`check_behind`);
- the net of tennis is lower in the middle, and the mesh of the badminton net (0.76 m) hangs clear of the floor;
- a ball is at most 2.2 times its true size and never on one of the small trees;
- a table has four legs that all show;
- the walls of the squash court run out of the picture or end under a ceiling that covers its whole width, and its boards and lines end at
  the foot of the glass right wall, which runs through the picture;
- the bar of the lifter is over the middle of the feet, the elbows and knees are straight and the plates have their true size;
- the rower's knees are nearly straight, the handle is at the lower ribs, the chain level, the elbow behind the back and the seat on the rail;
- the discs of a lane rope lie close together, the ripples lie on the water only, and the end of the pool does not stop in the picture;
- the ink of the figure keeps 3:1 on every wall and floor it stands before, by day and at night (`halls.check_ink`);
- the ring of basketball hangs at 3.05 m, 4.225 m from the free-throw line, and the goal of football is 7.32 × 2.44 m;
- the pedals and steps of the machines carry both soles, and the climber hangs clear of the mat.

**Rooms:** warm walls and a blue-grey floor in the gym, pale walls and light wood in the hall. The large windows show the sky of the
light and a few trees, never the sea; at night the lamps between them shine. All rooms have their windows at the same places, so the
shapes are written once. An indoor scene is an `IndoorScene`: the same shapes and colours in every setting.

**Outdoor courts** lie behind a clipped hedge, with the trees or palms of the setting behind it, and their surround runs down to the
bottom of the picture instead of sand. Clay for tennis, blue turf and a glass corner for padel, a purple kitchen on a teal court for
pickleball tell them apart. In winter they are in the hall; the hedge of the football pitch, which stays outside, has a dull green then, like the grass.

## Core and parts

The share image moves the sun and the props of a scene, so each scene says what is what (`docs/ux-art.md` §7.6):

- `sc.figure`, `sc.mark(…, group=…)` and `sc.mark_line` add to the **core**, which is always whole: every person and all gear,
  splashes and shadows included. The core is the same in every setting, except for a sport with a scene of its own on inland water (`INLAND` in
  `water_shore.py`); `kt_core` in `out.py` fails generation otherwise.
- `with sc.part(kind, …):` makes one **part** of all that is painted inside: `Lamp`, `Headlamp`, `Prop`, `Landmark`, `Scenery` or `Window`. A new
  palm, tree, buoy or building is always a part, and stands on ground that is level enough to move sideways; on a slope it
  is `Scenery`, which stays.
- `sc.sky_light` and `sc.reflected` mark the suns and the moon and their reflections; `sky.clouds` makes the clouds.
- What is neither is background (sky, sea, ground, road, court, mountains) and has to look right cut at any place.

## Bottom-row rule

The share image repeats the scene's bottom row (y 215.5 to 216) down to the image's bottom edge
(`SportArtBackdrop`). A layer either stays above that row or covers it across the whole width (`X0` to `X1`), such
as the ground or the sea; a road, path or trail that ends in the row would continue below the scene as a column with
a corner. The run road, the paths and the singletrack stay at y 212 or above. `check_bottom_row` in `art.py`
fails generation when a layer breaks the rule; `ShareSceneBottomRowRenderTest` checks the rendered share image.
