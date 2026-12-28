# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""The tropical scene of every sport; those on open water are in water.py."""
import math
from shapely.geometry import Polygon, Point, box, LineString
from shapely.ops import unary_union
from shapely import affinity
from art import *
from figures import swimmer, walker, hiker, road_bike, bike_shadow
from runner import add_runner
from water import WATER_SCENES

L_, D_ = PAL['light'], PAL['dark']

PALM_MIN_SCALE = 0.7  # the smallest a palm or another side prop is drawn in the share image


def add_rider(sc, g):
    """A rider silhouette (figures.py) in the scene's ink: calm, one colour, no face or detail. Part of the core."""
    sc.figure(g)


def spray(cx, cy, dirx=-1, n=7, spread=26, size=1.0, rise=14, seed=0):
    """Droplets thrown back from a board edge."""
    import random
    r = random.Random(seed)
    g = []
    for i in range(n):
        t = (i + 0.5) / n
        x = cx + dirx * t * spread + r.uniform(-2, 2)
        y = cy - math.sin(t * math.pi * 0.9) * rise + r.uniform(-2, 2)
        g.append(Point(x, y).buffer((1.9 - 1.2 * t) * size, quad_segs=8))
    return unary_union(g)


# ------------------------------------------------------------------ scenes

def ground(sc, y=150, key='sand'):
    sc.add(box(X0, y, X1, VH + 2), lin(0, y, 0, VH, *L_[key]), lin(0, y, 0, VH, *D_[key]))


def hills(sc, rows):
    for key, y, amp, lam, ph in rows:
        pts = [(x, y - amp * (0.5 + 0.5 * math.sin(2 * math.pi * x / lam + ph)) ** 1.6) for x in range(X0, X1 + 1, 4)]
        sc.addp(Polygon(pts + [(X1, VH + 2), (X0, VH + 2)]), key)


def palm(sc, x, y, s=1.0, lean=8):
    with sc.part('Prop', min_scale=PALM_MIN_SCALE):
        _palm(sc, x, y, s, lean)


def _palm(sc, x, y, s, lean):
    top = (x + lean * s * 2.2, y - 64 * s)
    trunk = unary_union([stroke([(x + lean * s * 2.2 * t ** 1.5, y - 64 * s * t), (x + lean * s * 2.2 * (t + 0.1) ** 1.5, y - 64 * s * (t + 0.1))],
                               (5.5 - 2.5 * t) * s) for t in [i / 10 for i in range(10)]])
    sc.addp(trunk, 'trunk')
    fronds = []
    for a, ln, droop in ((160, 40, 14), (130, 34, 10), (95, 26, 4), (55, 34, 10), (20, 40, 14), (-10, 30, 16)):
        r = math.radians(a)
        pts = []
        for i in range(13):
            t = i / 12
            pts.append((top[0] + math.cos(r) * ln * s * t, top[1] - math.sin(r) * ln * s * t + droop * s * t * t))
        fronds.append(unary_union([stroke(pts[i:i + 2], (6.5 * math.sin(math.pi * (0.15 + 0.85 * i / 12)) + 1) * s) for i in range(12)]))
    sc.addp(unary_union(fronds), 'palm')
    sc.addp(unary_union([Point(top[0] + dx * s, top[1] + 3 * s).buffer(2.6 * s) for dx in (-3, 2)]), 'trunk')


def run():
    sc = Scene('Run: a coastal road bending away to the sunset, palms along the side')
    add_sky_sea(sc, sun_x=RUN_SUN_X, sun_r=28)
    ground(sc, 136)
    sc.addp(stroke([(X0, 136), (X1, 136)], 2.0), 'foam', 0.9, 0.7)
    road = run_road(sc)
    palm(sc, 128, 178, 1.0, lean=-8)
    palm(sc, 372, 152, 0.75, lean=8)
    add_runner(sc, road, *RUN_RUNNER)
    return sc


# The trail runner, facing left down the path: feet (x, y), height, facing. He stands where the path is flat enough for
# both feet to be clear of its edges (`art.check_feet`).
TRAIL_RUNNER = (246, 198.5, 40, -1)


def trail_path():
    """The trail-run path: an S winding down from the hills to y 196, then a tail out through the left edge at y 205,
    at most 12 wide, so it stays above the scene's bottom row (check_bottom_row)."""
    n = 40
    t0 = 0.76
    pts = [(300 + 70 * math.sin(t * 5.2) * (t ** 0.8), 132 + 84 * t) for t in [t0 * i / n for i in range(n + 1)]]
    (ax, ay), (bx, by) = pts[-2], pts[-1]
    ln = math.hypot(bx - ax, by - ay)
    c1 = (bx + 22 * (bx - ax) / ln, by + 22 * (by - ay) / ln)
    tail = []
    for i in range(1, 13):
        u = i / 12
        a, b, c, d = (1 - u) ** 3, 3 * u * (1 - u) ** 2, 3 * u * u * (1 - u), u ** 3
        tail.append((a * bx + b * c1[0] + c * 160 + d * 110, a * by + b * c1[1] + c * 205 + d * 205))
    pts += tail + [(X0, 205)]
    m = len(pts) - 1
    return unary_union([stroke(pts[i:i + 2], min(1.2 + 16 * (t0 * i / n) ** 1.4, 12)) for i in range(m)])


