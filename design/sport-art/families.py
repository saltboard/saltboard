# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""Scene families beyond the first sports (docs/ux-art.md §8): the board family and more running and cycling scenes are here, the
snow sports in winter.py, the racket and court sports in courts.py, the other ball games in ball_games.py, the gym in gym.py,
machines.py and mats.py, the climbing wall in climbing.py and the pool in pool.py. `FAMILY` lists them all.

A family scene is built for every scene setting (`APP_SETTINGS`, the tropical default first) from shared parts: an
environment (sky, backdrop, ground, side props) and a foreground (the subject: the figure, its equipment and what it
stands on). `FamScene.foreground()` marks where the foreground starts, so the generator (gen_family_kt.py) can store
each distinct environment and foreground once and the app joins them (SportArtFamilyData.kt).

- Snow sports always get snow: they look the same in every setting but the tropical one, Surf mode's twist (winter.py).
- Land sports (skate, inline, scooter, outdoor courts, football, golf, track, gravel, MTB) take the setting's environment (settings.py).
- Indoor sports (the gym, the climbing wall, the pool, badminton, table tennis, squash) look the same everywhere.
"""
import math
import random

from shapely.geometry import Point, Polygon, box
from shapely.ops import unary_union

import props
import settings
from art import VH, X0, X1, lin, solid, stroke
from ball_games import BALL_GAMES
from bikes import bike_shadow, gravel_bike, mtb, turned
from climbing import CLIMBING
from courts import RACKET
from family_scene import FamScene, beside_land, land_env
from figures import ground_shadow
from gym import GYM_SCENES
from land import BY_THE_SEA, add_person, add_shoes, promenade, ride, stand, warm
from lamps import floodlight, headlamp, street_lamp
from land_figures import inline_skater, runner, scooter_rider, skateboarder
from machines import MACHINES
from mats import MAT_SCENES
from pool import pool as pool_swim
from settings import fill_below, line
from winter import SNOW

PATH_Y = 184  # where the wheels touch the promenade


def on_wheels(name, k):
    """A scene of the skate, inline or scooter path. Small wheels roll on clear ground only, so in winter it lies under bare
    trees without snow."""
    return FamScene(name, k, settings.clear(k))


def path_env(sc):
    """The paved path of the skate, inline and scooter scenes: a promenade above the beach, a park path inland."""
    land_env(sc)
    assert not sc.snowy, '%s: small wheels need clear ground, not snow' % sc.name
    if sc.setting in BY_THE_SEA:
        promenade(sc, 170, 193)
        return
    if sc.place == 'forest':
        sc.addp(box(X0, 170, X1, 193), 'road')
        sc.addp(unary_union([box(X0, 170, X1, 171), box(X0, 192, X1, 193)]), 'deck', 0.45, 0.2)
        return
    sc.addp(box(X0, 170, X1, 193), 'paving')
    sc.addp(unary_union([box(X0, 170, X1, 171.2), box(X0, 191.8, X1, 193)]), 'kerb')
    joints = [Polygon([(x + (300 - x) * 0.18, 171), (x + (300 - x) * 0.18 + 0.7, 171), (x + 0.9, 192), (x, 192)])
              for x in range(X0 - 60, X1 + 60, 52)]
    sc.addp(unary_union(joints), 'stone', 0.45, 0.6)
    if sc.cold:
        beside_land(sc)


def path_lamps(sc):
    """The lamps along the paved path at night; a forest has none."""
    if sc.place == 'forest':
        return
    for x in (366,) if sc.place else (240, 366):
        street_lamp(sc, x, 172)


# ------------------------------------------------------------------ board family (land)
def skate(k):
    sc = on_wheels('Skateboarding: a skater rolling along the promenade, low with the arms out', k)
    path_env(sc)
    sc.foreground()
    path_lamps(sc)
    body, deck, wheels = skateboarder(300, PATH_Y, 52)
    stand(sc, ground_shadow(300, PATH_Y + 0.2, 17, 1.6), (300, PATH_Y), body.shape, deck, wheels)
    with headlamp(sc, body, 52, PATH_Y, spare=True):
        sc.gear(wheels, 'ink')
        sc.figure(body.shape)
        sc.gear(deck, 'accent')
        warm(sc, body, 52, 6, 'accent')
    return sc


def inline(k):
    sc = on_wheels('Inline skating: a skater pushing off along the promenade', k)
    path_env(sc)
    sc.foreground()
    path_lamps(sc)
    body, boots, wheels = inline_skater(300, PATH_Y, 50)
    stand(sc, ground_shadow(299, PATH_Y + 0.4, 21, 1.7), (299, PATH_Y), body.shape, boots)
    with headlamp(sc, body, 50, PATH_Y, spare=sc.place != 'forest'):
        sc.figure(body.shape)
        sc.gear(boots, 'accent3')
        sc.gear(wheels, 'ink')
        warm(sc, body, 50, 14, 'accent3')
    return sc


def scooter(k):
    sc = on_wheels('Scooter: a rider kicking a scooter along the promenade', k)
    path_env(sc)
    sc.foreground()
    path_lamps(sc)
    body, frame, wheels, lid = scooter_rider(300, PATH_Y, 49)
    stand(sc, ground_shadow(302, PATH_Y + 0.2, 21, 1.6), (302, PATH_Y), body.shape, frame, wheels)
    with headlamp(sc, body, 49, PATH_Y, spare=True):
        sc.gear(frame, 'accent2')
        sc.figure(body.shape)
        sc.gear(wheels, 'ink')
        sc.gear(lid, 'accent2')
        warm(sc, body, 49, 0, 'accent2', hat=False)
    return sc


BOARD = {'skate': skate, 'inline': inline, 'scooter': scooter}


# ------------------------------------------------------------------ running and cycling
def track(k):
    sc = FamScene('Track running: a runner in lane on the tartan of a stadium track', k)
    land_env(sc)
    sc.foreground()
    # infield grass and the track in its warm tartan with white lane lines
    if sc.snowy:
        # The snow stays on the infield; the track is swept, with a bank along its edge.
        sc.addp(fill_below(line(163.6, 0.9, 74, 0.4)), 'snow')
    else:
        sc.add(box(X0, 164.5 if sc.place == 'park' else 156, X1, 168), solid('#6DB27A'), solid('#2C5238'))  # below the pond of a park
    tartan = box(X0, 166, X1, VH + 2)
    sc.add(tartan, lin(0, 166, 0, VH, (0, '#D8673F', 1), (1, '#B9502F', 1)),
           lin(0, 166, 0, VH, (0, '#65342D', 1), (1, '#4E2926', 1)))
    sc.add(unary_union([stroke([(X0, y), (X1, y)], 0.7 + 0.12 * i) for i, y in enumerate((167, 175, 185, 197, 211))]),
           solid('#FFFFFF', 0.9), solid('#FFFFFF', 0.6))
    if sc.snowy:
        beside_land(sc)
    for x, to in ((214, 1), (386, -1)):
        floodlight(sc, x, 165, 92, to)
    f = runner(300, 192.5, 46)
    with headlamp(sc, f.body, 46, 192.5, spare=True):
        add_person(sc, f, tartan, f.body.shoes[1:])
        add_shoes(sc, f, 'accent2')
        warm(sc, f.body, 46, 6, 'accent2')
    return sc


MTB_ANGLE = 9
MTB_LOW = 204.5  # the lowest centre line of the singletrack: its edges stay above the scene's bottom row


def mtb_y(x):
    """The singletrack's centre line at x: falling to the right at MTB_ANGLE, eased off smoothly at both ends, so that it
    never passes MTB_LOW and never climbs over the horizon."""
    y = 178 + (x - 300) * math.tan(math.radians(MTB_ANGLE))
    low, high = MTB_LOW - 6, 162
    if y > low:
        return MTB_LOW - 6 * math.exp(-(y - low) / 6)
    return y if y >= high else high - 6 * (1 - math.exp((y - high) / 6))


def mtb_ride(k):
    sc = FamScene('Mountain biking: a rider in the attack position on a rocky singletrack', k)
    settings.env(sc, 146)
    side = 190 if sc.sun_x >= 300 else 372
    if not sc.snowy:
        props.beside(sc, side, 158)
    sc.foreground()
    # The hillside that the singletrack crosses, then the track itself: a dirt ribbon that falls gently to the right.
    trail = [(x, mtb_y(x)) for x in range(X0, X1 + 1, 6)]
    slope = 'verge' if k in BY_THE_SEA else 'ground2'
    sc.addp(fill_below([(x, y - 9 - 1.2 * math.sin(x / 13)) for x, y in trail]), slope)
    sc.addp(stroke(trail, 13), 'path')
    sc.addp(stroke([(x, y + 5.6) for x, y in trail], 1.8), 'stone2', 0.5, 0.6)
    props.stones(sc, [(x, mtb_y(x) + dy, r) for x, dy, r in ((188, -6, 4.0), (197, -5, 2.4), (214, 6, 2.6), (356, 7, 4.4), (366, 8, 2.6),
                                                            (398, -6, 3.0), (150, 6, 3.4), (440, 6, 3.4))])
    if sc.snowy:
        props.beside(sc, side, 158)
    rx = 262
    gy = mtb_y(rx) + 1.5
    b = turned(mtb(rx, gy, 13.6), MTB_ANGLE, (rx, gy))
    ride(sc, b, turned({'shadow': bike_shadow(rx, gy, 13.6, wheel=0.74, base=1.2)}, MTB_ANGLE, (rx, gy))['shadow'], 'accent3',
         fall=math.tan(math.radians(MTB_ANGLE)))
    return sc


def gravel(k):
    sc = FamScene('Gravel riding: a gravel bike on a dirt road', k)
    land_env(sc)
    sc.foreground()
    road = box(X0, 170, X1, 189)
    sc.addp(road, 'path')
    r = random.Random(5)
    # Two pale wheel tracks, and loose stones between and beside them, never on a tyre.
    sc.addp(unary_union([fill_below(line(y, 0.5, 120, y)).difference(fill_below(line(y + 3.4, 0.5, 90, y))) for y in (173, 181.4)]),
            'kerb', 0.22, 0.1)
    loose = [Point(r.uniform(*settings.SEEN), r.uniform(171, 188)).buffer(r.uniform(0.5, 1.1), quad_segs=1) for _ in range(130)]
    sc.addp(unary_union([p for p in loose if not (258 < p.centroid.x < 340 and p.centroid.y < 184)]), 'stone2', 0.75, 0.8)
    if not sc.snowy and k != 'desert':
        blades = [Polygon([(x + d, 190.5), (x + d * 1.8, 190.5 - up), (x + d + 1.6, 190.5)])
                  for x, up in ((x + r.uniform(-9, 9), r.uniform(3, 6)) for x in range(*settings.SEEN, 26)) for d in (-2.0, 0.0, 2.0)]
        sc.addp(unary_union(blades), 'verge' if k in BY_THE_SEA else 'ground2')
    if sc.snowy:
        beside_land(sc)
    ride(sc, gravel_bike(276, 183, 15.4), bike_shadow(276, 183, 15.4), 'accent2')
    return sc


RUN_BIKE = {'track': track, 'mtb': mtb_ride, 'gravel': gravel}
INDOOR = {**GYM_SCENES, 'pool': pool_swim, **MACHINES, **MAT_SCENES, **CLIMBING}

# Every family scene: key -> (Kotlin motif name, family, scene function).
FAMILY = {}
for _k, _f in SNOW.items():
    FAMILY[_k] = ('winter', _f)
for _k, _f in BOARD.items():
    FAMILY[_k] = ('board', _f)
for _k, _f in RACKET.items():
    FAMILY[_k] = ('racket', _f)
for _k, _f in BALL_GAMES.items():
    FAMILY[_k] = ('ball', _f)
for _k, _f in RUN_BIKE.items():
    FAMILY[_k] = ('run_bike', _f)
for _k, _f in INDOOR.items():
    FAMILY[_k] = ('indoor', _f)

MOTIF = {'alpine_ski': 'AlpineSki', 'snowboard': 'Snowboard', 'ski_touring': 'SkiTouring', 'xc_ski': 'XcClassic',
         'xc_skate': 'XcSkate', 'snowshoe': 'Snowshoe', 'ice_skate': 'IceSkate', 'skate': 'Skateboard',
         'inline': 'InlineSkate', 'scooter': 'Scooter', 'tennis': 'Tennis', 'padel': 'Padel',
         'pickleball': 'Pickleball', 'badminton': 'Badminton', 'table_tennis': 'TableTennis', 'squash': 'Squash',
         'track': 'Track', 'treadmill': 'Treadmill', 'mtb': 'Mtb', 'gravel': 'Gravel', 'indoor_bike': 'IndoorBike',
         'rowing': 'Rowing', 'cardio': 'Cardio', 'strength': 'Strength', 'pool': 'PoolSwim',
         'elliptical': 'Elliptical', 'stairs': 'Stairs', 'yoga': 'Yoga', 'pilates': 'Pilates', 'climbing': 'Climbing',
         'basketball': 'Basketball', 'football': 'Football', 'golf': 'Golf'}
