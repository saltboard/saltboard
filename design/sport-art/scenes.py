# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""The tropical scene of every sport: the water sports of water.py, the land sports of land.py and the pool."""
import math
from functools import partial

from shapely import affinity
from shapely.geometry import Point, box
from shapely.ops import unary_union

from art import HORIZON, PAL, X0, X1, VH, Scene, add_sky_sea, crest_foam, lin, stroke
from figures import swimmer
from land import LAND
from water import WATER_SCENES

L_, D_ = PAL['light'], PAL['dark']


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
    sc.figure(body)
    sc.addp(cap, 'accent')
    sc.addp(stroke([(272, 179.5), (334, 179.5)], 1.6), 'foam', 0.8, 0.6)
    return sc


SCENES = {**WATER_SCENES, 'pool': pool, **{sport: partial(scene, 'tropical') for sport, scene in LAND.items()}}