def trail():
    sc = Scene('Trail run: a dirt trail winding over green hills')
    add_sky_sea(sc, sun_x=440, sun_r=26, glint=False)
    hills(sc, [('hill1', 136, 22, 230, 0.2), ('hill2', 168, 26, 300, 2.4), ('hill3', 200, 20, 260, 4.1)])
    path = trail_path()
    sc.addp(path, 'path')
    add_runner(sc, path, *TRAIL_RUNNER)
    return sc


def walk():
    sc = Scene('Walk: a beach path along the water with a palm')
    add_sky_sea(sc, sun_x=458)
    add_swell(sc, rows=[('w1', 146, 2.0, 70, 0.3)])
    sc.add(Polygon(wave_pts(166, 3, 160, 0.5) + [(X1, VH + 2), (X0, VH + 2)]), lin(0, 160, 0, VH, *L_['sand']), lin(0, 160, 0, VH, *D_['sand']))
    sc.addp(stroke(wave_pts(166, 3, 160, 0.5), 2.2), 'foam', 0.9, 0.7)
    # footprints across the sand
    prints = []
    for i in range(9):
        x = 200 + i * 26
        y = 196 - i * 2.2 + (4 if i % 2 else -2)
        prints.append(affinity.rotate(affinity.scale(Point(x, y).buffer(2.6, quad_segs=10), 1.7, 0.9), -6, origin=(x, y)))
    sc.addp(unary_union(prints), 'path', 0.7, 0.9)
    palm(sc, 150, 186, 1.1, lean=7)
    add_rider(sc, walker(422, 178, 44))
    return sc


def summit_flag(sc):
    """The flag on the summit of the hike scenes: left out where the pill or the edge would cover it."""
    with sc.part('Landmark'):
        sc.addp(stroke([(318, 64), (318, 50)], 1.6), 'ink', 0.9, 0.85)
        sc.addp(Polygon([(318.8, 50), (331, 54), (318.8, 58)]).buffer(0.6), 'accent')


HIKER = (326, 190, 42)  # the hiker's feet (x, y) and height, in every setting


def hike():
    sc = Scene('Hike: snow-capped peaks, a zigzag trail and a flag on the summit')
    add_sky_sea(sc, sun_x=212, sun_r=24, glint=False)
    peaks = [(120, 124), (210, 82), (262, 108), (318, 64), (392, 114), (450, 92), (540, 124)]
    mtn = Polygon([(X0, 126)] + peaks + [(X1, 126), (X1, VH + 2), (X0, VH + 2)])
    sc.addp(mtn, 'mtn')
    shade = Polygon([(318, 64), (392, 114), (340, 126), (300, 126)]).union(Polygon([(210, 82), (262, 108), (230, 126), (200, 126)]))
    sc.addp(shade.intersection(mtn), 'mtn2')
    caps = unary_union([Polygon([(318, 64), (332, 76), (324, 74), (316, 82), (308, 75), (302, 78)]),
                        Polygon([(210, 82), (222, 92), (214, 90), (208, 96), (200, 90)])]).buffer(0.8)
    sc.addp(caps, 'snow', 0.95, 0.9)
    summit_flag(sc)
    hills(sc, [('hill2', 168, 20, 280, 1.3), ('hill3', 200, 16, 240, 3.0)])
    zz = [(300, 210), (352, 194), (290, 182), (336, 170), (300, 160)]
    sc.addp(unary_union([stroke(zz[i:i + 2], 4.2 - i * 0.6) for i in range(4)]), 'path')
    body, pole = hiker(*HIKER, facing=-1)
    sc.addp(pole, 'ink', 0.9, 0.85)
    add_rider(sc, body)
    return sc


def pool():
    sc = Scene('Pool swim: lanes with float ropes under a sunset sky')
    add_sky_sea(sc, sun_x=458, glint=False)
    sc.addp(box(X0, HORIZON - 4, X1, HORIZON + 1), 'tile', 1.0, 1.0)
    sc.add(box(X0, HORIZON + 1, X1, VH + 2), lin(0, HORIZON, 0, VH, (0, L_['w1'], 1), (1, L_['w3'], 1)),
           lin(0, HORIZON, 0, VH, (0, D_['w1'], 1), (1, D_['w4'], 1)))
    for k, y in enumerate((140, 162, 192)):
        r = 2 + k * 1.4
        floats_a, floats_b = [], []
        for i, x in enumerate(range(X0, X1, int(10 + k * 6))):
            (floats_a if (i // 3) % 2 else floats_b).append(affinity.scale(Point(x, y).buffer(r, quad_segs=8), 1.5, 1))
        sc.addp(unary_union(floats_a), 'accent')
        sc.addp(unary_union(floats_b), 'deck')
    for k in range(4):
        y = 150 + 12 * k + (8 if k > 1 else 0)
        sc.addp(crest_foam(y, 1.4, 50 + 10 * k, k * 1.3, w=1.2, frac=0.4), 'foam', 0.5, 0.35)
    # a freestyle swimmer in the lane between the near ropes, the kick's splash behind
    sc.addp(spray(268, 176, dirx=-1, n=7, spread=16, rise=9, seed=13), 'foam', 0.95, 0.8)
    sc.mark(spray(268, 176, dirx=-1, n=7, spread=16, rise=9, seed=13))
    body, cap = swimmer(314, 178, 1.7)
    add_rider(sc, body)
    sc.addp(cap, 'accent')
    sc.addp(stroke([(272, 179.5), (334, 179.5)], 1.6), 'foam', 0.8, 0.6)
    return sc


def add_bike(sc, b):
    """Paints a `road_bike` (figures.py): frame in the accent, wheels and parts in ink, then the rider."""
    sc.addp(b['wheels'], 'ink', 0.95, 0.9)
    sc.addp(b['frame'], 'accent')
    sc.mark(b['wheels'], b['frame'])
    sc.addp(b['parts'], 'ink', 0.95, 0.9)
    add_rider(sc, b['rider'])


def bike():
    sc = Scene('Cycling: a road bike on a coastal road at sunset')
    add_sky_sea(sc, sun_x=212)
    ground(sc, 150)
    sc.addp(box(X0, 168, X1, 184), 'road')
    sc.addp(unary_union([stroke([(x, 176), (x + 14, 176)], 2.2) for x in range(X0, X1, 34)]), 'dash', 0.9)
    sc.shadow(bike_shadow(278, 180, 15))
    add_bike(sc, road_bike(278, 180, 15))
    palm(sc, 430, 166, 0.9, lean=6)
    return sc


def strength():
    sc = Scene('Strength: a kettlebell and a dumbbell on the beach')
    add_sky_sea(sc, sun_x=196)
    add_swell(sc, rows=[('w1', 146, 2.0, 70, 0.3)])
    sc.add(Polygon(wave_pts(160, 2.4, 170, 0.5) + [(X1, VH + 2), (X0, VH + 2)]), lin(0, 156, 0, VH, *L_['sand']), lin(0, 156, 0, VH, *D_['sand']))
    sc.addp(stroke(wave_pts(160, 2.4, 170, 0.5), 2.0), 'foam', 0.9, 0.7)
    # kettlebell
    kx, ky = 262, 176
    bell = Point(kx, ky).buffer(19, quad_segs=24).intersection(box(kx - 30, ky - 30, kx + 30, ky + 16))
    handle = Point(kx, ky - 20).buffer(13, quad_segs=24).difference(Point(kx, ky - 20).buffer(7.5, quad_segs=24)).difference(box(kx - 30, ky - 16, kx + 30, ky + 30))
    sc.addp(unary_union([bell, handle]).buffer(0.4), 'ink', 0.92, 0.85)
    sc.mark(bell, handle)
    sc.addp(affinity.scale(Point(kx - 6, ky - 5).buffer(4, quad_segs=12), 0.8, 1.4), 'deck', 0.35, 0.25)
    sc.addp(affinity.scale(Point(kx, ky + 17).buffer(22, quad_segs=16), 1, 0.12), 'sand2', 1.0, 1.0)
    # dumbbell
    dx, dy = 352, 186
    bar = stroke([(dx - 26, dy), (dx + 26, dy)], 3.2)
    plates = unary_union([box(dx + s * 14 - 4, dy - 11, dx + s * 14 + 4, dy + 11).buffer(2) for s in (-1, 1)] +
                         [box(dx + s * 21 - 3, dy - 8, dx + s * 21 + 3, dy + 8).buffer(1.5) for s in (-1, 1)])
    sc.addp(bar, 'ink', 0.92, 0.85)
    sc.addp(plates, 'accent')
    sc.mark(plates)
    palm(sc, 438, 178, 0.9, lean=8)
    return sc


def cardio():
    sc = Scene('Indoor cardio: a heartbeat line over the sunset and the sea')
    add_sky_sea(sc, sun_x=300, sun_r=30)
    add_swell(sc)
    y = 106
    pts = [(X0, y), (236, y), (250, y - 5), (262, y + 4), (276, y - 24), (292, y + 14), (304, y - 6), (316, y), (X1, y)]
    sc.addp(stroke(pts, 3.2), 'accent3', 0.95)
    sc.mark(box(236, y - 26, 316, y + 16))
    heart = unary_union([Point(-4.4, -2).buffer(5, quad_segs=12), Point(4.4, -2).buffer(5, quad_segs=12),
                         Polygon([(-9.2, -0.5), (9.2, -0.5), (0, 10)])])
    sc.addp(place(heart, 356, y, 0, 1.2), 'accent3')
    sc.mark(place(heart, 356, y, 0, 1.2))
    return sc


SCENES = {**WATER_SCENES, 'run': run, 'trail': trail, 'walk': walk, 'hike': hike, 'pool': pool, 'bike': bike,
          'strength': strength, 'cardio': cardio}
